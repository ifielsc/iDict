// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ifielsc.idict.connector.ddl.StandardDdlExporter;
import com.ifielsc.idict.connector.query.SqlReadPlanner;
import com.ifielsc.idict.core.export.DdlSql;
import com.ifielsc.idict.spi.DatabaseType;
import com.ifielsc.idict.spi.DdlExporter;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Optional offline compiler audit of an environment-owned, already-collected metadata snapshot. */
@EnabledIfSystemProperty(named = "idict.ddlAuditRoot", matches = ".+")
class DdlMetadataAuditTest {
    @Test
    void collectedMetadataDoesNotFailBecauseOfAuxiliaryNames() throws Exception {
        Path root = Path.of(System.getProperty("idict.ddlAuditRoot"));
        var json = new ObjectMapper();
        List<DdlExporter.Input> inputs =
                json.readValue(
                        root.resolve("collected-structure.json").toFile(),
                        json.getTypeFactory()
                                .constructCollectionType(List.class, DdlExporter.Input.class));
        var names =
                inputs.stream()
                        .collect(
                                Collectors.toMap(
                                        DdlExporter.Input::key,
                                        i -> i.object().identity().objectName()));
        var reports = new LinkedHashMap<String, com.ifielsc.idict.contract.export.DdlReport>();
        try (var planner = new SqlReadPlanner()) {
            for (String schema : List.of("", "fc")) {
                for (var target : DatabaseType.values()) {
                    var output =
                            new StandardDdlExporter(planner)
                                    .export(inputs, target, schema, target == DatabaseType.MYSQL);
                    var report = DdlSql.report(output, names, "zh-CN");
                    reports.put(
                            target.name() + (schema.isEmpty() ? "-unqualified" : "-qualified"),
                            report);
                    assertThat(report.exportedCount()).isEqualTo(inputs.size());
                    assertThat(report.skippedCount()).isZero();
                    assertThat(
                                    report.issues().stream()
                                            .filter(i -> i.code().equals("COLLATION_REVIEW"))
                                            .count())
                            .isEqualTo(target == DatabaseType.MYSQL ? 0L : 1L);
                    assertThat(report.issues()).noneMatch(i -> i.severity().equals("ERROR"));
                    var request =
                            new com.ifielsc.idict.contract.export.ExportRequest(
                                    null,
                                    "1",
                                    "DDL",
                                    "zh-CN",
                                    false,
                                    target == DatabaseType.MYSQL ? "NATIVE" : "CONVERT",
                                    target == DatabaseType.MYSQL ? null : target.name(),
                                    schema);
                    var rendered =
                            DdlSql.render(
                                    output,
                                    names,
                                    "Offline collected structure",
                                    DatabaseType.MYSQL,
                                    request,
                                    "2026-11-25 12:00:00");
                    assertThat(rendered.bytes()).isNotEmpty();
                }
            }
        }
        json.writerWithDefaultPrettyPrinter()
                .writeValue(
                        root.resolve("candidate-preflight.json").toFile(),
                        Map.of(
                                "result",
                                reports.values().stream()
                                                .allMatch(
                                                        r ->
                                                                r.exportedCount() > 0
                                                                        && r.issues().stream()
                                                                                .noneMatch(
                                                                                        i ->
                                                                                                i.code()
                                                                                                        .equals(
                                                                                                                "NAME_COLLISION")))
                                        ? "PASS"
                                        : "FAIL",
                                "reports",
                                reports));
        reports.values()
                .forEach(
                        report -> {
                            assertThat(report.issues())
                                    .noneMatch(i -> i.code().equals("NAME_COLLISION"));
                            assertThat(report.exportedCount()).isPositive();
                        });
    }
}
