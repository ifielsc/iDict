// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ifielsc.idict.connector.IdentifierQuoter;
import com.ifielsc.idict.connector.ddl.StandardDdlExporter;
import com.ifielsc.idict.connector.query.SqlReadPlanner;
import com.ifielsc.idict.contract.export.ExportRequest;
import com.ifielsc.idict.core.export.DdlSql;
import com.ifielsc.idict.spi.DatabaseType;
import com.ifielsc.idict.spi.DdlExporter;
import com.ifielsc.idict.spi.MetadataSnapshot;
import com.ifielsc.idict.spi.ObjectIdentity;
import com.ifielsc.idict.spi.query.QueryTable;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

class DdlOptionalSchemaTest {
    private final DdlSqlTest fixture = new DdlSqlTest();

    @ParameterizedTest
    @EnumSource(DatabaseType.class)
    void legacyPostgresNotNullSnapshotsRemainExportableWithoutResynchronization(
            DatabaseType target) {
        var column = fixture.column("campus_id", "bigint", "INTEGER", null, null, Map.of());
        try (var planner = new SqlReadPlanner()) {
            for (String expression : List.of("NOT NULL campus_id", "NOT NULL \"campus_id\"")) {
                var legacy =
                        new MetadataSnapshot.Constraint(
                                "campus_id_not_null",
                                "OTHER",
                                expression,
                                null,
                                null,
                                null,
                                List.of(
                                        new MetadataSnapshot.ConstraintColumn(
                                                1, "campus_id", null)));
                var input =
                        fixture.table(
                                DatabaseType.POSTGRESQL,
                                "campus",
                                List.of(column),
                                List.of(legacy),
                                List.of());
                var output =
                        new StandardDdlExporter(planner)
                                .export(List.of(input), target, "", false)
                                .getFirst();
                assertThat(output.sql()).isNotNull().contains("NOT NULL");
                assertThat(output.issues())
                        .extracting(DdlExporter.Issue::code)
                        .contains("NOT_NULL_NAME_OMITTED");
            }
            for (String expression :
                    List.of(
                            "NOT NULL other_column",
                            "NOT NULL campus_id; SELECT 1",
                            "CHECK (campus_id > 0)")) {
                var unknown =
                        new MetadataSnapshot.Constraint(
                                "unknown",
                                "OTHER",
                                expression,
                                null,
                                null,
                                null,
                                List.of(
                                        new MetadataSnapshot.ConstraintColumn(
                                                1, "campus_id", null)));
                var input =
                        fixture.table(
                                DatabaseType.POSTGRESQL,
                                "campus",
                                List.of(column),
                                List.of(unknown),
                                List.of());
                var output =
                        new StandardDdlExporter(planner)
                                .export(List.of(input), target, "", false)
                                .getFirst();
                assertThat(output.sql()).isNull();
                assertThat(output.issues())
                        .extracting(DdlExporter.Issue::code)
                        .contains("CONSTRAINT_UNSUPPORTED");
            }
        }
    }

    @ParameterizedTest
    @EnumSource(DatabaseType.class)
    void postgresNamedNotNullPreservesEnforcementWithoutDuplicatingConstraintNames(
            DatabaseType target) {
        var column = fixture.column("id", "bigint", "INTEGER", null, null, Map.of());
        var named =
                new MetadataSnapshot.Constraint(
                        "orders_id_not_null",
                        "NOT_NULL",
                        "NOT NULL id",
                        null,
                        null,
                        null,
                        List.of(new MetadataSnapshot.ConstraintColumn(1, "id", null)));
        var input =
                fixture.table(
                        DatabaseType.POSTGRESQL,
                        "orders",
                        List.of(column),
                        List.of(named),
                        List.of());
        try (var planner = new SqlReadPlanner()) {
            var output =
                    new StandardDdlExporter(planner)
                            .export(List.of(input), target, null, false)
                            .getFirst();
            assertThat(output.sql())
                    .contains("NOT NULL")
                    .doesNotContain("CHECK", "orders_id_not_null");
            assertThat(output.issues()).anyMatch(i -> i.code().equals("NOT_NULL_NAME_OMITTED"));
            var missing =
                    new MetadataSnapshot.Constraint(
                            "invalid", "NOT_NULL", null, null, null, null, List.of());
            var rejected =
                    fixture.table(
                            DatabaseType.POSTGRESQL,
                            "invalid",
                            List.of(column),
                            List.of(missing),
                            List.of());
            assertThat(
                            new StandardDdlExporter(planner)
                                    .export(List.of(rejected), target, null, false)
                                    .getFirst()
                                    .sql())
                    .isNull();
        }
    }

    private String q(DatabaseType type, String name) {
        return IdentifierQuoter.quote(type, name);
    }

    @ParameterizedTest
    @EnumSource(DatabaseType.class)
    void schemaChoiceAppliesToTablesViewsIndexesForeignKeysAndComments(DatabaseType target) {
        try (var planner = new SqlReadPlanner()) {
            for (var source : DatabaseType.values()) {
                String raw = source == DatabaseType.ORACLE ? "NUMBER" : "bigint";
                var column = fixture.column("id", raw, "INTEGER", null, null, Map.of());
                var parent =
                        fixture.table(
                                source,
                                "orders",
                                List.of(column),
                                List.of(fixture.pk()),
                                List.of());
                var child =
                        fixture.table(
                                source,
                                "items",
                                List.of(column),
                                List.of(
                                        new MetadataSnapshot.Constraint(
                                                "fk_order",
                                                "FOREIGN_KEY",
                                                null,
                                                parent.object().identity(),
                                                "NO ACTION",
                                                "NO ACTION",
                                                List.of(
                                                        new MetadataSnapshot.ConstraintColumn(
                                                                1, "id", "id")))),
                                List.of(
                                        new MetadataSnapshot.Index(
                                                "ix_items",
                                                false,
                                                "BTREE",
                                                null,
                                                Map.of(),
                                                List.of(
                                                        new MetadataSnapshot.IndexColumn(
                                                                1, "id", null, "ASC", false)))));
                var view =
                        new DdlExporter.Input(
                                "v_orders",
                                source,
                                new MetadataSnapshot.DbObject(
                                        new ObjectIdentity(
                                                "db", "fixture", "VIEW", "v_orders", null),
                                        "View comment",
                                        "SELECT "
                                                + q(source, "id")
                                                + " FROM "
                                                + q(source, "fixture")
                                                + "."
                                                + q(source, "orders"),
                                        "AVAILABLE",
                                        Map.of(),
                                        List.of(column),
                                        List.of(),
                                        List.of(),
                                        List.of(),
                                        List.of()));
                for (String schema : Arrays.asList(null, "", "   ", " relocated ")) {
                    var output =
                            new StandardDdlExporter(planner)
                                    .export(
                                            List.of(view, child, parent),
                                            target,
                                            schema,
                                            source == target);
                    assertThat(output)
                            .allSatisfy(
                                    o -> assertThat(o.sql()).as(o.key() + o.issues()).isNotNull());
                    String prefix =
                            schema == null || schema.isBlank() ? "" : q(target, "relocated") + ".";
                    String sql =
                            output.stream()
                                    .map(o -> o.sql() + o.deferredSql())
                                    .reduce("", String::concat);
                    assertThat(sql)
                            .contains(
                                    "CREATE TABLE " + prefix + q(target, "orders"),
                                    "CREATE VIEW " + prefix + q(target, "v_orders"),
                                    "FROM " + prefix + q(target, "orders"),
                                    "ALTER TABLE " + prefix + q(target, "items"),
                                    "REFERENCES " + prefix + q(target, "orders"),
                                    " ON " + prefix + q(target, "items"));
                    assertThat(sql)
                            .doesNotContain(q(target, "fixture") + ".", q(target, "db") + ".");
                    if (target == DatabaseType.SQLSERVER && prefix.isEmpty())
                        assertThat(sql)
                                .contains(
                                        "OBJECT_SCHEMA_NAME(OBJECT_ID(N'[orders]'))",
                                        "@level0name=@idict_schema")
                                .doesNotContain("N'dbo'");
                    if (target == DatabaseType.ORACLE || target == DatabaseType.POSTGRESQL)
                        assertThat(sql)
                                .contains(
                                        "COMMENT ON COLUMN "
                                                + prefix
                                                + q(target, "orders")
                                                + "."
                                                + q(target, "id"));
                    if (target == DatabaseType.ORACLE)
                        assertThat(sql)
                                .contains(
                                        "CREATE INDEX "
                                                + prefix
                                                + q(
                                                        target,
                                                        source == target
                                                                ? "ix_items"
                                                                : "idx_items_ix_items"));
                }
            }
        }
    }

    @ParameterizedTest
    @EnumSource(DatabaseType.class)
    void optionalFieldBehaviorIsOmittedIndividuallyWithoutLosingColumns(DatabaseType target) {
        var input =
                fixture.table(
                        DatabaseType.MYSQL,
                        "events",
                        List.of(
                                fixture.column(
                                        "id",
                                        "bigint",
                                        "INTEGER",
                                        null,
                                        "auto_increment",
                                        Map.of()),
                                fixture.column(
                                        "constant", "bigint", "INTEGER", "7", null, Map.of()),
                                fixture.column(
                                        "unsafe_default",
                                        "bigint",
                                        "INTEGER",
                                        "1); DROP TABLE secret; --",
                                        null,
                                        Map.of()),
                                fixture.column(
                                        "calculated",
                                        "bigint",
                                        "INTEGER",
                                        "SUM(id)",
                                        "STORED GENERATED",
                                        Map.of("generation_expression", "SUM(id)")),
                                fixture.column(
                                        "updated",
                                        "datetime",
                                        "DATETIME",
                                        "CURRENT_TIMESTAMP",
                                        "DEFAULT_GENERATED on update CURRENT_TIMESTAMP",
                                        Map.of())),
                        List.of(fixture.pk()),
                        List.of());
        try (var planner = new SqlReadPlanner()) {
            var output =
                    new StandardDdlExporter(planner)
                            .export(List.of(input), target, "", target == DatabaseType.MYSQL);
            var item = output.getFirst();
            assertThat(item.sql())
                    .isNotNull()
                    .contains("DEFAULT 7", "NOT NULL", "PRIMARY KEY")
                    .doesNotContain("DROP", "SUM(");
            input.object()
                    .columns()
                    .forEach(c -> assertThat(item.sql()).contains(q(target, c.name()) + " "));
            assertThat(item.issues())
                    .extracting(DdlExporter.Issue::code)
                    .contains("DEFAULT_OMITTED", "GENERATED_OMITTED");
            if (target == DatabaseType.MYSQL)
                assertThat(item.sql()).contains("AUTO_INCREMENT", "ON UPDATE CURRENT_TIMESTAMP");
            else {
                assertThat(item.sql())
                        .doesNotContain("AUTO_INCREMENT", "ON UPDATE", " AS IDENTITY");
                assertThat(item.issues())
                        .extracting(DdlExporter.Issue::code)
                        .contains("IDENTITY_OMITTED", "ON_UPDATE_OMITTED", "DEFAULT_TIME_REVIEW");
            }
            var report = DdlSql.report(output, Map.of("events", "events"), "zh-CN");
            assertThat(report.exportedCount()).isEqualTo(1);
            assertThat(report.skippedCount()).isZero();
            assertThat(report.status()).isEqualTo("SUCCESS_WITH_WARNINGS");
            for (String locale : List.of("zh-CN", "en")) {
                var request =
                        new ExportRequest(
                                null,
                                "1",
                                "DDL",
                                locale,
                                false,
                                target == DatabaseType.MYSQL ? "NATIVE" : "CONVERT",
                                target == DatabaseType.MYSQL ? null : target.name(),
                                "");
                String sql =
                        new String(
                                DdlSql.render(
                                                output,
                                                Map.of("events", "events"),
                                                "Synthetic",
                                                DatabaseType.MYSQL,
                                                request,
                                                "2026-11-25 12:00:00")
                                        .bytes(),
                                StandardCharsets.UTF_8);
                assertThat(sql.indexOf("events / unsafe_default"))
                        .isLessThan(sql.indexOf("CREATE TABLE"));
                assertThat(sql).doesNotContain("DROP TABLE secret", "null");
            }
        }
    }

    @Test
    void collationReminderIsGlobalAndCountedOnceInBothLanguages() {
        var outputs =
                java.util.stream.IntStream.range(0, 108)
                        .mapToObj(
                                i ->
                                        new DdlExporter.Output(
                                                "k" + i,
                                                "CREATE TABLE t" + i + " (id INT);",
                                                List.of(
                                                        new DdlExporter.Issue(
                                                                "k" + i, "COLLATION_REVIEW", ""))))
                        .toList();
        for (String locale : List.of("zh-CN", "en")) {
            var report = DdlSql.report(outputs, Map.of(), locale);
            assertThat(report.exportedCount()).isEqualTo(108);
            assertThat(report.warningCount()).isZero();
            assertThat(report.issues().getFirst().severity()).isEqualTo("INFO");
            assertThat(report.issues()).hasSize(1);
            assertThat(report.issues().getFirst().object()).isNull();
            String sql =
                    new String(
                            DdlSql.render(
                                            outputs,
                                            Map.of(),
                                            "Synthetic",
                                            DatabaseType.MYSQL,
                                            new ExportRequest(
                                                    null,
                                                    "1",
                                                    "DDL",
                                                    locale,
                                                    false,
                                                    "CONVERT",
                                                    "POSTGRESQL",
                                                    null),
                                            "2026-11-25 12:00:00")
                                    .bytes(),
                            StandardCharsets.UTF_8);
            assertThat(sql.split("COLLATION_REVIEW", -1)).hasSize(2);
            assertThat(sql).doesNotContain("null");
        }
    }

    @Test
    void ordinaryQueryPlannerStillRequiresQualifiedTargets() {
        try (var planner = new SqlReadPlanner()) {
            var tables =
                    List.of(
                            new QueryTable(
                                    "t",
                                    "db",
                                    "source",
                                    "orders",
                                    null,
                                    "",
                                    "orders",
                                    List.of(new QueryTable.Column("id", "INTEGER", "NONE"))));
            assertThatThrownBy(
                            () ->
                                    planner.plan(
                                            "SELECT id FROM orders",
                                            List.of(),
                                            DatabaseType.POSTGRESQL,
                                            DatabaseType.POSTGRESQL,
                                            tables))
                    .isInstanceOf(RuntimeException.class);
            assertThat(
                            planner.planDdl(
                                            "SELECT id FROM orders",
                                            List.of(),
                                            DatabaseType.POSTGRESQL,
                                            DatabaseType.POSTGRESQL,
                                            tables)
                                    .sql())
                    .contains("FROM \"orders\" \"orders\"");
        }
    }

    @Test
    void invalidOptionalNativeSettingsPreserveFieldsAndSafeDefaults() {
        var input =
                fixture.table(
                        DatabaseType.MYSQL,
                        "loose",
                        List.of(
                                fixture.column(
                                        "id",
                                        "bigint",
                                        "INTEGER",
                                        null,
                                        "auto_increment",
                                        Map.of()),
                                fixture.column(
                                        "label",
                                        "varchar(40)",
                                        "STRING",
                                        "value",
                                        null,
                                        Map.of("character_set_name", "bad; DROP TABLE secret"))),
                        List.of(),
                        List.of());
        var output = fixture.nativeSql(input);
        assertThat(output.sql())
                .contains("`id` BIGINT NOT NULL", "`label` VARCHAR(40) DEFAULT 'value'")
                .doesNotContain("AUTO_INCREMENT", "DROP", "CHARACTER SET `bad");
        assertThat(output.issues())
                .extracting(DdlExporter.Issue::code)
                .containsExactly("IDENTITY_OMITTED", "COLLATION_OMITTED");
    }

    @Test
    void removingSourceSchemasStillRejectsActualTableNameCollisions() {
        var one =
                fixture.table(
                        DatabaseType.POSTGRESQL,
                        "orders",
                        List.of(fixture.column("id", "bigint", "INTEGER", null, null, Map.of())),
                        List.of(),
                        List.of());
        var object = one.object();
        var two =
                new DdlExporter.Input(
                        "other",
                        DatabaseType.POSTGRESQL,
                        new MetadataSnapshot.DbObject(
                                new ObjectIdentity("db", "archive", "TABLE", "orders", null),
                                null,
                                null,
                                "NOT_APPLICABLE",
                                Map.of(),
                                object.columns(),
                                List.of(),
                                List.of(),
                                List.of(),
                                List.of()));
        try (var planner = new SqlReadPlanner()) {
            for (String schema : Arrays.asList(null, "", "destination")) {
                var outputs =
                        new StandardDdlExporter(planner)
                                .export(List.of(one, two), null, schema, true);
                assertThat(outputs)
                        .allSatisfy(
                                o -> {
                                    assertThat(o.sql()).isNull();
                                    assertThat(o.issues())
                                            .extracting(DdlExporter.Issue::code)
                                            .containsExactly("NAME_COLLISION");
                                });
            }
        }
    }
}
