// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ifielsc.idict.connector.query.SqlReadPlanner;
import com.ifielsc.idict.core.sample.QuerySql;
import com.ifielsc.idict.spi.CollectionException;
import com.ifielsc.idict.spi.DatabaseType;
import com.ifielsc.idict.spi.query.QueryPlan;
import com.ifielsc.idict.spi.query.QueryTable;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

class QueryPlannerTest {
    @Test
    void lazyPlanningReadsOnlyReferencedIdentitiesOnceAndRetainsMasks() {
        try (var planner = new SqlReadPlanner()) {
            var calls = new java.util.ArrayList<String>();
            var result =
                    planner.planLazy(
                            "SELECT a.id FROM orders a JOIN orders b ON a.id=b.id",
                            List.of(),
                            DatabaseType.POSTGRESQL,
                            DatabaseType.POSTGRESQL,
                            tables,
                            table -> {
                                calls.add(table.resourceKey());
                                return table;
                            });
            assertEquals(List.of("orders"), calls);
            assertEquals(Set.of("orders"), result.resourceKeys());
            assertThrows(
                    CollectionException.class,
                    () ->
                            planner.planLazy(
                                    "DELETE FROM orders",
                                    List.of(),
                                    DatabaseType.POSTGRESQL,
                                    DatabaseType.POSTGRESQL,
                                    tables,
                                    table -> {
                                        throw new AssertionError(
                                                "Rejected SQL must not load fields");
                                    }));
        }
    }

    @Test
    void equivalentTableSpellingsAndFiltersKeepFieldOrigins() {
        try (var planner = new SqlReadPlanner()) {
            var expected =
                    List.of(
                            new QueryPlan.ColumnOrigin("orders", "id"),
                            new QueryPlan.ColumnOrigin("orders", "amount"),
                            new QueryPlan.ColumnOrigin("orders", "email"));
            for (String sql :
                    List.of(
                            "SELECT * FROM orders",
                            "select *\nfrom `public`.`orders`",
                            "select o.* from orders o where o.amount > 0 order by o.id")) {
                var result =
                        planner.plan(
                                sql, List.of(), DatabaseType.MYSQL, DatabaseType.MYSQL, tables);
                assertEquals(expected, result.columnOrigins());
            }
        }
    }

    @Test
    void aliasesJoinsAndDerivedTablesKeepOriginsByPosition() {
        assertEquals(
                List.of(
                        new QueryPlan.ColumnOrigin("parent", "parent_id"),
                        new QueryPlan.ColumnOrigin("orders", "id")),
                plan("select p.parent_id as id, o.id as parent_id from orders o join parent p on"
                                + " o.id=p.parent_id")
                        .columnOrigins());
        assertEquals(
                List.of(new QueryPlan.ColumnOrigin("orders", "amount")),
                plan("with c as (select amount as value from orders) select d.value as total from"
                                + " (select value from c) d")
                        .columnOrigins());
        assertEquals(
                List.of(new QueryPlan.ColumnOrigin("orders", "id")),
                plan("select (id) as value from orders").columnOrigins());
    }

    @Test
    void computedAndMixedSetColumnsDoNotBorrowFieldOrigins() {
        var unknown = new QueryPlan.ColumnOrigin(null, null);
        assertEquals(
                List.of(unknown, unknown, unknown),
                plan("select count(*) as id, sum(amount) as amount, 1 as other from orders")
                        .columnOrigins());
        assertEquals(
                List.of(unknown),
                plan("select id from orders union all select parent_id from parent")
                        .columnOrigins());
        assertEquals(
                List.of(unknown),
                plan("select id from orders union all select amount from orders").columnOrigins());
        assertEquals(
                List.of(new QueryPlan.ColumnOrigin("orders", "id")),
                plan("select id from orders union all select id as alias_id from orders")
                        .columnOrigins());
    }

    @Test
    void dialectQuoteNormalizationPreservesLiteralsAndRejectsUnknownObjects() {
        try (var planner = new SqlReadPlanner()) {
            for (var dialect : List.of(DatabaseType.MYSQL, DatabaseType.SQLSERVER)) {
                String table = dialect == DatabaseType.MYSQL ? "`orders`" : "[orders]";
                var plan =
                        planner.plan(
                                "select 'literal ` [] ] '' quoted' as value from " + table,
                                List.of(),
                                dialect,
                                dialect,
                                tables);
                assertEquals("literal ` [] ] ' quoted", plan.parameters().getFirst().value());
                for (String invalid :
                        List.of(
                                "select * from `unknown``table`",
                                "select * from [unknown]]table]",
                                "select * from " + table + "; delete from " + table,
                                "select * from " + table + " /* hidden */",
                                "select * from "
                                        + (dialect == DatabaseType.MYSQL
                                                ? "`unclosed"
                                                : "[unclosed"))) {
                    assertThrows(
                            CollectionException.class,
                            () -> planner.plan(invalid, List.of(), dialect, dialect, tables));
                }
            }
        }
    }

    @Test
    @org.junit.jupiter.api.condition.EnabledIfSystemProperty(
            named = "idict.portalQueryDrafts",
            matches = ".+")
    void actualPortalDraftsPassTheReadOnlyPlannerWithoutRelaxingItsPolicy() throws Exception {
        var drafts =
                java.nio.file.Files.readAllLines(
                        java.nio.file.Path.of(System.getProperty("idict.portalQueryDrafts")));
        assertEquals(8, drafts.size());
        try (var planner = new SqlReadPlanner()) {
            for (String line : drafts) {
                String[] parts = line.split("\t");
                var dialect = DatabaseType.valueOf(parts[0]);
                var values =
                        java.util.Arrays.stream(parts)
                                .skip(1)
                                .map(
                                        v ->
                                                new String(
                                                        java.util.Base64.getDecoder().decode(v),
                                                        java.nio.charset.StandardCharsets.UTF_8))
                                .toList();
                var metadata =
                        List.of(
                                new QueryTable(
                                        "fixture",
                                        values.get(0),
                                        values.get(1),
                                        values.get(2),
                                        null,
                                        values.get(1),
                                        values.get(2),
                                        List.of(new QueryTable.Column("id", "INTEGER", "NONE"))));
                String sql = values.get(3);
                var plan = planner.plan(sql, List.of(), dialect, dialect, metadata);
                assertEquals(Set.of("fixture"), plan.resourceKeys());
                assertEquals(
                        List.of(new QueryPlan.ColumnOrigin("fixture", "id")), plan.columnOrigins());
                for (String suffix : List.of(";", "; \r\n\t")) {
                    assertEquals(
                            plan,
                            planner.plan(
                                    QuerySql.withoutTerminator(sql + suffix, dialect),
                                    List.of(),
                                    dialect,
                                    dialect,
                                    metadata));
                }
                assertThrows(
                        CollectionException.class,
                        () -> planner.plan(sql + ";", List.of(), dialect, dialect, metadata));
            }
        }
    }

    final List<QueryTable> tables =
            List.of(
                    new QueryTable(
                            "orders",
                            "db",
                            "public",
                            "orders",
                            null,
                            "masked",
                            "safe_orders",
                            List.of(
                                    new QueryTable.Column("id", "INTEGER", "NONE"),
                                    new QueryTable.Column("amount", "DECIMAL", "NONE"),
                                    new QueryTable.Column("secret", "STRING", "DENY"),
                                    new QueryTable.Column("email", "STRING", "REDACT"))),
                    new QueryTable(
                            "parent",
                            "db",
                            "public",
                            "parent",
                            null,
                            "masked",
                            "safe_parent",
                            List.of(new QueryTable.Column("parent_id", "INTEGER", "NONE"))));

    QueryPlan plan(String sql) {
        try (var p = new SqlReadPlanner()) {
            return p.plan(sql, List.of(), DatabaseType.POSTGRESQL, DatabaseType.POSTGRESQL, tables);
        }
    }

    @Test
    void interactiveTerminatorPreservesQuotesAndCannotBypassReadPolicy() {
        for (var dialect :
                List.of(
                        DatabaseType.MYSQL,
                        DatabaseType.POSTGRESQL,
                        DatabaseType.ORACLE,
                        DatabaseType.SQLSERVER)) {
            try (var planner = new SqlReadPlanner()) {
                var quoted = "select 'O''Reilly' as label from " + planner.quote(dialect, "orders");
                assertEquals(
                        "O'Reilly",
                        planner.plan(
                                        QuerySql.withoutTerminator(quoted + "; \n", dialect),
                                        List.of(),
                                        dialect,
                                        dialect,
                                        tables)
                                .parameters()
                                .getFirst()
                                .value());
                for (String sql :
                        List.of(
                                "select id from orders;;",
                                "select id from orders; select id from parent;",
                                "delete from orders;",
                                "select secret from orders;",
                                "select * from hidden;",
                                "select id from orders -- comment;",
                                "select id from orders; /* comment */",
                                "select id from orders\u0000;",
                                "select id from orders;\u000b",
                                "; \n")) {
                    assertThrows(
                            CollectionException.class,
                            () ->
                                    planner.plan(
                                            QuerySql.withoutTerminator(sql, dialect),
                                            List.of(),
                                            dialect,
                                            dialect,
                                            tables),
                            sql);
                }
                for (String sql :
                        List.of(
                                "select 'literal;value' from orders",
                                "select 'unclosed;",
                                "select \"unclosed;"))
                    assertEquals(sql, QuerySql.withoutTerminator(sql, dialect));
                String embedded = "select 'literal;value' from orders;";
                assertEquals(
                        "select 'literal;value' from orders",
                        QuerySql.withoutTerminator(embedded, dialect));
                // The existing planner still rejects separators inside unsupported literal forms.
                assertThrows(
                        CollectionException.class,
                        () ->
                                planner.plan(
                                        QuerySql.withoutTerminator(embedded, dialect),
                                        List.of(),
                                        dialect,
                                        dialect,
                                        tables));
            }
        }
        assertEquals(
                "select [unclosed;",
                QuerySql.withoutTerminator("select [unclosed;", DatabaseType.SQLSERVER));
        assertEquals(
                "select `unclosed;",
                QuerySql.withoutTerminator("select `unclosed;", DatabaseType.MYSQL));
        String oversized = "select id from orders" + " ".repeat(16384) + ";";
        assertEquals(oversized, QuerySql.withoutTerminator(oversized, DatabaseType.POSTGRESQL));
    }

    @Test
    void compilePhysicalTargetsAndBindValues() {
        var p = plan("select id, email from orders where amount > 10 order by id");
        assertEquals(Set.of("orders"), p.resourceKeys());
        assertTrue(p.sql().contains("\"masked\".\"safe_orders\""));
        assertTrue(p.sql().contains("'***'"));
        assertEquals("10", p.parameters().getFirst().value());
        assertFalse(p.sql().contains("secret"));
        assertFalse(plan("select * from orders").sql().contains("secret"));
    }

    @Test
    void cteJoinSubqueryAndSetOperationsResolveEveryDependency() {
        var p =
                plan(
                        "with c as (select id from orders) select c.id, p.parent_id from c join"
                                + " parent p on c.id = p.parent_id where c.id in (select id from"
                                + " orders) union all select id, id as parent_id from orders");
        assertEquals(Set.of("orders", "parent"), p.resourceKeys());
        assertTrue(
                plan("select count(*) as n, sum(amount) as total from orders")
                        .sql()
                        .contains("pg_catalog.COUNT(*)"));
    }

    @Test
    void writeLinksLocksAndPolicyBypassesFailClosed() {
        for (String sql :
                List.of(
                        "select id from orders; delete from orders",
                        "with x as (delete from orders returning id) select id from x",
                        "select id into dump from orders",
                        "select id from orders for update",
                        "select pg_sleep(3) from orders",
                        "select load_file('/tmp/a') from orders",
                        "select id from orders@remote",
                        "select secret from orders",
                        "select id from orders where secret = 'x'",
                        "select count(secret) from orders",
                        "select id from orders order by secret",
                        "select upper(email) from orders",
                        "select id from orders where email = 'x'",
                        "select a.id from hidden a",
                        "select hidden.* from orders o",
                        "select public.o.* from orders o",
                        "select o.* except (secret) from orders o",
                        "select o.* replace (secret as id) from orders o",
                        "with c as (select secret from orders) select * from c",
                        "select id from orders limit 3",
                        "select id from orders -- hidden",
                        "select id from orders o natural join parent"))
            assertThrows(CollectionException.class, () -> plan(sql), sql);
    }

    @Test
    void generatedSqlQuotesTargetsForAllFourDialectsAndRejectsHints() {
        try (var p = new SqlReadPlanner()) {
            for (var target :
                    List.of(
                            DatabaseType.MYSQL,
                            DatabaseType.POSTGRESQL,
                            DatabaseType.ORACLE,
                            DatabaseType.SQLSERVER)) {
                var plan =
                        p.plan(
                                "select id from orders",
                                List.of(),
                                DatabaseType.POSTGRESQL,
                                target,
                                tables);
                String expected =
                        target == DatabaseType.MYSQL
                                ? "`masked`.`safe_orders`"
                                : target == DatabaseType.SQLSERVER
                                        ? "[masked].[safe_orders]"
                                        : "\"masked\".\"safe_orders\"";
                assertTrue(plan.sql().contains(expected));
            }
            for (String sql :
                    List.of(
                            "select id from orders with (nolock)",
                            "select id from orders for share",
                            "with x as (delete from orders returning id) select * from x",
                            "select id into outfile 'file' from orders",
                            "select count(*) from orders join hidden h on orders.id=h.id",
                            "select count(*) over () from orders"))
                assertThrows(
                        CollectionException.class,
                        () ->
                                p.plan(
                                        sql,
                                        List.of(),
                                        DatabaseType.SQLSERVER,
                                        DatabaseType.SQLSERVER,
                                        tables),
                        sql);
        }
    }

    @Test
    void parameterOrderFollowsRewrittenSqlAndMissingParametersFail() {
        try (var p = new SqlReadPlanner()) {
            var plan =
                    p.plan(
                            "select ? as value, d.id from (select id from orders where amount > ?)"
                                    + " d",
                            List.of(
                                    new QueryPlan.Parameter("STRING", "first"),
                                    new QueryPlan.Parameter("DECIMAL", "9.5")),
                            DatabaseType.POSTGRESQL,
                            DatabaseType.MYSQL,
                            tables);
            assertEquals("first", plan.parameters().getFirst().value());
            assertEquals("9.5", plan.parameters().getLast().value());
            assertThrows(
                    CollectionException.class,
                    () ->
                            p.plan(
                                    "select id from orders where id=?",
                                    List.of(),
                                    DatabaseType.POSTGRESQL,
                                    DatabaseType.POSTGRESQL,
                                    tables));
        }
    }
}
