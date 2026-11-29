// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ifielsc.idict.connector.query.JdbcReadQueryExecutor;
import com.ifielsc.idict.connector.query.SqlReadPlanner;
import com.ifielsc.idict.spi.DatabaseType;
import com.ifielsc.idict.spi.SourceConnection;
import com.ifielsc.idict.spi.query.QueryControl;
import com.ifielsc.idict.spi.query.QueryPlan;
import com.ifielsc.idict.spi.query.QueryTable;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** Runs only against explicitly registered synthetic fixtures; owner access is test setup only. */
@EnabledIfSystemProperty(named = "idict.fixtureRoot", matches = ".+")
class NativeQueryTest {
    private final Path root = Path.of(System.getProperty("idict.fixtureRoot"));

    private String secret(String key) throws Exception {
        return new ObjectMapper()
                .readTree(root.resolve("secrets/source-fixtures.json").toFile())
                .path(key)
                .asText();
    }

    private Connection owner(boolean pg) throws Exception {
        String ownerName = "root";
        if (pg) {
            try (var c =
                            DriverManager.getConnection(
                                    "jdbc:postgresql://127.0.0.1:15442/idict_fixture",
                                    "idict_reader",
                                    secret("postgresReader"));
                    var s = c.createStatement();
                    var r =
                            s.executeQuery(
                                    "SELECT pg_catalog.pg_get_userbyid(datdba) FROM"
                                            + " pg_catalog.pg_database WHERE"
                                            + " datname='idict_fixture'")) {
                if (!r.next()) throw new IllegalStateException("Missing registered fixture");
                ownerName = r.getString(1);
            }
        }
        return DriverManager.getConnection(
                pg
                        ? "jdbc:postgresql://127.0.0.1:15442/idict_fixture"
                        : "jdbc:mysql://127.0.0.1:13362/idict_fixture?sslMode=DISABLED",
                ownerName,
                secret(pg ? "postgresOwner" : "mysqlOwner"));
    }

    private SourceConnection source(boolean pg) throws Exception {
        return new SourceConnection(
                pg ? DatabaseType.POSTGRESQL : DatabaseType.MYSQL,
                "127.0.0.1",
                pg ? 15442 : 13362,
                "idict_fixture",
                "idict_reader",
                secret(pg ? "postgresReader" : "mysqlReader"),
                false);
    }

    private QueryTable table(String name) {
        return new QueryTable(
                "a".repeat(64),
                "logical",
                "public",
                "typed",
                null,
                "idict_fixture",
                name,
                List.of(
                        new QueryTable.Column("id", "INTEGER", "NONE"),
                        new QueryTable.Column("amount", "DECIMAL", "NONE"),
                        new QueryTable.Column("stamp", "DATETIME", "NONE"),
                        new QueryTable.Column("body", "STRING", "NONE"),
                        new QueryTable.Column("payload", "BINARY", "NONE"),
                        new QueryTable.Column("optional", "STRING", "NONE"),
                        new QueryTable.Column("private_value", "STRING", "REDACT")));
    }

    private String create(Connection owner, boolean pg) throws Exception {
        String name = "p4_" + UUID.randomUUID().toString().replace("-", "");
        try (var s = owner.createStatement()) {
            s.execute(
                    "CREATE TABLE idict_fixture."
                            + name
                            + " (id bigint, amount decimal(38,9), stamp "
                            + (pg ? "timestamp with time zone" : "datetime(6)")
                            + ", body text, payload "
                            + (pg ? "bytea" : "blob")
                            + ", optional varchar(20), private_value varchar(20))");
            if (pg) s.execute("GRANT SELECT ON idict_fixture." + name + " TO idict_reader");
        }
        try (var s =
                owner.prepareStatement(
                        "INSERT INTO idict_fixture." + name + " VALUES(?,?,?,?,?,NULL,?)")) {
            for (int i = 0; i < 3; i++) {
                s.setLong(1, 9007199254740993L + i);
                s.setBigDecimal(2, new java.math.BigDecimal("12345678901234567890.123456789"));
                s.setObject(
                        3,
                        pg
                                ? java.time.OffsetDateTime.parse("2026-11-06T15:04:03.123456+08:00")
                                : java.time.LocalDateTime.parse("2026-11-06T15:04:03.123456"));
                s.setString(4, "中文" + "x".repeat(5000));
                s.setBytes(5, new byte[] {0, 1, (byte) 255});
                s.setString(6, "never-visible");
                s.executeUpdate();
            }
        }
        return name;
    }

    @Test
    void postgresTypedRowsAndCrossDialectMapping() throws Exception {
        typed(true);
    }

    @Test
    void mysqlTypedRowsAndCrossDialectMapping() throws Exception {
        typed(false);
    }

    private void typed(boolean pg) throws Exception {
        try (var owner = owner(pg);
                var planner = new SqlReadPlanner();
                var reader = new JdbcReadQueryExecutor()) {
            String name = create(owner, pg);
            try {
                var src = source(pg);
                // Logical PostgreSQL identifiers deliberately map to either native engine.
                var plan =
                        planner.plan(
                                "select *, coalesce(optional, ?) as fallback from typed where id >="
                                        + " ? order by id",
                                List.of(
                                        new QueryPlan.Parameter("STRING", "empty"),
                                        new QueryPlan.Parameter("INTEGER", "9007199254740993")),
                                DatabaseType.POSTGRESQL,
                                src.type(),
                                List.of(table(name)));
                var data = reader.execute(src, plan, 2, 1048576, 10, new QueryControl());
                assertThat(data.rows()).hasSize(2);
                assertThat(data.reason()).isEqualTo("ROWS");
                var row = data.rows().getFirst();
                assertThat(row.get(0).value()).isEqualTo("9007199254740993");
                assertThat(row.get(1).value()).isEqualTo("12345678901234567890.123456789");
                assertThat(row.get(2).type()).isEqualTo(pg ? "TIMESTAMP_TZ" : "TIMESTAMP");
                assertThat(row.get(3).truncated()).isTrue();
                assertThat(row.get(3).value()).hasSize(4096);
                assertThat(row.get(4).value()).isEqualTo("AAH/");
                assertThat(row.get(5).type()).isEqualTo("NULL");
                assertThat(row.get(6).value()).isEqualTo("***");
                assertThat(row.get(7).value()).isEqualTo("empty");
                var bounded = reader.execute(src, plan, 10, 2048, 10, new QueryControl());
                assertThat(bounded.reason()).isEqualTo("BYTES");
                assertThat(bounded.rows()).isEmpty();
                var zero =
                        planner.plan(
                                "select id from typed where id < 0",
                                List.of(),
                                DatabaseType.POSTGRESQL,
                                src.type(),
                                List.of(table(name)));
                assertThat(reader.execute(src, zero, 10, 1048576, 10, new QueryControl()).rows())
                        .isEmpty();
                var bad =
                        new QueryTable(
                                "b".repeat(64),
                                null,
                                "public",
                                "typed",
                                null,
                                "idict_fixture",
                                name,
                                List.of(new QueryTable.Column("missing", "INTEGER", "NONE")));
                var badPlan =
                        planner.plan(
                                "select missing from typed",
                                List.of(),
                                DatabaseType.POSTGRESQL,
                                src.type(),
                                List.of(bad));
                assertThatThrownBy(
                                () ->
                                        reader.execute(
                                                src, badPlan, 10, 1048576, 10, new QueryControl()))
                        .hasMessage("QUERY_FAILED");
            } finally {
                owner.createStatement().execute("DROP TABLE idict_fixture." + name);
            }
        }
    }

    @Test
    void blockedDatabaseQueryTimesOutAndCanBeCancelled() throws Exception {
        try (var owner = owner(true);
                var planner = new SqlReadPlanner();
                var reader = new JdbcReadQueryExecutor();
                var pool = Executors.newSingleThreadExecutor()) {
            String name = create(owner, true);
            try {
                owner.setAutoCommit(false);
                owner.createStatement()
                        .execute("LOCK TABLE idict_fixture." + name + " IN ACCESS EXCLUSIVE MODE");
                var src = source(true);
                var plan =
                        planner.plan(
                                "select id from typed",
                                List.of(),
                                DatabaseType.POSTGRESQL,
                                src.type(),
                                List.of(table(name)));
                assertThatThrownBy(
                                () -> reader.execute(src, plan, 10, 1048576, 1, new QueryControl()))
                        .hasMessage("QUERY_TIMEOUT");
                var control = new QueryControl();
                var pending =
                        pool.submit(() -> reader.execute(src, plan, 10, 1048576, 10, control));
                Thread.sleep(200);
                control.cancel("QUERY_CANCELLED");
                assertThatThrownBy(() -> pending.get(5, TimeUnit.SECONDS))
                        .hasRootCauseMessage("QUERY_CANCELLED");
                owner.rollback();
                owner.setAutoCommit(true);
                assertThat(reader.execute(src, plan, 10, 1048576, 5, new QueryControl()).rows())
                        .hasSize(3);
            } finally {
                if (!owner.getAutoCommit()) owner.rollback();
                owner.setAutoCommit(true);
                owner.createStatement().execute("DROP TABLE idict_fixture." + name);
            }
        }
    }
}
