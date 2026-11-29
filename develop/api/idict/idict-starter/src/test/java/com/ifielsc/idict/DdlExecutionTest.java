// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ifielsc.idict.connector.IdentifierQuoter;
import com.ifielsc.idict.connector.ddl.StandardDdlExporter;
import com.ifielsc.idict.connector.query.SqlReadPlanner;
import com.ifielsc.idict.contract.export.ExportRequest;
import com.ifielsc.idict.core.export.DdlSql;
import com.ifielsc.idict.spi.DatabaseType;
import com.ifielsc.idict.spi.DdlExporter;
import com.ifielsc.idict.spi.MetadataSnapshot;
import com.ifielsc.idict.spi.ObjectIdentity;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Opt-in execution solely against explicitly registered iDict test-owner resources. */
@EnabledIfSystemProperty(named = "idict.ddlExecutionRoot", matches = ".+")
class DdlExecutionTest {
    @Test
    void registeredOracleAndSqlServerExecuteNativeAndConvertedFiles() throws Exception {
        Path root = Path.of(System.getProperty("idict.ddlExecutionRoot"));
        var secrets =
                new ObjectMapper()
                        .readTree(Path.of(System.getProperty("idict.ddlSecrets")).toFile());
        Files.createDirectories(root.resolve("output"));
        var evidence = new ArrayList<Map<String, Object>>();
        for (DatabaseType target :
                java.util.Arrays.stream(
                                System.getProperty("idict.ddlTargets", "ORACLE,SQLSERVER")
                                        .split(","))
                        .map(DatabaseType::valueOf)
                        .toList()) {
            String schema =
                    target == DatabaseType.ORACLE ? secrets.path("oracleUsername").asText() : "dbo";
            try (var connection =
                            DriverManager.getConnection(
                                    target == DatabaseType.ORACLE
                                            ? secrets.path("oracleUrl").asText()
                                            : secrets.path("sqlserverUrl").asText(),
                                    secrets.path(
                                                    target == DatabaseType.ORACLE
                                                            ? "oracleUsername"
                                                            : "sqlserverUsername")
                                            .asText(),
                                    secrets.path(
                                                    target == DatabaseType.ORACLE
                                                            ? "oracleOwner"
                                                            : "sqlserverOwner")
                                            .asText());
                    var planner = new SqlReadPlanner()) {
                for (boolean qualify : List.of(true, false)) {
                    String requestedSchema = qualify ? schema : "";
                    for (DatabaseType source : DatabaseType.values()) {
                        String prefix =
                                "p5_"
                                        + UUID.randomUUID()
                                                .toString()
                                                .replace("-", "")
                                                .substring(0, 12);
                        String parent = prefix + "p", child = prefix + "c", view = prefix + "v";
                        String raw = source == DatabaseType.ORACLE ? "NUMBER" : "bigint";
                        var id =
                                new MetadataSnapshot.Column(
                                        "id",
                                        1,
                                        raw,
                                        "INTEGER",
                                        null,
                                        19,
                                        0,
                                        false,
                                        null,
                                        source == target && target == DatabaseType.SQLSERVER
                                                ? "10,2"
                                                : null,
                                        "编号 ' 中文",
                                        Map.of());
                        var label =
                                new MetadataSnapshot.Column(
                                        "label",
                                        2,
                                        source == DatabaseType.ORACLE
                                                ? "VARCHAR2"
                                                : source == DatabaseType.SQLSERVER
                                                        ? "nvarchar"
                                                        : "varchar(40)",
                                        "STRING",
                                        40L,
                                        null,
                                        null,
                                        true,
                                        source == DatabaseType.MYSQL ? "合成'默认" : "'合成''默认'",
                                        null,
                                        "说明",
                                        Map.of());
                        var parentId = new ObjectIdentity("fixture", schema, "TABLE", parent, null);
                        var parentColumns = new ArrayList<>(List.of(id, label));
                        if (source == DatabaseType.MYSQL) {
                            parentColumns.add(
                                    new MetadataSnapshot.Column(
                                            "code",
                                            3,
                                            "char(10)",
                                            "STRING",
                                            10L,
                                            null,
                                            null,
                                            true,
                                            null,
                                            "",
                                            null,
                                            Map.of()));
                            parentColumns.add(
                                    new MetadataSnapshot.Column(
                                            "rate", 4, "float", "FLOAT", null, null, null, true,
                                            null, "", null, Map.of()));
                            parentColumns.add(
                                    new MetadataSnapshot.Column(
                                            "notes",
                                            5,
                                            "mediumtext",
                                            "STRING",
                                            16777215L,
                                            null,
                                            null,
                                            true,
                                            null,
                                            "",
                                            null,
                                            Map.of()));
                            parentColumns.add(
                                    new MetadataSnapshot.Column(
                                            "created",
                                            6,
                                            "datetime",
                                            "DATETIME",
                                            null,
                                            null,
                                            0,
                                            true,
                                            "CURRENT_TIMESTAMP",
                                            "DEFAULT_GENERATED on update CURRENT_TIMESTAMP",
                                            null,
                                            Map.of()));
                        }
                        parentColumns.add(
                                new MetadataSnapshot.Column(
                                        "omitted_default",
                                        7,
                                        raw,
                                        "INTEGER",
                                        null,
                                        19,
                                        0,
                                        true,
                                        "unsupported_function()",
                                        null,
                                        "Default omitted",
                                        Map.of()));
                        parentColumns.add(
                                new MetadataSnapshot.Column(
                                        "omitted_computed",
                                        8,
                                        raw,
                                        "INTEGER",
                                        null,
                                        19,
                                        0,
                                        true,
                                        null,
                                        null,
                                        "Expression omitted",
                                        Map.of("computed_expr", "unsupported_function()")));
                        if (source == target)
                            parentColumns.add(
                                    new MetadataSnapshot.Column(
                                            "calculated",
                                            3,
                                            raw,
                                            "INTEGER",
                                            null,
                                            19,
                                            0,
                                            true,
                                            "\"id\" + 1",
                                            null,
                                            null,
                                            target == DatabaseType.ORACLE
                                                    ? Map.of("virtual_column", "YES")
                                                    : Map.of("computed_expr", "[id] + 1")));
                        var p =
                                new DdlExporter.Input(
                                        parent,
                                        source,
                                        new MetadataSnapshot.DbObject(
                                                parentId,
                                                "父表 ' 中文",
                                                null,
                                                "NOT_APPLICABLE",
                                                Map.of(),
                                                parentColumns,
                                                List.of(
                                                        new MetadataSnapshot.Constraint(
                                                                source == DatabaseType.MYSQL
                                                                        ? "PRIMARY"
                                                                        : prefix + "pk",
                                                                "PRIMARY_KEY",
                                                                null,
                                                                null,
                                                                null,
                                                                null,
                                                                List.of(
                                                                        new MetadataSnapshot
                                                                                .ConstraintColumn(
                                                                                1, "id", null))),
                                                        new MetadataSnapshot.Constraint(
                                                                prefix + "ck",
                                                                "CHECK",
                                                                q(source, "id") + " > 0",
                                                                null,
                                                                null,
                                                                null,
                                                                List.of())),
                                                List.of(
                                                        new MetadataSnapshot.Index(
                                                                prefix + "ix",
                                                                false,
                                                                source == DatabaseType.ORACLE
                                                                        ? "NORMAL"
                                                                        : source
                                                                                        == DatabaseType
                                                                                                .SQLSERVER
                                                                                ? "NONCLUSTERED"
                                                                                : "BTREE",
                                                                null,
                                                                Map.of(),
                                                                List.of(
                                                                        new MetadataSnapshot
                                                                                .IndexColumn(
                                                                                1, "label", null,
                                                                                "ASC", false)))),
                                                List.of(),
                                                List.of()));
                        var childColumn =
                                new MetadataSnapshot.Column(
                                        "id", 1, raw, "INTEGER", null, 19, 0, true, null, null,
                                        null, Map.of());
                        var c =
                                new DdlExporter.Input(
                                        child,
                                        source,
                                        new MetadataSnapshot.DbObject(
                                                new ObjectIdentity(
                                                        "fixture", schema, "TABLE", child, null),
                                                null,
                                                null,
                                                "NOT_APPLICABLE",
                                                Map.of(),
                                                List.of(childColumn),
                                                List.of(
                                                        new MetadataSnapshot.Constraint(
                                                                source == DatabaseType.MYSQL
                                                                        ? "PRIMARY"
                                                                        : prefix + "cpk",
                                                                "PRIMARY_KEY",
                                                                null,
                                                                null,
                                                                null,
                                                                null,
                                                                List.of(
                                                                        new MetadataSnapshot
                                                                                .ConstraintColumn(
                                                                                1, "id", null))),
                                                        new MetadataSnapshot.Constraint(
                                                                prefix + "fk",
                                                                "FOREIGN_KEY",
                                                                null,
                                                                parentId,
                                                                "NO ACTION",
                                                                "CASCADE",
                                                                List.of(
                                                                        new MetadataSnapshot
                                                                                .ConstraintColumn(
                                                                                1, "id", "id")))),
                                                List.of(),
                                                List.of(),
                                                List.of()));
                        var v =
                                new DdlExporter.Input(
                                        view,
                                        source,
                                        new MetadataSnapshot.DbObject(
                                                new ObjectIdentity(
                                                        "fixture", schema, "VIEW", view, null),
                                                "视图备注",
                                                "SELECT "
                                                        + q(source, "id")
                                                        + " FROM "
                                                        + q(source, parent),
                                                "AVAILABLE",
                                                Map.of(),
                                                List.of(childColumn),
                                                List.of(),
                                                List.of(),
                                                List.of(),
                                                List.of()));
                        try {
                            var outputs =
                                    new StandardDdlExporter(planner)
                                            .export(
                                                    List.of(v, c, p),
                                                    target,
                                                    requestedSchema,
                                                    source == target);
                            assertThat(outputs)
                                    .allSatisfy(
                                            o ->
                                                    assertThat(o.sql())
                                                            .as(o.key() + " " + o.issues())
                                                            .isNotNull());
                            var request =
                                    new ExportRequest(
                                            null,
                                            "1",
                                            "DDL",
                                            "zh-CN",
                                            false,
                                            source == target ? "NATIVE" : "CONVERT",
                                            source == target ? null : target.name(),
                                            requestedSchema);
                            byte[] bytes =
                                    DdlSql.render(
                                                    outputs,
                                                    Map.of(
                                                            parent, parent, child, child, view,
                                                            view),
                                                    "合成验证库",
                                                    source,
                                                    request,
                                                    "2026-11-24 00:00:00")
                                            .bytes();
                            String sql = new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
                            Files.write(
                                    root.resolve(
                                            "output/"
                                                    + source
                                                    + "-"
                                                    + target
                                                    + (qualify ? "-qualified" : "-unqualified")
                                                    + ".sql"),
                                    bytes);
                            execute(connection, target, sql);
                            try (var statement = connection.createStatement();
                                    var rows =
                                            statement.executeQuery(
                                                    "SELECT COUNT(*) FROM "
                                                            + q(target, schema)
                                                            + "."
                                                            + q(target, view))) {
                                assertThat(rows.next()).isTrue();
                                assertThat(rows.getInt(1)).isZero();
                            }
                            evidence.add(
                                    Map.of(
                                            "source",
                                            source.name(),
                                            "target",
                                            target.name(),
                                            "qualified",
                                            qualify,
                                            "objects",
                                            3,
                                            "result",
                                            "PASS",
                                            "serverVersion",
                                            connection.getMetaData().getDatabaseProductVersion(),
                                            "sourceEvidence",
                                            "synthetic metadata; target JDBC execution"));
                        } finally {
                            for (String name : List.of(view, child, parent)) {
                                try (var statement = connection.createStatement()) {
                                    statement.execute(
                                            "DROP "
                                                    + (name.equals(view) ? "VIEW " : "TABLE ")
                                                    + q(target, schema)
                                                    + "."
                                                    + q(target, name));
                                } catch (java.sql.SQLException e) {
                                    if (!(target == DatabaseType.ORACLE && e.getErrorCode() == 942)
                                            && !(target == DatabaseType.SQLSERVER
                                                    && e.getErrorCode() == 3701)) throw e;
                                }
                            }
                        }
                    }
                }
            }
        }
        Files.writeString(
                root.resolve("execution-verification.json"),
                new ObjectMapper()
                        .writerWithDefaultPrettyPrinter()
                        .writeValueAsString(Map.of("result", "PASS", "checks", evidence)));
    }

    private String q(DatabaseType type, String name) {
        return IdentifierQuoter.quote(type, name);
    }

    void execute(Connection connection, DatabaseType type, String sql) throws Exception {
        if (type == DatabaseType.SQLSERVER) {
            for (String batch : sql.split("(?m)^GO\\s*$"))
                if (!batch.isBlank()) {
                    try (var statement = connection.createStatement()) {
                        statement.execute(batch);
                    }
                }
            return;
        }
        var current = new StringBuilder();
        boolean quote = false, line = false;
        for (int i = 0; i < sql.length(); i++) {
            char ch = sql.charAt(i);
            if (line) {
                if (ch == '\n') line = false;
                else continue;
            }
            if (!quote && ch == '-' && i + 1 < sql.length() && sql.charAt(i + 1) == '-') {
                line = true;
                i++;
                continue;
            }
            if (ch == '\'') {
                if (quote && i + 1 < sql.length() && sql.charAt(i + 1) == '\'') {
                    current.append("''");
                    i++;
                    continue;
                }
                quote = !quote;
            }
            if (ch == ';' && !quote) {
                try (var statement = connection.createStatement()) {
                    statement.execute(current.toString());
                }
                current.setLength(0);
            } else current.append(ch);
        }
        assertThat(current.toString().trim()).isEmpty();
    }
}
