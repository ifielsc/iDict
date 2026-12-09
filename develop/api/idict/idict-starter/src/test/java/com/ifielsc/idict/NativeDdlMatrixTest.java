// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ifielsc.idict.connector.catalog.CatalogModels;
import com.ifielsc.idict.connector.ddl.StandardDdlExporter;
import com.ifielsc.idict.connector.query.SqlReadPlanner;
import com.ifielsc.idict.spi.DatabaseType;
import com.ifielsc.idict.spi.DdlExporter;
import com.ifielsc.idict.spi.MetadataSnapshot;
import com.ifielsc.idict.spi.ObjectIdentity;

import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Test-only owners execute generated SQL in registered synthetic resources, never product sources.
 */
@EnabledIfSystemProperty(named = "idict.ddlRoot", matches = ".+")
class NativeDdlMatrixTest {
    private final ObjectMapper json = new ObjectMapper();
    private final Path root = Path.of(System.getProperty("idict.ddlRoot"));

    private String secret(String key) throws Exception {
        return json.readTree(root.resolve("secrets/ddl-targets.json").toFile()).path(key).asText();
    }

    private String fixtureSecret(String key) throws Exception {
        return json.readTree(
                        Path.of(
                                        System.getProperty("idict.fixtureRoot"),
                                        "secrets/source-fixtures.json")
                                .toFile())
                .path(key)
                .asText();
    }

    private Connection connect(DatabaseType type) throws Exception {
        String prefix =
                type == DatabaseType.POSTGRESQL
                        ? "postgres"
                        : type.name().toLowerCase(java.util.Locale.ROOT);
        if (!secret(prefix + "Url").isBlank()) {
            return DriverManager.getConnection(
                    secret(prefix + "Url"), secret(prefix + "Username"), secret(prefix + "Owner"));
        }
        return switch (type) {
            case MYSQL ->
                    DriverManager.getConnection(
                            "jdbc:mysql://127.0.0.1:13362/idict_fixture?sslMode=DISABLED",
                            "root",
                            fixtureSecret("mysqlOwner"));
            case POSTGRESQL -> {
                String owner;
                try (var c =
                                DriverManager.getConnection(
                                        "jdbc:postgresql://127.0.0.1:15442/idict_fixture",
                                        "idict_reader",
                                        fixtureSecret("postgresReader"));
                        var s = c.createStatement();
                        var r =
                                s.executeQuery(
                                        "SELECT pg_catalog.pg_get_userbyid(datdba) FROM"
                                                + " pg_catalog.pg_database WHERE"
                                                + " datname='idict_fixture'")) {
                    r.next();
                    owner = r.getString(1);
                }
                yield DriverManager.getConnection(
                        "jdbc:postgresql://127.0.0.1:15442/idict_fixture",
                        owner,
                        fixtureSecret("postgresOwner"));
            }
            case ORACLE ->
                    DriverManager.getConnection(
                            secret("oracleUrl"), secret("oracleUsername"), secret("oracleOwner"));
            case SQLSERVER ->
                    DriverManager.getConnection(
                            secret("sqlserverUrl"),
                            secret("sqlserverUsername"),
                            secret("sqlserverOwner"));
        };
    }

    private String schema(DatabaseType t) throws Exception {
        String prefix =
                t == DatabaseType.POSTGRESQL
                        ? "postgres"
                        : t.name().toLowerCase(java.util.Locale.ROOT);
        String configured = secret(prefix + "Schema");
        if (!configured.isBlank()) return configured;
        return t == DatabaseType.ORACLE
                ? secret("oracleUsername")
                : t == DatabaseType.SQLSERVER ? "dbo" : "idict_fixture";
    }

    private String q(DatabaseType t, String s) {
        return com.ifielsc.idict.connector.IdentifierQuoter.quote(t, s);
    }

    private String full(DatabaseType t, String name) throws Exception {
        return q(t, schema(t)) + "." + q(t, name);
    }

    @TestFactory
    Stream<DynamicTest> allSixteenSourceTargetPairs() {
        return Stream.of(DatabaseType.values())
                .flatMap(
                        source ->
                                Stream.of(DatabaseType.values())
                                        .map(
                                                target ->
                                                        DynamicTest.dynamicTest(
                                                                source + " -> " + target,
                                                                () -> verify(source, target))));
    }

    private void verify(DatabaseType source, DatabaseType target) throws Exception {
        String name = "p5_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12),
                view = name + "_v";
        Path reports = Path.of(System.getProperty("idict.reportRoot")).resolve("ddl");
        Files.createDirectories(reports);
        try (var from = connect(source);
                var to = connect(target);
                var planner = new SqlReadPlanner()) {
            try {
                String integer = source == DatabaseType.ORACLE ? "NUMBER(19,0)" : "BIGINT";
                String string =
                        source == DatabaseType.ORACLE
                                ? "VARCHAR2(40 CHAR)"
                                : source == DatabaseType.SQLSERVER ? "NVARCHAR(40)" : "VARCHAR(40)";
                String decimal = source == DatabaseType.ORACLE ? "NUMBER(12,2)" : "DECIMAL(12,2)";
                try (var s = from.createStatement()) {
                    s.execute(
                            "CREATE TABLE "
                                    + full(source, name)
                                    + " ("
                                    + q(source, "id")
                                    + " "
                                    + integer
                                    + " NOT NULL PRIMARY KEY, "
                                    + q(source, "amount")
                                    + " "
                                    + decimal
                                    + " DEFAULT 0.50, "
                                    + q(source, "label")
                                    + " "
                                    + string
                                    + ")"
                                    + (source == DatabaseType.MYSQL
                                            ? " CHARACTER SET utf8mb4"
                                            : ""));
                    s.execute(
                            "CREATE VIEW "
                                    + full(source, view)
                                    + " AS SELECT b."
                                    + q(source, "id")
                                    + ", b."
                                    + q(source, "amount")
                                    + " + 1 AS "
                                    + q(source, "next_amount")
                                    + ", b."
                                    + q(source, "label")
                                    + " FROM "
                                    + full(source, name)
                                    + " b WHERE b."
                                    + q(source, "amount")
                                    + " >= 2");
                }
                insert(from, source, name);
                var expected = results(from, source, view);
                var columns = columns(from, source, name);
                var viewColumns = columns(from, source, view);
                assertThat(columns).hasSize(3);
                assertThat(viewColumns)
                        .extracting(MetadataSnapshot.Column::name)
                        .containsExactly("id", "next_amount", "label");
                String definition = definition(from, source, view);
                var table =
                        new MetadataSnapshot.DbObject(
                                new ObjectIdentity(
                                        source == DatabaseType.ORACLE ? null : from.getCatalog(),
                                        schema(source),
                                        "TABLE",
                                        name,
                                        null),
                                "fixture",
                                null,
                                "NOT_APPLICABLE",
                                Map.of(),
                                columns,
                                List.of(
                                        new MetadataSnapshot.Constraint(
                                                "pk_fixture",
                                                "PRIMARY_KEY",
                                                null,
                                                null,
                                                null,
                                                null,
                                                List.of(
                                                        new MetadataSnapshot.ConstraintColumn(
                                                                1, "id", null)))),
                                List.of(),
                                List.of(),
                                List.of());
                var v =
                        new MetadataSnapshot.DbObject(
                                new ObjectIdentity(
                                        table.identity().catalog(),
                                        schema(source),
                                        "VIEW",
                                        view,
                                        null),
                                null,
                                definition,
                                "AVAILABLE",
                                Map.of(),
                                viewColumns,
                                List.of(),
                                List.of(),
                                List.of(),
                                List.of());
                var output =
                        new StandardDdlExporter(planner)
                                .export(
                                        List.of(
                                                new DdlExporter.Input("table", source, table),
                                                new DdlExporter.Input("view", source, v)),
                                        target,
                                        schema(target),
                                        source == target);
                assertThat(output)
                        .allSatisfy(o -> assertThat(o.sql()).as(o.issues().toString()).isNotNull());
                if (source == target) drop(from, source, name, view);
                for (var o : output) new DdlExecutionTest().execute(to, target, o.sql());
                insert(to, target, name);
                assertThat(results(to, target, view)).isEqualTo(expected);
                try (var s = to.createStatement()) {
                    assertThatThrownBy(
                                    () ->
                                            s.execute(
                                                    "INSERT INTO "
                                                            + full(target, name)
                                                            + " ("
                                                            + q(target, "id")
                                                            + ") VALUES(1)"))
                            .isInstanceOf(java.sql.SQLException.class);
                    s.execute(
                            "INSERT INTO "
                                    + full(target, name)
                                    + " ("
                                    + q(target, "id")
                                    + ") VALUES(4)");
                    try (var r =
                            s.executeQuery(
                                    "SELECT "
                                            + q(target, "amount")
                                            + " FROM "
                                            + full(target, name)
                                            + " WHERE "
                                            + q(target, "id")
                                            + "=4")) {
                        assertThat(r.next()).isTrue();
                        assertThat(r.getBigDecimal(1)).isEqualByComparingTo("0.50");
                    }
                    try (var r =
                            s.executeQuery("SELECT * FROM " + full(target, name) + " WHERE 1=0")) {
                        assertThat(r.getMetaData().getPrecision(2)).isEqualTo(12);
                        assertThat(r.getMetaData().getScale(2)).isEqualTo(2);
                        // NVARCHAR counts UTF-16 units; reserve a surrogate pair per source
                        // character.
                        int expectedUnits =
                                target == DatabaseType.SQLSERVER && source != DatabaseType.SQLSERVER
                                        ? 80
                                        : 40;
                        assertThat(r.getMetaData().getPrecision(3)).isEqualTo(expectedUnits);
                    }
                }
                Files.writeString(
                        reports.resolve(source + "-" + target + ".sql"),
                        String.join("\n", output.stream().map(DdlExporter.Output::sql).toList()));
                Files.writeString(
                        reports.resolve(source + "-" + target + ".json"),
                        json.writeValueAsString(
                                Map.of(
                                        "source",
                                        source,
                                        "target",
                                        target,
                                        "sourceVersion",
                                        from.getMetaData().getDatabaseProductVersion(),
                                        "targetVersion",
                                        to.getMetaData().getDatabaseProductVersion(),
                                        "status",
                                        "PASS",
                                        "objects",
                                        2,
                                        "constraints",
                                        List.of("PRIMARY_KEY", "NOT_NULL", "DEFAULT"),
                                        "rows",
                                        expected.size(),
                                        "sourceEvidence",
                                        "Live JDBC column metadata and stored view definition;"
                                                + " dedicated synthetic fixtures",
                                        "oracleScope",
                                        "Oracle DDL subset only; this test does not establish"
                                                + " platform or product collection acceptance")));
            } finally {
                drop(to, target, name, view);
                if (source != target) drop(from, source, name, view);
            }
        }
    }

    private void insert(Connection c, DatabaseType type, String name) throws Exception {
        try (var s = c.prepareStatement("INSERT INTO " + full(type, name) + " VALUES(?,?,?)")) {
            for (int i = 1; i <= 3; i++) {
                s.setLong(1, i);
                if (i == 3) s.setNull(2, java.sql.Types.DECIMAL);
                else s.setBigDecimal(2, new java.math.BigDecimal(i == 1 ? "1.25" : "2.50"));
                s.setString(3, "中文 " + i);
                s.executeUpdate();
            }
        }
    }

    private List<String> results(Connection c, DatabaseType type, String view) throws Exception {
        var values = new ArrayList<String>();
        try (var s = c.createStatement();
                var r =
                        s.executeQuery(
                                "SELECT * FROM "
                                        + full(type, view)
                                        + " ORDER BY "
                                        + q(type, "id"))) {
            while (r.next())
                values.add(
                        r.getLong(1)
                                + "|"
                                + r.getBigDecimal(2).stripTrailingZeros().toPlainString()
                                + "|"
                                + r.getString(3));
        }
        return values;
    }

    private String definition(Connection c, DatabaseType type, String view) throws Exception {
        String sql =
                switch (type) {
                    case MYSQL ->
                            "SELECT view_definition FROM information_schema.views WHERE"
                                    + " table_name=? AND table_schema=?";
                    case POSTGRESQL ->
                            "SELECT definition FROM pg_catalog.pg_views WHERE"
                                    + " viewname=? AND schemaname=?";
                    case ORACLE -> "SELECT text FROM user_views WHERE view_name=?";
                    case SQLSERVER ->
                            "SELECT m.definition FROM sys.sql_modules m JOIN sys.objects o ON"
                                    + " m.object_id=o.object_id WHERE o.name=?";
                };
        try (var s = c.prepareStatement(sql)) {
            s.setString(1, view);
            if (type == DatabaseType.MYSQL || type == DatabaseType.POSTGRESQL)
                s.setString(2, schema(type));
            try (var r = s.executeQuery()) {
                assertThat(r.next()).isTrue();
                return r.getString(1);
            }
        }
    }

    private List<MetadataSnapshot.Column> columns(
            Connection connection, DatabaseType source, String name) throws Exception {
        var columns = new ArrayList<MetadataSnapshot.Column>();
        try (var r =
                connection
                        .getMetaData()
                        .getColumns(
                                source == DatabaseType.MYSQL ? schema(source) : null,
                                schema(source),
                                name,
                                null)) {
            while (r.next()) {
                String raw = r.getString("TYPE_NAME");
                String normalized = CatalogModels.normalized(raw);
                columns.add(
                        new MetadataSnapshot.Column(
                                r.getString("COLUMN_NAME"),
                                r.getInt("ORDINAL_POSITION"),
                                raw,
                                normalized,
                                normalized.equals("STRING") ? (long) r.getInt("COLUMN_SIZE") : null,
                                r.getInt("COLUMN_SIZE"),
                                r.getInt("DECIMAL_DIGITS"),
                                r.getInt("NULLABLE") != 0,
                                r.getString("COLUMN_NAME").equals("amount") ? "0.50" : null,
                                null,
                                null,
                                Map.of()));
            }
        }
        return columns;
    }

    private void drop(Connection c, DatabaseType type, String table, String view) throws Exception {
        for (String sql :
                List.of("DROP VIEW " + full(type, view), "DROP TABLE " + full(type, table)))
            try (var s = c.createStatement()) {
                s.execute(sql);
            } catch (Exception ignored) {
            }
    }
}
