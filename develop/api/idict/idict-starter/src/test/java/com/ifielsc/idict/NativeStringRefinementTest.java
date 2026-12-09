// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ifielsc.idict.connector.ddl.StandardDdlExporter;
import com.ifielsc.idict.connector.query.SqlReadPlanner;
import com.ifielsc.idict.spi.DatabaseType;
import com.ifielsc.idict.spi.DdlExporter;
import com.ifielsc.idict.spi.MetadataSnapshot;
import com.ifielsc.idict.spi.ObjectIdentity;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Executes only fresh, run-owned tables in explicitly registered iDict test destinations. */
@EnabledIfSystemProperty(named = "idict.stringExecutionRoot", matches = ".+")
class NativeStringRefinementTest {
    @Test
    void registeredTargetsStoreCharacterBoundariesWithBothOraclePolicies() throws Exception {
        var mapper = new ObjectMapper();
        var secrets = mapper.readTree(Path.of(System.getProperty("idict.ddlSecrets")).toFile());
        Path root = Path.of(System.getProperty("idict.stringExecutionRoot"));
        Files.createDirectories(root);
        var evidence = new ArrayList<Map<String, Object>>();
        for (var target :
                java.util.Arrays.stream(
                                System.getProperty("idict.stringTargets", "ORACLE,SQLSERVER")
                                        .split(","))
                        .map(DatabaseType::valueOf)
                        .toList()) {
            assertThat(target)
                    .isIn(DatabaseType.ORACLE, DatabaseType.SQLSERVER, DatabaseType.MYSQL);
            String prefix = target.name().toLowerCase(java.util.Locale.ROOT);
            try (var connection =
                            DriverManager.getConnection(
                                    secrets.path(prefix + "Url").asText(),
                                    secrets.path(prefix + "Username").asText(),
                                    secrets.path(prefix + "Owner").asText());
                    var planner = new SqlReadPlanner()) {
                for (String policy :
                        target == DatabaseType.ORACLE
                                ? List.of("STANDARD", "UNICODE")
                                : List.of("STANDARD")) {
                    for (int n :
                            target == DatabaseType.MYSQL
                                    ? List.of(5000, 16383, 16384, 20000)
                                    : target == DatabaseType.SQLSERVER
                                            ? List.of(100, 1001, 2000, 2001)
                                            : List.of(100, 1001)) {
                        String name =
                                "rf2_"
                                        + UUID.randomUUID()
                                                .toString()
                                                .replace("-", "")
                                                .substring(0, 16);
                        String quoted =
                                target == DatabaseType.ORACLE
                                        ? "\"" + name + "\""
                                        : target == DatabaseType.MYSQL
                                                ? "`" + name + "`"
                                                : "[" + name + "]";
                        String field =
                                target == DatabaseType.ORACLE
                                        ? "\"campus_name\""
                                        : target == DatabaseType.MYSQL
                                                ? "`campus_name`"
                                                : "[campus_name]";
                        var c =
                                new MetadataSnapshot.Column(
                                        "campus_name",
                                        1,
                                        (target == DatabaseType.MYSQL
                                                        ? "character varying("
                                                        : "varchar(")
                                                + n
                                                + ")",
                                        "STRING",
                                        (long) n,
                                        null,
                                        null,
                                        true,
                                        null,
                                        null,
                                        null,
                                        Map.of("character_set_name", "utf8mb4"));
                        var object =
                                new MetadataSnapshot.DbObject(
                                        new ObjectIdentity("campus", "campus", "TABLE", name, null),
                                        null,
                                        null,
                                        "NOT_APPLICABLE",
                                        Map.of(),
                                        List.of(c),
                                        List.of(),
                                        List.of(),
                                        List.of(),
                                        List.of());
                        var output =
                                new StandardDdlExporter(planner)
                                        .export(
                                                List.of(
                                                        new DdlExporter.Input(
                                                                name,
                                                                target == DatabaseType.MYSQL
                                                                        ? DatabaseType.POSTGRESQL
                                                                        : DatabaseType.MYSQL,
                                                                object,
                                                                policy)),
                                                target,
                                                "",
                                                false)
                                        .getFirst();
                        assertThat(output.sql()).isNotNull();
                        Files.writeString(
                                root.resolve(target + "-" + policy + "-" + n + ".sql"),
                                output.sql());
                        boolean created = false;
                        try {
                            try (var st = connection.createStatement()) {
                                st.execute(output.sql().strip().replaceAll(";$", ""));
                                created = true;
                            }
                            // BMP text exercises the registered non-Unicode Oracle database
                            // charset;
                            // national types and SQL Server additionally store supplementary pairs.
                            String value =
                                    (target != DatabaseType.ORACLE || policy.equals("UNICODE")
                                                    ? "🎓"
                                                    : "校")
                                            .repeat(n);
                            try (var insert =
                                    connection.prepareStatement(
                                            "INSERT INTO "
                                                    + quoted
                                                    + " ("
                                                    + field
                                                    + ") VALUES (?)")) {
                                if (output.sql().contains("NCLOB"))
                                    insert.setNCharacterStream(
                                            1, new StringReader(value), value.length());
                                else if (output.sql().contains("CLOB"))
                                    insert.setCharacterStream(
                                            1, new StringReader(value), value.length());
                                else if (target == DatabaseType.ORACLE && policy.equals("UNICODE")
                                        || target == DatabaseType.SQLSERVER)
                                    insert.setNString(1, value);
                                else insert.setString(1, value);
                                assertThat(insert.executeUpdate()).isEqualTo(1);
                            }
                            try (var st = connection.createStatement();
                                    var rows =
                                            st.executeQuery(
                                                    "SELECT " + field + " FROM " + quoted)) {
                                assertThat(rows.next()).isTrue();
                                assertThat(rows.getString(1)).isEqualTo(value);
                            }
                            evidence.add(
                                    Map.of(
                                            "target",
                                            target.name(),
                                            "policy",
                                            policy,
                                            "sourceCharacters",
                                            n,
                                            "utf16Units",
                                            value.length(),
                                            "ddlExecuted",
                                            true,
                                            "roundTrip",
                                            true));
                        } finally {
                            if (created)
                                try (var st = connection.createStatement()) {
                                    st.execute(
                                            "DROP TABLE "
                                                    + quoted
                                                    + (target == DatabaseType.ORACLE
                                                            ? " PURGE"
                                                            : ""));
                                }
                        }
                    }
                }
            }
        }
        mapper.writerWithDefaultPrettyPrinter()
                .writeValue(root.resolve("results.json").toFile(), evidence);
    }
}
