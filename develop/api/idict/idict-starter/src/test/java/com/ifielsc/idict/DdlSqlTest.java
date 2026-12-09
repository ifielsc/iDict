// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict;

import static org.assertj.core.api.Assertions.assertThat;

import com.ifielsc.idict.connector.ddl.StandardDdlExporter;
import com.ifielsc.idict.connector.query.SqlReadPlanner;
import com.ifielsc.idict.contract.export.ExportRequest;
import com.ifielsc.idict.core.export.DdlSql;
import com.ifielsc.idict.spi.DatabaseType;
import com.ifielsc.idict.spi.DdlExporter;
import com.ifielsc.idict.spi.MetadataSnapshot;
import com.ifielsc.idict.spi.ObjectIdentity;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

class DdlSqlTest {
    MetadataSnapshot.Column column(
            String name,
            String raw,
            String normalized,
            String defaultExpr,
            String identity,
            Map<String, String> properties) {
        return new MetadataSnapshot.Column(
                name,
                name.equals("id") ? 1 : 2,
                raw,
                normalized,
                40L,
                19,
                0,
                false,
                defaultExpr,
                identity,
                "字段 ' 中文",
                properties);
    }

    DdlExporter.Input table(
            DatabaseType type,
            String name,
            List<MetadataSnapshot.Column> columns,
            List<MetadataSnapshot.Constraint> constraints,
            List<MetadataSnapshot.Index> indexes) {
        return new DdlExporter.Input(
                name,
                type,
                new MetadataSnapshot.DbObject(
                        new ObjectIdentity("db", "fixture", "TABLE", name, null),
                        "表 ' 中文",
                        null,
                        "NOT_APPLICABLE",
                        Map.of(),
                        columns,
                        constraints,
                        indexes,
                        List.of(),
                        List.of()));
    }

    MetadataSnapshot.Constraint pk() {
        return new MetadataSnapshot.Constraint(
                "pk_orders",
                "PRIMARY_KEY",
                null,
                null,
                null,
                null,
                List.of(new MetadataSnapshot.ConstraintColumn(1, "id", null)));
    }

    DdlExporter.Output nativeSql(DdlExporter.Input input) {
        try (var planner = new SqlReadPlanner()) {
            return new StandardDdlExporter(planner)
                    .export(List.of(input), null, null, true)
                    .getFirst();
        }
    }

    @ParameterizedTest
    @EnumSource(DatabaseType.class)
    void sameDialectRetainsSupportedAttributesAndWarnsForOracle11gIdentity(DatabaseType type) {
        String raw = type == DatabaseType.ORACLE ? "NUMBER" : "bigint";
        String identity =
                switch (type) {
                    case MYSQL -> "auto_increment";
                    case POSTGRESQL -> "d";
                    case SQLSERVER -> "10,2";
                    case ORACLE -> "BY DEFAULT";
                };
        var index =
                new MetadataSnapshot.Index(
                        "ix_orders_label",
                        false,
                        type == DatabaseType.SQLSERVER
                                ? "NONCLUSTERED"
                                : type == DatabaseType.ORACLE ? "NORMAL" : "BTREE",
                        null,
                        Map.of(),
                        List.of(new MetadataSnapshot.IndexColumn(1, "label", null, "ASC", false)));
        String stringType =
                type == DatabaseType.ORACLE
                        ? "VARCHAR2"
                        : type == DatabaseType.SQLSERVER ? "nvarchar" : "varchar(40)";
        var result =
                nativeSql(
                        table(
                                type,
                                "orders",
                                List.of(
                                        column("id", raw, "INTEGER", null, identity, Map.of()),
                                        column(
                                                "label",
                                                stringType,
                                                "STRING",
                                                type == DatabaseType.MYSQL ? "订单'默认" : "'订单''默认'",
                                                null,
                                                Map.of())),
                                List.of(pk()),
                                List.of(index)));
        if (type == DatabaseType.ORACLE) {
            assertThat(result.issues())
                    .extracting(DdlExporter.Issue::code)
                    .containsExactly("IDENTITY_OMITTED");
            assertThat(result.sql()).doesNotContain(" AS IDENTITY");
        } else assertThat(result.issues()).isEmpty();
        assertThat(result.sql())
                .contains(
                        "CREATE TABLE",
                        "pk_orders",
                        "CREATE",
                        "ix_orders_label",
                        "订单''默认",
                        "字段 '' 中文");
        assertThat(result.sql())
                .contains(
                        switch (type) {
                            case MYSQL -> "AUTO_INCREMENT";
                            case POSTGRESQL -> "GENERATED BY DEFAULT AS IDENTITY";
                            case ORACLE -> "NUMBER";
                            case SQLSERVER -> "IDENTITY(10,2)";
                        });
    }

    @ParameterizedTest
    @EnumSource(DatabaseType.class)
    void nativeCurrentTimeDefaultsDoNotBecomeIdentityFailures(DatabaseType type) {
        String raw =
                switch (type) {
                    case MYSQL -> "timestamp(6)";
                    case POSTGRESQL -> "timestamp without time zone";
                    case SQLSERVER -> "datetime2";
                    case ORACLE -> "TIMESTAMP(6)";
                };
        String value =
                switch (type) {
                    case MYSQL -> "CURRENT_TIMESTAMP(6)";
                    case POSTGRESQL -> "now()";
                    case SQLSERVER -> "(sysdatetime())";
                    case ORACLE -> "SYSTIMESTAMP";
                };
        var result =
                nativeSql(
                        table(
                                type,
                                "events",
                                List.of(
                                        column(
                                                "id",
                                                raw,
                                                "DATETIME",
                                                value,
                                                type == DatabaseType.MYSQL
                                                        ? "DEFAULT_GENERATED"
                                                        : type == DatabaseType.ORACLE ? "NO" : null,
                                                Map.of())),
                                List.of(),
                                List.of()));
        assertThat(result.sql()).isNotNull().contains("DEFAULT");
        assertThat(result.issues()).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(DatabaseType.class)
    void nativeSimpleGeneratedColumnsAreParsedInsteadOfCopied(DatabaseType type) {
        String raw = type == DatabaseType.ORACLE ? "NUMBER" : "bigint";
        Map<String, String> properties =
                switch (type) {
                    case MYSQL -> Map.of("generation_expression", "id + 1");
                    case POSTGRESQL -> Map.of("generated", "s");
                    case SQLSERVER -> Map.of("computed_expr", "id + 1");
                    case ORACLE -> Map.of("virtual_column", "YES");
                };
        var result =
                nativeSql(
                        table(
                                type,
                                "calculated",
                                List.of(
                                        column("id", raw, "INTEGER", null, null, Map.of()),
                                        column(
                                                "next_id",
                                                raw,
                                                "INTEGER",
                                                type == DatabaseType.ORACLE
                                                        ? "\"id\" + 1"
                                                        : "id + 1",
                                                null,
                                                properties)),
                                List.of(),
                                List.of()));
        assertThat(result.issues()).isEmpty();
        assertThat(result.sql()).contains("next_id", " + 1");
        assertThat(result.sql().split(";", 2)[0])
                .doesNotContain("\"calculated\".", "`calculated`.", "[calculated].");
    }

    @Test
    void checkConstraintsAndFilteredIndexesUseTheExpressionCompiler() {
        var check =
                new MetadataSnapshot.Constraint(
                        "ck_positive", "CHECK", "CHECK (id > 0)", null, null, null, List.of());
        var index =
                new MetadataSnapshot.Index(
                        "ix_positive",
                        false,
                        "BTREE",
                        "id > 0",
                        Map.of(),
                        List.of(new MetadataSnapshot.IndexColumn(1, "id", null, "DESC", false)));
        var result =
                nativeSql(
                        table(
                                DatabaseType.POSTGRESQL,
                                "orders",
                                List.of(column("id", "bigint", "INTEGER", null, null, Map.of())),
                                List.of(check),
                                List.of(index)));
        assertThat(result.issues()).isEmpty();
        assertThat(result.sql())
                .contains("ck_positive", "CHECK (", "ix_positive", " WHERE ", " > 0");
    }

    @Test
    void unsupportedOrdinaryIndexWarnsButUnsupportedUniqueIndexRejectsTheTable() {
        var col = column("id", "bigint", "INTEGER", null, null, Map.of());
        for (boolean unique : List.of(false, true)) {
            var index =
                    new MetadataSnapshot.Index(
                            "ix_special",
                            unique,
                            "SPECIAL",
                            null,
                            Map.of(),
                            List.of(new MetadataSnapshot.IndexColumn(1, "id", null, "ASC", false)));
            var result =
                    nativeSql(
                            table(
                                    DatabaseType.MYSQL,
                                    "orders",
                                    List.of(col),
                                    List.of(),
                                    List.of(index)));
            assertThat(result.sql() == null).isEqualTo(unique);
            assertThat(result.issues())
                    .extracting(DdlExporter.Issue::code)
                    .contains("INDEX_UNSUPPORTED");
        }
    }

    DdlExporter.Input view(String name, String dependency) {
        return new DdlExporter.Input(
                name,
                DatabaseType.POSTGRESQL,
                new MetadataSnapshot.DbObject(
                        new ObjectIdentity("db", "fixture", "VIEW", name, null),
                        null,
                        "SELECT id FROM " + dependency,
                        "AVAILABLE",
                        Map.of(),
                        List.of(column("id", "bigint", "INTEGER", null, null, Map.of())),
                        List.of(),
                        List.of(),
                        List.of(),
                        List.of()));
    }

    @Test
    void selectedViewChainsAreOrderedAndMissingOrCyclicDependenciesAreReported() {
        var base =
                table(
                        DatabaseType.POSTGRESQL,
                        "orders",
                        List.of(column("id", "bigint", "INTEGER", null, null, Map.of())),
                        List.of(),
                        List.of());
        try (var planner = new SqlReadPlanner()) {
            var exporter = new StandardDdlExporter(planner);
            var result =
                    exporter.export(
                            List.of(view("a_final", "z_first"), view("z_first", "orders"), base),
                            null,
                            null,
                            true);
            assertThat(result)
                    .extracting(DdlExporter.Output::key)
                    .containsExactly("orders", "z_first", "a_final");
            assertThat(result).allSatisfy(o -> assertThat(o.sql()).isNotNull());
            assertThat(exporter.export(List.of(view("a", "b"), view("b", "a")), null, null, true))
                    .allSatisfy(
                            o -> {
                                assertThat(o.sql()).isNull();
                                assertThat(o.issues().getFirst().code())
                                        .isEqualTo("CYCLIC_VIEW_DEPENDENCY");
                            });
            assertThat(
                            exporter.export(List.of(view("a", "missing")), null, null, true)
                                    .getFirst()
                                    .sql())
                    .isNull();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"zh-CN", "en"})
    void sqlHeaderContainsOnlyNecessaryDiagnosticsAndCannotBeEscapedByMetadata(String locale) {
        var outputs =
                List.of(
                        new DdlExporter.Output(
                                "ok",
                                "CREATE TABLE x (id BIGINT);",
                                List.of(
                                        new DdlExporter.Issue(
                                                "ok", "INDEX_UNSUPPORTED", "ix\nDROP TABLE z;"))),
                        new DdlExporter.Output(
                                "bad",
                                null,
                                List.of(
                                        new DdlExporter.Issue(
                                                "bad", "TYPE_UNSUPPORTED", "payload"))));
        var request =
                new ExportRequest(
                        null,
                        "1",
                        "DDL",
                        locale,
                        false,
                        "CONVERT",
                        "POSTGRESQL",
                        "safe\r\nDROP TABLE target;");
        var result =
                DdlSql.render(
                        outputs,
                        Map.of("ok", "x\nDROP TABLE x;", "bad", "bad"),
                        "Source\nDROP TABLE leak;",
                        DatabaseType.MYSQL,
                        request,
                        "2026-11-24 23:59:59");
        String sql = new String(result.bytes(), StandardCharsets.UTF_8);
        assertThat(result.status()).isEqualTo("PARTIAL_SUCCESS");
        assertThat(sql)
                .startsWith("-- iDict DDL")
                .contains(
                        "2026-11-24",
                        "[INDEX_UNSUPPORTED]",
                        "[TYPE_UNSUPPORTED]",
                        "CREATE TABLE x");
        assertThat(sql.lines().filter(line -> !line.startsWith("--")))
                .noneMatch(line -> line.contains("DROP"));
        assertThat(sql).doesNotContain("report.json", "README", "manifest.json");
    }

    @Test
    void allFailurePublishesNoSqlAndWarningsHaveASeparateStatus() {
        var bad =
                new DdlExporter.Output(
                        "bad",
                        null,
                        List.of(new DdlExporter.Issue("bad", "TYPE_UNSUPPORTED", "payload")));
        var request = new ExportRequest(null, "1", "DDL", "en", false, "NATIVE", null, null);
        var result =
                DdlSql.render(
                        List.of(bad),
                        Map.of("bad", "bad"),
                        "source",
                        DatabaseType.MYSQL,
                        request,
                        "2026-11-24 00:00:00");
        assertThat(result.status()).isEqualTo("FAILED");
        assertThat(result.bytes()).isEmpty();
        var warning =
                new DdlExporter.Output(
                        "ok",
                        "CREATE TABLE x (id BIGINT);",
                        List.of(new DdlExporter.Issue("ok", "INDEX_UNSUPPORTED", "ix")));
        assertThat(DdlSql.report(List.of(warning), Map.of("ok", "x"), "en").status())
                .isEqualTo("SUCCESS_WITH_WARNINGS");
        var success = new DdlExporter.Output("ok", "CREATE TABLE x (id BIGINT);", List.of());
        String clean =
                new String(
                        DdlSql.render(
                                        List.of(success),
                                        Map.of("ok", "x"),
                                        "source",
                                        DatabaseType.MYSQL,
                                        request,
                                        "2026-11-24 00:00:00")
                                .bytes(),
                        StandardCharsets.UTF_8);
        assertThat(clean).doesNotContain("Warnings:", "Skipped objects:", "EXPORTED");
    }

    @Test
    void rowExpressionsRejectAggregatesSubqueriesAndMissingDefinitions() {
        for (String expression :
                List.of("SUM(id)", "(SELECT id FROM calculated)", "id); DROP TABLE victim; --")) {
            var result =
                    nativeSql(
                            table(
                                    DatabaseType.POSTGRESQL,
                                    "calculated",
                                    List.of(
                                            column("id", "bigint", "INTEGER", null, null, Map.of()),
                                            column(
                                                    "next_id",
                                                    "bigint",
                                                    "INTEGER",
                                                    expression,
                                                    null,
                                                    Map.of("generated", "s"))),
                                    List.of(),
                                    List.of()));
            assertThat(result.sql())
                    .isNotNull()
                    .doesNotContain("SUM(", "SELECT", "DROP", "DEFAULT");
        }
        var result =
                nativeSql(
                        table(
                                DatabaseType.POSTGRESQL,
                                "calculated",
                                List.of(
                                        column(
                                                "id",
                                                "bigint",
                                                "INTEGER",
                                                null,
                                                null,
                                                Map.of("generated", "s"))),
                                List.of(),
                                List.of()));
        assertThat(result.sql()).isNotNull().doesNotContain("SUM(", "SELECT", "DROP", "DEFAULT");
        assertThat(result.issues().getFirst().code()).isEqualTo("GENERATED_OMITTED");
    }

    @Test
    void targetIndexNamesAndMultibyteIdentifiersCannotSilentlyCollide() {
        var columns = List.of(column("id", "bigint", "INTEGER", null, null, Map.of()));
        var indexes =
                List.of(
                        new MetadataSnapshot.Index(
                                "shared_index",
                                false,
                                "BTREE",
                                null,
                                Map.of(),
                                List.of(
                                        new MetadataSnapshot.IndexColumn(
                                                1, "id", null, "ASC", false))));
        try (var planner = new SqlReadPlanner()) {
            var result =
                    new StandardDdlExporter(planner)
                            .export(
                                    List.of(
                                            table(
                                                    DatabaseType.POSTGRESQL,
                                                    "one",
                                                    columns,
                                                    List.of(),
                                                    indexes),
                                            table(
                                                    DatabaseType.POSTGRESQL,
                                                    "two",
                                                    columns,
                                                    List.of(),
                                                    indexes)),
                                    null,
                                    null,
                                    true);
            assertThat(result)
                    .allSatisfy(
                            o -> {
                                assertThat(o.sql()).isNull();
                                assertThat(o.issues().getFirst().code())
                                        .isEqualTo("NAME_COLLISION");
                            });
        }
        assertThat(
                        nativeSql(
                                        table(
                                                DatabaseType.POSTGRESQL,
                                                "中".repeat(22),
                                                columns,
                                                List.of(),
                                                List.of()))
                                .sql())
                .isNull();
    }

    @ParameterizedTest
    @EnumSource(
            value = DatabaseType.class,
            names = {"POSTGRESQL", "ORACLE", "SQLSERVER"})
    void mysqlPrimaryAndRepeatedIndexNamesAreAdaptedForWholeSourceConversion(DatabaseType target) {
        var columns =
                List.of(
                        column("id", "bigint", "INTEGER", null, null, Map.of()),
                        column("label", "varchar(40)", "STRING", null, null, Map.of()));
        var primary =
                new MetadataSnapshot.Constraint(
                        "PRIMARY",
                        "PRIMARY_KEY",
                        null,
                        null,
                        null,
                        null,
                        List.of(new MetadataSnapshot.ConstraintColumn(1, "id", null)));
        var indexes =
                List.of(
                        new MetadataSnapshot.Index(
                                "PRIMARY",
                                true,
                                "BTREE",
                                null,
                                Map.of(),
                                List.of(
                                        new MetadataSnapshot.IndexColumn(
                                                1, "id", null, "ASC", false))),
                        new MetadataSnapshot.Index(
                                "common_name",
                                false,
                                "BTREE",
                                null,
                                Map.of(),
                                List.of(
                                        new MetadataSnapshot.IndexColumn(
                                                1, "label", null, "ASC", false))));
        var inputs = new java.util.ArrayList<DdlExporter.Input>();
        for (int i = 0; i < 108; i++)
            inputs.add(table(DatabaseType.MYSQL, "table_" + i, columns, List.of(primary), indexes));
        try (var planner = new SqlReadPlanner()) {
            var exporter = new StandardDdlExporter(planner);
            var result = exporter.export(inputs, target, "fc", false);
            assertThat(result)
                    .hasSize(108)
                    .allSatisfy(
                            o -> {
                                assertThat(o.sql())
                                        .contains("PRIMARY KEY", "pk_table_", "idx_table_");
                                assertThat(o.issues())
                                        .noneMatch(i -> i.code().equals("NAME_COLLISION"));
                                assertThat(
                                                o.sql()
                                                        .lines()
                                                        .filter(l -> l.startsWith("CREATE INDEX")))
                                        .hasSize(1);
                            });
            java.util.Collections.reverse(inputs);
            assertThat(exporter.export(inputs, target, "fc", false)).isEqualTo(result);
            assertThat(inputs)
                    .allSatisfy(
                            i ->
                                    assertThat(i.object().constraints().getFirst().name())
                                            .isEqualTo("PRIMARY"));
        }
    }

    @Test
    void convertedAuxiliaryNamesFitByteLimitsAndAvoidRealTableNames() {
        var columns = List.of(column("id", "bigint", "INTEGER", null, null, Map.of()));
        var primary =
                new MetadataSnapshot.Constraint(
                        "PRIMARY",
                        "PRIMARY_KEY",
                        null,
                        null,
                        null,
                        null,
                        List.of(new MetadataSnapshot.ConstraintColumn(1, "id", null)));
        var index =
                new MetadataSnapshot.Index(
                        "中".repeat(64),
                        false,
                        "BTREE",
                        null,
                        Map.of(),
                        List.of(new MetadataSnapshot.IndexColumn(1, "id", null, "ASC", false)));
        try (var planner = new SqlReadPlanner()) {
            var result =
                    new StandardDdlExporter(planner)
                            .export(
                                    List.of(
                                            table(
                                                    DatabaseType.MYSQL,
                                                    "orders",
                                                    columns,
                                                    List.of(primary),
                                                    List.of(index)),
                                            table(
                                                    DatabaseType.MYSQL,
                                                    "pk_orders",
                                                    columns,
                                                    List.of(primary),
                                                    List.of())),
                                    DatabaseType.ORACLE,
                                    "fc",
                                    false);
            assertThat(result).allSatisfy(o -> assertThat(o.sql()).isNotNull());
            assertThat(result.getFirst().sql()).contains("CONSTRAINT \"pk_orders_");
            var matcher =
                    java.util.regex.Pattern.compile("(?:CONSTRAINT|CREATE INDEX) \"([^\"]+)\"")
                            .matcher(result.getFirst().sql());
            while (matcher.find())
                assertThat(matcher.group(1).getBytes(StandardCharsets.UTF_8).length)
                        .isLessThanOrEqualTo(30);
        }
    }

    @Test
    void mysqlColumnCharsetAndDateDefaultsArePreservedAndRawSqlDefaultsAreRejected() {
        var result =
                nativeSql(
                        table(
                                DatabaseType.MYSQL,
                                "orders",
                                List.of(
                                        column(
                                                "id",
                                                "varchar(40)",
                                                "STRING",
                                                "text",
                                                null,
                                                Map.of(
                                                        "character_set_name",
                                                        "latin1",
                                                        "collation_name",
                                                        "latin1_bin")),
                                        column(
                                                "created",
                                                "datetime",
                                                "DATETIME",
                                                "2026-11-24 12:13:14",
                                                null,
                                                Map.of())),
                                List.of(),
                                List.of()));
        assertThat(result.issues()).isEmpty();
        assertThat(result.sql())
                .contains(
                        "CHARACTER SET `latin1` COLLATE `latin1_bin`",
                        "DEFAULT '2026-11-24 12:13:14'");
        var rejected =
                nativeSql(
                        table(
                                DatabaseType.MYSQL,
                                "orders",
                                List.of(
                                        column(
                                                "id",
                                                "bigint",
                                                "INTEGER",
                                                "1); DROP TABLE x; --",
                                                null,
                                                Map.of())),
                                List.of(),
                                List.of()));
        assertThat(rejected.sql()).isNotNull().doesNotContain("DROP", "DEFAULT");
        assertThat(rejected.issues())
                .extracting(DdlExporter.Issue::code)
                .containsExactly("DEFAULT_OMITTED");
    }

    @ParameterizedTest
    @EnumSource(
            value = DatabaseType.class,
            names = {"POSTGRESQL", "ORACLE", "SQLSERVER"})
    void commonMysqlTypesAndTimeDefaultsConvertWithExplicitUpdateOmission(DatabaseType target) {
        var input =
                table(
                        DatabaseType.MYSQL,
                        "orders",
                        List.of(
                                column("id", "char(40)", "STRING", null, null, Map.of()),
                                column("rate", "float", "FLOAT", null, null, Map.of()),
                                column("notes", "mediumtext", "STRING", null, null, Map.of()),
                                column(
                                        "created",
                                        "datetime",
                                        "DATETIME",
                                        "CURRENT_TIMESTAMP",
                                        "DEFAULT_GENERATED",
                                        Map.of())),
                        List.of(),
                        List.of());
        try (var planner = new SqlReadPlanner()) {
            var exporter = new StandardDdlExporter(planner);
            var output = exporter.export(List.of(input), target, "fc", false).getFirst();
            assertThat(output.sql())
                    .contains(
                            switch (target) {
                                case ORACLE -> "CHAR(40 CHAR)";
                                case SQLSERVER -> "NCHAR(80)";
                                default -> "CHAR(40)";
                            });
            assertThat(output.sql())
                    .contains(target == DatabaseType.ORACLE ? "BINARY_FLOAT" : "REAL");
            assertThat(output.sql())
                    .contains(
                            switch (target) {
                                case ORACLE -> "CLOB";
                                case SQLSERVER -> "NVARCHAR(MAX)";
                                default -> "TEXT";
                            });
            assertThat(output.issues())
                    .extracting(DdlExporter.Issue::code)
                    .contains("TYPE_DATE_RANGE_REVIEW", "DEFAULT_TIME_REVIEW", "COLLATION_REVIEW");
            if (target == DatabaseType.ORACLE)
                assertThat(output.issues())
                        .extracting(DdlExporter.Issue::code)
                        .contains("TYPE_EMPTY_STRING_NULL");
            var auto =
                    table(
                            DatabaseType.MYSQL,
                            "automatic",
                            List.of(
                                    column(
                                            "updated",
                                            "datetime",
                                            "DATETIME",
                                            "CURRENT_TIMESTAMP",
                                            "DEFAULT_GENERATED on update CURRENT_TIMESTAMP",
                                            Map.of())),
                            List.of(),
                            List.of());
            var rejected = exporter.export(List.of(auto), target, "fc", false).getFirst();
            assertThat(rejected.sql()).isNotNull().contains("DEFAULT").doesNotContain("ON UPDATE");
            assertThat(rejected.issues())
                    .extracting(DdlExporter.Issue::code)
                    .containsExactly(
                            "TYPE_DATE_RANGE_REVIEW",
                            "DEFAULT_TIME_REVIEW",
                            "ON_UPDATE_OMITTED",
                            "COLLATION_REVIEW");
        }
    }
}
