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

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

class DdlCompatibilityTest {
    MetadataSnapshot.Column column(
            String raw,
            String normal,
            Long length,
            Integer precision,
            Integer scale,
            Map<String, String> properties) {
        return new MetadataSnapshot.Column(
                "campus_value",
                1,
                raw,
                normal,
                length,
                precision,
                scale,
                true,
                null,
                null,
                null,
                properties);
    }

    DdlExporter.Output convert(
            DatabaseType source, DatabaseType target, MetadataSnapshot.Column c) {
        var table =
                new MetadataSnapshot.DbObject(
                        new ObjectIdentity("campus", "campus", "TABLE", "campus_measurement", null),
                        null,
                        null,
                        "NOT_APPLICABLE",
                        Map.of(),
                        List.of(c),
                        List.of(),
                        List.of(),
                        List.of(),
                        List.of());
        try (var planner = new SqlReadPlanner()) {
            return new StandardDdlExporter(planner)
                    .export(
                            List.of(new DdlExporter.Input("campus", source, table)),
                            target,
                            "",
                            source == target)
                    .getFirst();
        }
    }

    @Test
    void commonFixedPointTypesCompileAcrossAllSixteenDialectPairs() {
        for (var source : DatabaseType.values())
            for (var target : DatabaseType.values()) {
                String raw =
                        source == DatabaseType.ORACLE
                                ? "NUMBER"
                                : source == DatabaseType.POSTGRESQL ? "numeric(19,8)" : "decimal";
                var output = convert(source, target, column(raw, "DECIMAL", null, 19, 8, Map.of()));
                assertThat(output.sql())
                        .as(source + " -> " + target)
                        .isNotNull()
                        .contains("(19,8)");
            }
    }

    @Test
    void oracleCharactersUseDeclaredCharactersAndFloatCanLosePrecisionExplicitly() {
        var charType =
                column(
                        "CHAR",
                        "STRING",
                        40L,
                        null,
                        null,
                        Map.of("char_used", "C", "char_length", "10"));
        assertThat(convert(DatabaseType.ORACLE, DatabaseType.MYSQL, charType).sql())
                .contains("CHAR(10)");
        var output =
                convert(
                        DatabaseType.ORACLE,
                        DatabaseType.MYSQL,
                        column("FLOAT", "FLOAT", 22L, 126, null, Map.of()));
        assertThat(output.sql()).contains("DOUBLE");
        assertThat(output.issues())
                .anySatisfy(
                        i -> {
                            assertThat(i.code()).isEqualTo("TYPE_APPROXIMATE");
                            assertThat(i.sourceType()).isEqualTo("FLOAT(126)");
                            assertThat(i.targetType()).isEqualTo("DOUBLE");
                        });
        assertThat(
                        convert(
                                        DatabaseType.ORACLE,
                                        DatabaseType.POSTGRESQL,
                                        column("FLOAT", "FLOAT", 22L, 126, null, Map.of()))
                                .sql())
                .contains("NUMERIC");
        assertThat(
                        convert(
                                        DatabaseType.ORACLE,
                                        DatabaseType.ORACLE,
                                        column("FLOAT", "FLOAT", 22L, 63, null, Map.of()))
                                .sql())
                .contains("FLOAT(63)");
    }

    @Test
    void decimalLimitsDependOnTargetAndRoundingHasCarrySpace() {
        var carry =
                convert(
                        DatabaseType.POSTGRESQL,
                        DatabaseType.SQLSERVER,
                        column("numeric(39,1)", "DECIMAL", null, 39, 1, Map.of()));
        assertThat(carry.sql()).contains("FLOAT(53)").doesNotContain("DECIMAL(38,0)");
        assertThat(carry.issues()).extracting(DdlExporter.Issue::code).contains("TYPE_APPROXIMATE");
        assertThat(
                        convert(
                                        DatabaseType.POSTGRESQL,
                                        DatabaseType.MYSQL,
                                        column("numeric(60,3)", "DECIMAL", null, 60, 3, Map.of()))
                                .sql())
                .contains("DECIMAL(60,3)");
        var scaled =
                convert(
                        DatabaseType.ORACLE,
                        DatabaseType.MYSQL,
                        column("NUMBER", "DECIMAL", 22L, 38, 35, Map.of()));
        assertThat(scaled.sql()).contains("DECIMAL(34,30)");
        assertThat(scaled.issues())
                .extracting(DdlExporter.Issue::code)
                .contains("TYPE_SCALE_REDUCED");
        assertThat(
                        convert(
                                        DatabaseType.ORACLE,
                                        DatabaseType.SQLSERVER,
                                        column("NUMBER", "DECIMAL", 22L, 6, -2, Map.of()))
                                .sql())
                .contains("DECIMAL(8,0)");
        assertThat(
                        convert(
                                        DatabaseType.ORACLE,
                                        DatabaseType.MYSQL,
                                        column("NUMBER", "DECIMAL", 22L, 4, 5, Map.of()))
                                .sql())
                .contains("DECIMAL(5,5)");
        assertThat(
                        convert(
                                        DatabaseType.MYSQL,
                                        DatabaseType.SQLSERVER,
                                        column("bigint unsigned", "INTEGER", null, 20, 0, Map.of()))
                                .sql())
                .contains("DECIMAL(20,0)");
        assertThat(
                        convert(
                                        DatabaseType.POSTGRESQL,
                                        DatabaseType.SQLSERVER,
                                        column(
                                                "numeric(1000,400)",
                                                "DECIMAL",
                                                null,
                                                1000,
                                                400,
                                                Map.of()))
                                .sql())
                .isNull();
    }

    @Test
    void lobBooleanBinaryJsonAndTemporalMappingsKeepFields() {
        assertThat(
                        convert(
                                        DatabaseType.SQLSERVER,
                                        DatabaseType.MYSQL,
                                        column("nvarchar", "STRING", -1L, null, null, Map.of()))
                                .sql())
                .contains("LONGTEXT");
        assertThat(
                        convert(
                                        DatabaseType.ORACLE,
                                        DatabaseType.POSTGRESQL,
                                        column("BLOB", "BINARY", null, null, null, Map.of()))
                                .sql())
                .contains("BYTEA");
        assertThat(
                        convert(
                                        DatabaseType.POSTGRESQL,
                                        DatabaseType.ORACLE,
                                        column("boolean", "BOOLEAN", null, null, null, Map.of()))
                                .sql())
                .contains("NUMBER(1,0)", "IN (0,1)");
        assertThat(
                        convert(
                                        DatabaseType.POSTGRESQL,
                                        DatabaseType.SQLSERVER,
                                        column("jsonb", "JSON", null, null, null, Map.of()))
                                .sql())
                .contains("NVARCHAR(MAX)");
        assertThat(
                        convert(
                                        DatabaseType.ORACLE,
                                        DatabaseType.MYSQL,
                                        column("TIMESTAMP(9)", "DATETIME", null, null, 9, Map.of()))
                                .sql())
                .contains("DATETIME(6)");
        assertThat(
                        convert(
                                        DatabaseType.ORACLE,
                                        DatabaseType.SQLSERVER,
                                        column("TIMESTAMP(9)", "DATETIME", null, null, 9, Map.of()))
                                .sql())
                .contains("DATETIME2(7)");
        assertThat(
                        convert(
                                        DatabaseType.ORACLE,
                                        DatabaseType.MYSQL,
                                        column("DATE", "DATETIME", 7L, null, null, Map.of()))
                                .sql())
                .contains("DATETIME(0)");
        assertThat(
                        convert(
                                        DatabaseType.ORACLE,
                                        DatabaseType.MYSQL,
                                        column(
                                                "TIMESTAMP(9) WITH TIME ZONE",
                                                "DATETIME",
                                                null,
                                                null,
                                                9,
                                                Map.of()))
                                .sql())
                .isNull();
    }

    @Test
    void mysqlAndSqlServerFloatBitBoundariesAreNotInterchanged() {
        assertThat(
                        convert(
                                        DatabaseType.MYSQL,
                                        DatabaseType.POSTGRESQL,
                                        column("float", "FLOAT", null, 24, null, Map.of()))
                                .sql())
                .contains("REAL");
        assertThat(
                        convert(
                                        DatabaseType.MYSQL,
                                        DatabaseType.POSTGRESQL,
                                        column("float(24)", "FLOAT", null, null, null, Map.of()))
                                .sql())
                .contains("REAL");
        assertThat(
                        convert(
                                        DatabaseType.SQLSERVER,
                                        DatabaseType.POSTGRESQL,
                                        column("float(24)", "FLOAT", null, 24, null, Map.of()))
                                .sql())
                .contains("REAL");
    }

    @Test
    void conversionWarningsReachBothLocalizedReportsAndSqlHeaders() {
        var output =
                convert(
                        DatabaseType.ORACLE,
                        DatabaseType.MYSQL,
                        column("FLOAT", "FLOAT", 22L, 126, null, Map.of()));
        for (String locale : List.of("zh-CN", "en")) {
            var report =
                    DdlSql.report(List.of(output), Map.of("campus", "campus_measurement"), locale);
            assertThat(report.status()).isEqualTo("SUCCESS_WITH_WARNINGS");
            assertThat(report.issues())
                    .anySatisfy(
                            issue -> {
                                assertThat(issue.sourceType()).isEqualTo("FLOAT(126)");
                                assertThat(issue.targetType()).isEqualTo("DOUBLE");
                                assertThat(issue.message())
                                        .isNotBlank()
                                        .doesNotContain("TYPE_APPROXIMATE");
                            });
            var request =
                    new ExportRequest(null, "1", "DDL", locale, false, "CONVERT", "MYSQL", null);
            String sql =
                    new String(
                            DdlSql.render(
                                            List.of(output),
                                            Map.of("campus", "campus_measurement"),
                                            "Campus",
                                            DatabaseType.ORACLE,
                                            request,
                                            "2026-12-07 12:00:00")
                                    .bytes(),
                            StandardCharsets.UTF_8);
            assertThat(sql).contains("FLOAT(126) → DOUBLE", "TYPE_APPROXIMATE", "CREATE TABLE");
            assertThat(sql.indexOf("TYPE_APPROXIMATE")).isLessThan(sql.indexOf("CREATE TABLE"));
        }
    }

    @Test
    void mysqlLargeTextKeepsColumnAndExplicitlyOmitsUnsupportedDefault() {
        var c =
                new MetadataSnapshot.Column(
                        "campus_description",
                        1,
                        "text",
                        "STRING",
                        null,
                        null,
                        null,
                        true,
                        "'Description'::text",
                        null,
                        null,
                        Map.of());
        var output = convert(DatabaseType.POSTGRESQL, DatabaseType.MYSQL, c);
        assertThat(output.sql())
                .contains("`campus_description` LONGTEXT")
                .doesNotContain("DEFAULT");
        assertThat(output.issues()).extracting(DdlExporter.Issue::code).contains("DEFAULT_OMITTED");
    }
}
