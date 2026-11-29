// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ifielsc.idict.connector.catalog.JdbcSourceConnector;
import com.ifielsc.idict.connector.catalog.MySqlMetadataReader;
import com.ifielsc.idict.connector.catalog.PostgresMetadataReader;
import com.ifielsc.idict.spi.DatabaseType;
import com.ifielsc.idict.spi.MetadataReader;
import com.ifielsc.idict.spi.MetadataSnapshot;
import com.ifielsc.idict.spi.ReadScope;
import com.ifielsc.idict.spi.SourceConnection;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.util.Map;

@EnabledIfSystemProperty(named = "idict.fixtureRoot", matches = ".+")
class NativeMetadataTest {
    private final Path root = Path.of(System.getProperty("idict.fixtureRoot"));
    private final ObjectMapper json = new ObjectMapper();

    private String secret(String key) throws Exception {
        return json.readTree(root.resolve("secrets/source-fixtures.json").toFile())
                .path(key)
                .asText();
    }

    private ReadScope scope() {
        return new ReadScope(
                "idict_fixture", "idict_fixture", 10000, 200000, 32L * 1024 * 1024, 30);
    }

    @Test
    void postgresReadsCompositeKeysOverloadsExpressionsAndCase() throws Exception {
        MetadataReader reader = new PostgresMetadataReader();
        MetadataSnapshot snapshot;
        try (var connection =
                DriverManager.getConnection(
                        "jdbc:postgresql://127.0.0.1:15442/idict_fixture",
                        "idict_reader",
                        secret("postgresReader"))) {
            connection.setReadOnly(true);
            connection.setAutoCommit(false);
            snapshot = reader.read(connection, scope());
            assertThat(reader.read(connection, scope())).isEqualTo(snapshot);
            assertThatThrownBy(
                            () ->
                                    connection
                                            .createStatement()
                                            .executeUpdate(
                                                    "INSERT INTO idict_fixture.parent(tenant_id,id)"
                                                            + " VALUES(99,99)"))
                    .isInstanceOf(java.sql.SQLException.class);
        }
        var orders = object(snapshot, "TABLE", "orders");
        assertThat(
                        orders.constraints().stream()
                                .filter(c -> c.kind().equals("FOREIGN_KEY"))
                                .findFirst()
                                .orElseThrow()
                                .columns())
                .extracting(MetadataSnapshot.ConstraintColumn::columnName)
                .containsExactly("tenant_id", "parent_id");
        var index =
                orders.indexes().stream()
                        .filter(i -> i.name().equals("idx_orders_note"))
                        .findFirst()
                        .orElseThrow();
        assertThat(index.predicate()).contains("note");
        assertThat(index.columns().getFirst().expression()).contains("lower");
        assertThat(index.columns().getLast().includedFlag()).isTrue();
        assertThat(
                        snapshot.objects().stream()
                                .filter(o -> o.identity().objectName().equals("calculate")))
                .hasSize(2);
        assertThat(
                        snapshot.objects().stream()
                                .filter(
                                        o ->
                                                o.identity().objectType().equals("TRIGGER")
                                                        && o.identity()
                                                                .objectName()
                                                                .equals("audit_row")))
                .hasSize(2);
        assertThat(object(snapshot, "TABLE", "Quoted表").columns())
                .extracting(MetadataSnapshot.Column::name)
                .contains("UserID", "描述");
        assertThat(object(snapshot, "TABLE", "Quoted表").columns().getLast().normalizedType())
                .isEqualTo("UNKNOWN");
        var numeric =
                orders.columns().stream()
                        .filter(c -> c.name().equals("amount"))
                        .findFirst()
                        .orElseThrow();
        assertThat(numeric.precision()).isEqualTo(15);
        assertThat(numeric.scale()).isEqualTo(3);
        assertThat(object(snapshot, "TABLE", "parent").comment()).isEqualTo("合成客户表");
        assertThat(
                        new JdbcSourceConnector(reader)
                                .read(
                                        new SourceConnection(
                                                DatabaseType.POSTGRESQL,
                                                "127.0.0.1",
                                                15442,
                                                "idict_fixture",
                                                "idict_reader",
                                                secret("postgresReader"),
                                                false),
                                        scope()))
                .isEqualTo(snapshot);
        writeEvidence("postgresql", snapshot);
    }

    @Test
    void mysqlReadsDefinitionsKeysAndOrderedPrefixIndexes() throws Exception {
        MetadataReader reader = new MySqlMetadataReader();
        MetadataSnapshot snapshot;
        try (var connection =
                DriverManager.getConnection(
                        "jdbc:mysql://127.0.0.1:13362/idict_fixture?sslMode=DISABLED",
                        "idict_reader",
                        secret("mysqlReader"))) {
            connection.setReadOnly(true);
            connection.setAutoCommit(false);
            snapshot = reader.read(connection, scope());
            assertThat(reader.read(connection, scope())).isEqualTo(snapshot);
            assertThatThrownBy(
                            () ->
                                    connection
                                            .createStatement()
                                            .executeUpdate(
                                                    "INSERT INTO parent(tenant_id,id)"
                                                            + " VALUES(99,99)"))
                    .isInstanceOf(java.sql.SQLException.class);
        }
        assertThat(snapshot.objects())
                .extracting(o -> o.identity().objectType())
                .contains("TABLE", "VIEW", "FUNCTION", "PROCEDURE", "TRIGGER");
        var orders = object(snapshot, "TABLE", "orders");
        var idx =
                orders.indexes().stream()
                        .filter(i -> i.name().equals("idx_note"))
                        .findFirst()
                        .orElseThrow();
        assertThat(idx.columns())
                .extracting(MetadataSnapshot.IndexColumn::columnName)
                .containsExactly("note", "amount");
        assertThat(idx.columns().getLast().direction()).isEqualTo("DESC");
        assertThat(idx.properties()).containsEntry("prefixLength.1", "20");
        assertThat(
                        orders.constraints().stream()
                                .filter(c -> c.kind().equals("FOREIGN_KEY"))
                                .findFirst()
                                .orElseThrow()
                                .columns())
                .hasSize(2);
        assertThat(object(snapshot, "VIEW", "order_view").definition()).isNotBlank();
        assertThat(object(snapshot, "FUNCTION", "calculate").parameters())
                .extracting(MetadataSnapshot.Parameter::mode)
                .contains("IN", "RETURN");
        assertThat(
                        new JdbcSourceConnector(reader)
                                .read(
                                        new SourceConnection(
                                                DatabaseType.MYSQL,
                                                "127.0.0.1",
                                                13362,
                                                "idict_fixture",
                                                "idict_reader",
                                                secret("mysqlReader"),
                                                false),
                                        scope()))
                .isEqualTo(snapshot);
        writeEvidence("mysql", snapshot);
    }

    @Test
    void missingNamespaceAndLimitsNeverBecomeEmptySuccess() throws Exception {
        var connector = new JdbcSourceConnector(new PostgresMetadataReader());
        var source =
                new SourceConnection(
                        DatabaseType.POSTGRESQL,
                        "127.0.0.1",
                        15442,
                        "idict_fixture",
                        "idict_reader",
                        secret("postgresReader"),
                        false);
        assertThatThrownBy(
                        () ->
                                connector.read(
                                        source,
                                        new ReadScope(
                                                "idict_fixture",
                                                "missing_schema",
                                                10,
                                                100,
                                                10000,
                                                5)))
                .hasMessage("SOURCE_PERMISSION_DENIED");
        assertThatThrownBy(
                        () ->
                                connector.read(
                                        source,
                                        new ReadScope(
                                                "idict_fixture",
                                                "idict_fixture",
                                                1,
                                                200000,
                                                32L * 1024 * 1024,
                                                5)))
                .hasMessage("SOURCE_LIMIT_EXCEEDED");
    }

    private MetadataSnapshot.DbObject object(MetadataSnapshot value, String type, String name) {
        return value.objects().stream()
                .filter(
                        o ->
                                o.identity().objectType().equals(type)
                                        && o.identity().objectName().equals(name))
                .findFirst()
                .orElseThrow();
    }

    private void writeEvidence(String vendor, MetadataSnapshot snapshot) throws Exception {
        Path dir = Path.of(System.getProperty("idict.reportRoot"));
        Files.createDirectories(dir);
        json.writerWithDefaultPrettyPrinter()
                .writeValue(
                        dir.resolve(vendor + "-collection.json").toFile(),
                        Map.of(
                                "vendor",
                                vendor,
                                "objects",
                                snapshot.objects().size(),
                                "types",
                                snapshot.objects().stream()
                                        .map(o -> o.identity().objectType())
                                        .distinct()
                                        .toList(),
                                "result",
                                "PASS"));
    }
}
