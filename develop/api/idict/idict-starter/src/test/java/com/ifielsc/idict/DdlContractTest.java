// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict;

import static org.assertj.core.api.Assertions.assertThat;

import com.ifielsc.idict.connector.ddl.StandardDdlExporter;
import com.ifielsc.idict.connector.query.SqlReadPlanner;
import com.ifielsc.idict.spi.DatabaseType;
import com.ifielsc.idict.spi.DdlExporter;
import com.ifielsc.idict.spi.MetadataSnapshot;
import com.ifielsc.idict.spi.ObjectIdentity;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

class DdlContractTest {
    @Test
    void mysqlTextTypesMapWithExplicitTargetCapacityReview() {
        try (var planner = new SqlReadPlanner()) {
            var exporter = new StandardDdlExporter(planner);
            for (String raw : List.of("tinytext", "text", "mediumtext", "longtext")) {
                var input =
                        List.of(
                                new DdlExporter.Input(
                                        "text",
                                        DatabaseType.MYSQL,
                                        table(raw, "STRING", null, null, null)));
                assertThat(
                                exporter.export(input, DatabaseType.MYSQL, "demo", true)
                                        .getFirst()
                                        .sql())
                        .contains(raw.toUpperCase(java.util.Locale.ROOT));
                var converted =
                        exporter.export(input, DatabaseType.POSTGRESQL, "demo", false).getFirst();
                assertThat(converted.sql()).contains("TEXT");
                if (raw.equals("longtext"))
                    assertThat(converted.issues())
                            .extracting(DdlExporter.Issue::code)
                            .contains("TYPE_CAPACITY_REVIEW");
                else
                    assertThat(converted.issues())
                            .extracting(DdlExporter.Issue::code)
                            .doesNotContain("TYPE_CAPACITY_REVIEW");
            }
            assertThat(
                            exporter.export(
                                            List.of(
                                                    new DdlExporter.Input(
                                                            "text",
                                                            DatabaseType.MYSQL,
                                                            table(
                                                                    "text); DROP TABLE orders",
                                                                    "STRING",
                                                                    null,
                                                                    null,
                                                                    null))),
                                            DatabaseType.MYSQL,
                                            "demo",
                                            true)
                                    .getFirst()
                                    .sql())
                    .isNull();
        }
    }

    MetadataSnapshot.DbObject foreignTable(String name, String reference) {
        var base = table("bigint", "INTEGER", 19, 0, null);
        return new MetadataSnapshot.DbObject(
                new ObjectIdentity("db", "public", "TABLE", name, null),
                null,
                null,
                "NOT_APPLICABLE",
                Map.of(),
                base.columns(),
                List.of(
                        new MetadataSnapshot.Constraint(
                                "fk_" + name,
                                "FOREIGN_KEY",
                                null,
                                new ObjectIdentity("db", "public", "TABLE", reference, null),
                                "NO ACTION",
                                "CASCADE",
                                List.of(
                                        new MetadataSnapshot.ConstraintColumn(
                                                1, "amount", "amount")))),
                List.of(),
                List.of(),
                List.of());
    }

    @Test
    void foreignKeysAreDeferredWithoutAddingUnselectedObjects() {
        try (var planner = new SqlReadPlanner()) {
            var exporter = new StandardDdlExporter(planner);
            var parent = table("bigint", "INTEGER", 19, 0, null);
            var child = foreignTable("child", "orders");
            var output =
                    exporter.export(
                            List.of(
                                    new DdlExporter.Input("child", DatabaseType.POSTGRESQL, child),
                                    new DdlExporter.Input(
                                            "parent", DatabaseType.POSTGRESQL, parent)),
                            DatabaseType.SQLSERVER,
                            "safe",
                            false);
            assertThat(output)
                    .extracting(DdlExporter.Output::key)
                    .containsExactly("child", "parent");
            assertThat(output.get(0).deferredSql())
                    .contains("ALTER TABLE [safe].[child]", "REFERENCES [safe].[orders]");
            assertThat(output.get(0).sql()).doesNotContain("REFERENCES");
            assertThat(
                            exporter.export(
                                            List.of(
                                                    new DdlExporter.Input(
                                                            "child",
                                                            DatabaseType.POSTGRESQL,
                                                            child)),
                                            DatabaseType.SQLSERVER,
                                            "safe",
                                            false)
                                    .getFirst()
                                    .issues()
                                    .getFirst()
                                    .code())
                    .isEqualTo("DEPENDENCY_MISSING");
        }
    }

    @Test
    void cyclicForeignKeysAreGeneratedAfterTables() {
        try (var planner = new SqlReadPlanner()) {
            var output =
                    new StandardDdlExporter(planner)
                            .export(
                                    List.of(
                                            new DdlExporter.Input(
                                                    "one",
                                                    DatabaseType.POSTGRESQL,
                                                    foreignTable("one", "two")),
                                            new DdlExporter.Input(
                                                    "two",
                                                    DatabaseType.POSTGRESQL,
                                                    foreignTable("two", "one"))),
                                    DatabaseType.MYSQL,
                                    "safe",
                                    false);
            assertThat(output)
                    .allSatisfy(
                            o -> {
                                assertThat(o.sql())
                                        .contains("CREATE TABLE")
                                        .doesNotContain("REFERENCES");
                                assertThat(o.deferredSql())
                                        .contains("ALTER TABLE", "FOREIGN KEY", "REFERENCES");
                            });
        }
    }

    MetadataSnapshot.DbObject table(
            String raw, String normalized, Integer precision, Integer scale, String defaultExpr) {
        return new MetadataSnapshot.DbObject(
                new ObjectIdentity("db", "public", "TABLE", "orders", null),
                null,
                null,
                "NOT_APPLICABLE",
                Map.of(),
                List.of(
                        new MetadataSnapshot.Column(
                                "amount",
                                1,
                                raw,
                                normalized,
                                null,
                                precision,
                                scale,
                                true,
                                defaultExpr,
                                null,
                                null,
                                Map.of())),
                List.of(),
                List.of(),
                List.of(),
                List.of());
    }

    DdlExporter.Output convert(MetadataSnapshot.DbObject object) {
        try (var planner = new SqlReadPlanner()) {
            return new StandardDdlExporter(planner)
                    .export(
                            List.of(
                                    new DdlExporter.Input(
                                            "object", DatabaseType.POSTGRESQL, object)),
                            DatabaseType.SQLSERVER,
                            "safe",
                            false)
                    .getFirst();
        }
    }

    @Test
    void unreliableAndUnknownTypesFailWithExplicitReports() {
        for (var object :
                List.of(
                        table("numeric(1000,400)", "DECIMAL", 1000, 400, null),
                        table("integer[]", "UNKNOWN", null, null, null),
                        table("geometry", "UNKNOWN", null, null, null))) {
            var result = convert(object);
            assertThat(result.sql()).isNull();
            assertThat(result.issues()).hasSize(1);
            assertThat(result.issues().getFirst().code()).startsWith("TYPE_");
        }
    }

    @Test
    void compatibleConversionsKeepColumnsAndExplainChangedRepresentation() {
        var numeric = convert(table("numeric(60,3)", "DECIMAL", 60, 3, null));
        assertThat(numeric.sql()).contains("[amount] FLOAT(53)");
        assertThat(numeric.issues())
                .extracting(DdlExporter.Issue::code)
                .contains("TYPE_APPROXIMATE");
        var json = convert(table("jsonb", "JSON", null, null, null));
        assertThat(json.sql()).contains("[amount] NVARCHAR(MAX)");
        assertThat(json.issues())
                .extracting(DdlExporter.Issue::code)
                .contains("TYPE_STORAGE_CHANGED");
    }

    @Test
    void unsafeDefaultsAreOmittedWithoutDroppingFields() {
        var object = table("numeric(12,2)", "DECIMAL", 12, 2, "0); DROP TABLE customer;--");
        assertThat(convert(object).sql())
                .isNotNull()
                .contains("[amount] DECIMAL(12,2)")
                .doesNotContain("DROP", "DEFAULT");
        assertThat(
                        convert(table("numeric(12,2)", "DECIMAL", 12, 2, "nextval('secret')"))
                                .issues()
                                .getFirst()
                                .code())
                .isEqualTo("DEFAULT_OMITTED");
    }

    @Test
    void viewsRequireSelectedDependenciesAndRejectUnknownSyntax() {
        for (String sql :
                List.of(
                        "SELECT amount FROM orders",
                        "SELECT pg_sleep(2) FROM orders",
                        "SELECT amount INTO copy FROM orders",
                        "SELECT amount FROM orders; DROP TABLE orders")) {
            var view =
                    new MetadataSnapshot.DbObject(
                            new ObjectIdentity("db", "public", "VIEW", "v", null),
                            null,
                            sql,
                            "AVAILABLE",
                            Map.of(),
                            List.of(),
                            List.of(),
                            List.of(),
                            List.of(),
                            List.of());
            assertThat(convert(view).sql()).isNull();
        }
    }

    @Test
    void schemaIdentifiersAreQuotedAndOutputNeverExecutes() {
        try (var planner = new SqlReadPlanner()) {
            var exporter = new StandardDdlExporter(planner);
            var result =
                    exporter.export(
                                    List.of(
                                            new DdlExporter.Input(
                                                    "object",
                                                    DatabaseType.POSTGRESQL,
                                                    table(
                                                            "numeric(12,2)",
                                                            "DECIMAL",
                                                            12,
                                                            2,
                                                            "((0.50))"))),
                                    DatabaseType.SQLSERVER,
                                    "a]b",
                                    false)
                            .getFirst();
            assertThat(result.sql())
                    .contains("[a]]b].[orders]", "DEFAULT 0.50")
                    .doesNotContain("DROP ", "INSERT ");
        }
    }

    @Test
    void numericConstantCastsAreExactAndOtherCastsStayRejected() {
        try (var planner = new SqlReadPlanner()) {
            var tables =
                    List.of(
                            new com.ifielsc.idict.spi.query.QueryTable(
                                    "orders",
                                    "db",
                                    "public",
                                    "orders",
                                    null,
                                    "safe",
                                    "orders",
                                    List.of(
                                            new com.ifielsc.idict.spi.query.QueryTable.Column(
                                                    "amount", "DECIMAL", "NONE"))));
            assertThat(
                            planner.plan(
                                            "SELECT amount + (1)::numeric AS n FROM orders",
                                            List.of(),
                                            DatabaseType.POSTGRESQL,
                                            DatabaseType.SQLSERVER,
                                            tables)
                                    .sql())
                    .contains("DECIMAL(1,0)");
            for (String sql :
                    List.of(
                            "SELECT CAST(amount AS int) FROM orders",
                            "SELECT CAST('x' AS numeric) FROM orders",
                            "SELECT CAST(1 AS varchar(20)) FROM orders"))
                org.assertj.core.api.Assertions.assertThatThrownBy(
                                () ->
                                        planner.plan(
                                                sql,
                                                List.of(),
                                                DatabaseType.POSTGRESQL,
                                                DatabaseType.SQLSERVER,
                                                tables))
                        .isInstanceOf(RuntimeException.class);
        }
    }
}
