// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict;

import static org.assertj.core.api.Assertions.assertThat;

import com.ifielsc.idict.connector.catalog.CatalogModels;
import com.ifielsc.idict.connector.ddl.StandardDdlExporter;
import com.ifielsc.idict.connector.query.SqlReadPlanner;
import com.ifielsc.idict.contract.export.ExportRequest;
import com.ifielsc.idict.core.export.DdlSql;
import com.ifielsc.idict.core.export.ExportRenderer;
import com.ifielsc.idict.spi.DatabaseType;
import com.ifielsc.idict.spi.DdlExporter;
import com.ifielsc.idict.spi.MetadataSnapshot;
import com.ifielsc.idict.spi.ObjectIdentity;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

class DdlRefinementTest {
    @Test
    void unknownTextLikeTypesAreNotGuessedAndLargeByteTextStillWarns() {
        assertThat(
                        convert(
                                        DatabaseType.POSTGRESQL,
                                        DatabaseType.MYSQL,
                                        null,
                                        column("campus_text", 80L, Map.of()))
                                .sql())
                .isNull();
        assertThat(
                        convert(
                                        DatabaseType.POSTGRESQL,
                                        DatabaseType.MYSQL,
                                        null,
                                        column(
                                                "varchar(80)",
                                                80L,
                                                Map.of("is_user_defined", "true")))
                                .sql())
                .isNull();
        var wide =
                convert(
                        DatabaseType.SQLSERVER,
                        DatabaseType.MYSQL,
                        null,
                        column("varchar", -1L, Map.of()));
        assertThat(wide.issues())
                .extracting(DdlExporter.Issue::code)
                .contains("TYPE_CAPACITY_REVIEW");
    }

    MetadataSnapshot.Column column(String raw, Long length, Map<String, String> properties) {
        return new MetadataSnapshot.Column(
                "campus_name",
                1,
                raw,
                CatalogModels.normalized(raw),
                length,
                null,
                null,
                true,
                null,
                null,
                null,
                properties);
    }

    DdlExporter.Input input(DatabaseType source, MetadataSnapshot.Column column) {
        return new DdlExporter.Input(
                "campus",
                source,
                new MetadataSnapshot.DbObject(
                        new ObjectIdentity("campus", "campus", "TABLE", "campus_building", null),
                        null,
                        null,
                        "NOT_APPLICABLE",
                        Map.of(),
                        List.of(column),
                        List.of(),
                        List.of(),
                        List.of(),
                        List.of()));
    }

    DdlExporter.Output convert(
            DatabaseType source, DatabaseType target, String policy, MetadataSnapshot.Column c) {
        var base = input(source, c);
        try (var planner = new SqlReadPlanner()) {
            var renderer = new ExportRenderer(new StandardDdlExporter(planner), null);
            var request =
                    new ExportRequest(
                            List.of("campus"),
                            "8",
                            "DDL",
                            "zh-CN",
                            false,
                            source == target ? "NATIVE" : "CONVERT",
                            source == target ? null : target.name(),
                            "",
                            false,
                            false,
                            false,
                            policy);
            return renderer.prepareDdl(List.of(base), request).getFirst();
        }
    }

    @Test
    void oraclePolicyFlowsThroughRenamingPreflightAndRenderingWithoutChangingNativeTypes() {
        var c = column("varchar(80)", 80L, Map.of("character_set_name", "utf8mb4"));
        var standard = convert(DatabaseType.MYSQL, DatabaseType.ORACLE, null, c);
        assertThat(standard.sql()).contains("VARCHAR2(80 CHAR)").doesNotContain("NVARCHAR2");
        var unicode = convert(DatabaseType.MYSQL, DatabaseType.ORACLE, "UNICODE", c);
        assertThat(unicode.sql()).contains("NVARCHAR2(160)");
        assertThat(
                        convert(
                                        DatabaseType.MYSQL,
                                        DatabaseType.ORACLE,
                                        "STANDARD",
                                        column("char(10)", 10L, Map.of()))
                                .sql())
                .contains("CHAR(10 CHAR)");
        assertThat(
                        convert(
                                        DatabaseType.MYSQL,
                                        DatabaseType.ORACLE,
                                        "STANDARD",
                                        column("text", null, Map.of()))
                                .sql())
                .contains("CLOB")
                .doesNotContain("NCLOB");
        assertThat(
                        convert(
                                        DatabaseType.MYSQL,
                                        DatabaseType.ORACLE,
                                        "UNICODE",
                                        column("text", null, Map.of()))
                                .sql())
                .contains("NCLOB");
        assertThat(
                        convert(
                                        DatabaseType.SQLSERVER,
                                        DatabaseType.ORACLE,
                                        "STANDARD",
                                        column("nvarchar", 80L, Map.of()))
                                .sql())
                .contains("NVARCHAR2(80)");
        var nativeColumn = column("VARCHAR2", 80L, Map.of("char_used", "B", "char_length", "80"));
        assertThat(convert(DatabaseType.ORACLE, DatabaseType.ORACLE, null, nativeColumn).sql())
                .contains("VARCHAR2(80 BYTE)");
    }

    @Test
    void stringCapacityUsesTargetEncodingInsteadOfBlindlyCopyingLength() {
        assertThat(
                        convert(
                                        DatabaseType.POSTGRESQL,
                                        DatabaseType.MYSQL,
                                        null,
                                        column("character varying(5000)", 5000L, Map.of()))
                                .sql())
                .contains("VARCHAR(5000)")
                .doesNotContain("LONGTEXT");
        assertThat(
                        convert(
                                        DatabaseType.POSTGRESQL,
                                        DatabaseType.MYSQL,
                                        null,
                                        column("character varying(20000)", 20000L, Map.of()))
                                .sql())
                .contains("MEDIUMTEXT");
        assertThat(
                        convert(
                                        DatabaseType.MYSQL,
                                        DatabaseType.SQLSERVER,
                                        null,
                                        column(
                                                "varchar(100)",
                                                100L,
                                                Map.of("character_set_name", "utf8mb4")))
                                .sql())
                .contains("NVARCHAR(200)");
        assertThat(
                        convert(
                                        DatabaseType.MYSQL,
                                        DatabaseType.SQLSERVER,
                                        null,
                                        column(
                                                "varchar(100)",
                                                100L,
                                                Map.of("character_set_name", "utf8mb3")))
                                .sql())
                .contains("NVARCHAR(100)");
        assertThat(
                        convert(
                                        DatabaseType.MYSQL,
                                        DatabaseType.SQLSERVER,
                                        null,
                                        column("varchar(2001)", 2001L, Map.of()))
                                .sql())
                .contains("NVARCHAR(MAX)");
        assertThat(
                        convert(
                                        DatabaseType.POSTGRESQL,
                                        DatabaseType.ORACLE,
                                        "STANDARD",
                                        column("character varying(1000)", 1000L, Map.of()))
                                .sql())
                .contains("VARCHAR2(1000 CHAR)");
        assertThat(
                        convert(
                                        DatabaseType.POSTGRESQL,
                                        DatabaseType.ORACLE,
                                        "STANDARD",
                                        column("character varying(1001)", 1001L, Map.of()))
                                .sql())
                .contains("CLOB");
    }

    @Test
    void ordinaryStringsGenerateAcrossAllSixteenPairs() {
        for (var source : DatabaseType.values())
            for (var target : DatabaseType.values()) {
                String raw =
                        switch (source) {
                            case MYSQL -> "varchar(20)";
                            case POSTGRESQL -> "character varying(20)";
                            case SQLSERVER -> "nvarchar";
                            case ORACLE -> "VARCHAR2";
                        };
                var result =
                        convert(
                                source,
                                target,
                                null,
                                column(raw, 20L, Map.of("char_length", "20", "char_used", "C")));
                assertThat(result.sql()).as(source + " -> " + target).isNotBlank();
            }
    }

    @Test
    void knownSmallTextCapacityDoesNotWarnButLargeCapacityReductionDoes() {
        var small =
                convert(
                        DatabaseType.MYSQL,
                        DatabaseType.POSTGRESQL,
                        null,
                        column("text", null, Map.of()));
        assertThat(small.issues())
                .extracting(DdlExporter.Issue::code)
                .doesNotContain("TYPE_CAPACITY_REVIEW");
        var large =
                convert(
                        DatabaseType.MYSQL,
                        DatabaseType.POSTGRESQL,
                        null,
                        column("longtext", null, Map.of()));
        assertThat(large.issues())
                .extracting(DdlExporter.Issue::code)
                .contains("TYPE_CAPACITY_REVIEW");
    }

    @Test
    void longYearMoneyAndLegacyFloatMappingsRetainColumnsAndRealLimitations() {
        assertThat(
                        convert(
                                        DatabaseType.ORACLE,
                                        DatabaseType.MYSQL,
                                        null,
                                        column("LONG", null, Map.of()))
                                .sql())
                .contains("LONGTEXT");
        assertThat(
                        convert(
                                        DatabaseType.ORACLE,
                                        DatabaseType.MYSQL,
                                        null,
                                        column("LONG RAW", null, Map.of()))
                                .sql())
                .contains("LONGBLOB");
        assertThat(
                        convert(
                                        DatabaseType.MYSQL,
                                        DatabaseType.ORACLE,
                                        null,
                                        column("year", null, Map.of()))
                                .sql())
                .contains("NUMBER(4,0)");
        assertThat(
                        convert(
                                        DatabaseType.POSTGRESQL,
                                        DatabaseType.MYSQL,
                                        null,
                                        column("money", null, Map.of("money_scale", "2")))
                                .sql())
                .contains("DECIMAL(19,2)");
        assertThat(
                        convert(
                                        DatabaseType.POSTGRESQL,
                                        DatabaseType.MYSQL,
                                        null,
                                        column("money", null, Map.of()))
                                .sql())
                .isNull();
        assertThat(
                        convert(
                                        DatabaseType.MYSQL,
                                        DatabaseType.POSTGRESQL,
                                        null,
                                        column("float(24)", null, Map.of()))
                                .sql())
                .contains("REAL")
                .doesNotContain("DOUBLE");
        assertThat(
                        convert(
                                        DatabaseType.MYSQL,
                                        DatabaseType.POSTGRESQL,
                                        null,
                                        column("float(25)", null, Map.of()))
                                .sql())
                .contains("DOUBLE PRECISION");
        assertThat(
                        convert(
                                        DatabaseType.MYSQL,
                                        DatabaseType.SQLSERVER,
                                        null,
                                        column("double(12,2) unsigned", null, Map.of()))
                                .sql())
                .contains("FLOAT(53)");
        assertThat(
                        convert(
                                        DatabaseType.SQLSERVER,
                                        DatabaseType.MYSQL,
                                        null,
                                        column("binary", 8L, Map.of()))
                                .sql())
                .contains("BINARY(8)")
                .doesNotContain("VARBINARY");
    }

    @Test
    void groupedWarningsKeepEveryMemberAndAreConsistentWithSqlNotesInBothLanguages() {
        var issues =
                List.of(
                        new DdlExporter.Issue(
                                "campus",
                                "TYPE_SCALE_REDUCED",
                                "area",
                                "NUMBER(38,35)",
                                "DECIMAL(34,30)"),
                        new DdlExporter.Issue(
                                "campus",
                                "TYPE_SCALE_REDUCED",
                                "capacity",
                                "NUMBER(36,34)",
                                "DECIMAL(33,30)"),
                        new DdlExporter.Issue("campus", "NOT_NULL_NAME_OMITTED", "nn_name"),
                        new DdlExporter.Issue("campus", "COLLATION_REVIEW", ""));
        var outputs =
                List.of(
                        new DdlExporter.Output(
                                "campus", "CREATE TABLE campus (area DECIMAL(34,30));", issues));
        for (String locale : List.of("zh-CN", "en")) {
            var report = DdlSql.report(outputs, Map.of("campus", "campus_building"), locale);
            assertThat(report.warningCount()).isEqualTo(2);
            assertThat(
                            report.groups().stream()
                                    .filter(g -> g.severity().equals("WARNING"))
                                    .toList())
                    .hasSize(1);
            assertThat(
                            report.groups().stream()
                                    .filter(g -> g.code().equals("TYPE_SCALE_REDUCED"))
                                    .findFirst()
                                    .orElseThrow()
                                    .issues())
                    .hasSize(2);
            var request =
                    new ExportRequest(
                            List.of("campus"), "8", "DDL", locale, false, "CONVERT", "MYSQL", null);
            String sql =
                    new String(
                            DdlSql.render(
                                            outputs,
                                            Map.of("campus", "campus_building"),
                                            "campus",
                                            DatabaseType.ORACLE,
                                            request,
                                            "2026-12-08 12:00:00")
                                    .bytes(),
                            StandardCharsets.UTF_8);
            assertThat(sql)
                    .contains("area", "capacity", "nn_name", "NUMBER(38,35)", "NUMBER(36,34)");
            assertThat(sql.split("\\[TYPE_SCALE_REDUCED\\]", -1)).hasSize(2);
        }
        var notesOnly =
                DdlSql.report(
                        List.of(
                                new DdlExporter.Output(
                                        "campus",
                                        "CREATE TABLE campus (id INT);",
                                        issues.subList(2, 4))),
                        Map.of("campus", "campus"),
                        "zh-CN");
        assertThat(notesOnly.status()).isEqualTo("SUCCESS");
        assertThat(notesOnly.warningCount()).isZero();
    }
}
