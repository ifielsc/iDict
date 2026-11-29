// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict;

import static org.assertj.core.api.Assertions.assertThat;

import com.ifielsc.idict.connector.catalog.OracleMetadataReader;
import com.ifielsc.idict.connector.ddl.StandardDdlExporter;
import com.ifielsc.idict.connector.query.SqlReadPlanner;
import com.ifielsc.idict.spi.DatabaseType;
import com.ifielsc.idict.spi.DdlExporter;
import com.ifielsc.idict.spi.ReadScope;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.support.EncodedResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

@EnabledIfSystemProperty(named = "idict.oracleRoot", matches = ".+")
class NativeOracleDdlTest {
    @Test
    void collectedOracle11gTableWithLobExecutesInIndependentTarget() throws Exception {
        try (var source = OracleFixture.connect("reader");
                var target = OracleFixture.connect("ddl");
                var planner = new SqlReadPlanner()) {
            var snapshot =
                    new OracleMetadataReader()
                            .read(
                                    source,
                                    new ReadScope(
                                            "ORCL",
                                            OracleFixture.account("source")
                                                    .path("username")
                                                    .asText(),
                                            100,
                                            10000,
                                            1048576,
                                            30));
            var room =
                    snapshot.objects().stream()
                            .filter(o -> o.identity().objectName().equals("CAMPUS_ROOM"))
                            .findFirst()
                            .orElseThrow();
            assertThat(room.indexes()).noneMatch(i -> i.method().equals("LOB"));
            var output =
                    new StandardDdlExporter(planner)
                            .export(
                                    List.of(
                                            new DdlExporter.Input(
                                                    "room", DatabaseType.ORACLE, room)),
                                    null,
                                    null,
                                    true)
                            .getFirst();
            assertThat(output.issues()).isEmpty();
            assertThat(output.sql()).doesNotContain(" AS IDENTITY");
            ScriptUtils.executeSqlScript(
                    target,
                    new EncodedResource(
                            new ByteArrayResource(output.sql().getBytes(StandardCharsets.UTF_8)),
                            StandardCharsets.UTF_8));
            try (var statement = target.createStatement();
                    var rows = statement.executeQuery("SELECT * FROM CAMPUS_ROOM WHERE 1=0")) {
                assertThat(rows.getMetaData().getColumnCount()).isEqualTo(5);
                assertThat(rows.getMetaData().getColumnTypeName(5)).isEqualTo("CLOB");
            }
            Files.writeString(
                    java.nio.file.Path.of(
                            System.getProperty("idict.reportRoot"), "native-oracle-11g.sql"),
                    output.sql());
        }
    }
}
