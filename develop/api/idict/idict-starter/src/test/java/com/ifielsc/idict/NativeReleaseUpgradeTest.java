// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ifielsc.idict.framework.ReleaseMigrations;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.sql.Types;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Opt-in, empty registered destinations only; never migrate a source or an existing installation.
 */
@EnabledIfSystemProperty(named = "idict.upgradeRoot", matches = ".+")
class NativeReleaseUpgradeTest {
    private final ObjectMapper json = new ObjectMapper();
    private final Path reports = Path.of(System.getProperty("idict.reportRoot")).resolve("upgrade");
    private static final String STAMP = "2026-11-06 10:20:30";

    @TestFactory
    Stream<DynamicTest> freshInstallationAndDataPreservingUpgrade() {
        return Arrays.stream(
                        System.getProperty(
                                        "idict.upgradePlatforms",
                                        "sqlite,mysql,postgresql,oracle,sqlserver")
                                .split(","))
                .flatMap(
                        vendor ->
                                Stream.of("fresh", "upgrade")
                                        .map(
                                                kind ->
                                                        DynamicTest.dynamicTest(
                                                                vendor + " " + kind,
                                                                () -> verify(vendor, kind))));
    }

    private void verify(String vendor, String kind) throws Exception {
        Files.createDirectories(reports);
        var config =
                json.readTree(
                                Path.of(
                                                System.getProperty("idict.upgradeRoot"),
                                                "secrets/platform-upgrade.json")
                                        .toFile())
                        .path(vendor)
                        .path(kind);
        var flyway =
                Flyway.configure()
                        .dataSource(
                                vendor.equals("sqlite")
                                        ? "jdbc:sqlite:" + reports.resolve(kind + ".db")
                                        : config.path("url").asText(),
                                config.path("username").asText(),
                                config.path("password").asText())
                        .locations("classpath:db/release/" + vendor)
                        .table("ifd_schema_history")
                        .load();
        assertThat(flyway.info().current()).as("Use a newly registered empty destination").isNull();
        boolean upgrade = kind.equals("upgrade");
        if (upgrade) {
            var baseline =
                    Flyway.configure().configuration(flyway.getConfiguration()).target("1").load();
            assertThat(baseline.migrate().migrationsExecuted).isEqualTo(1);
        } else {
            assertThat(flyway.migrate().migrationsExecuted).isEqualTo(2);
        }
        try (var c = flyway.getConfiguration().getDataSource().getConnection()) {
            seed(c, vendor, upgrade);
        }
        List<String> retained = snapshot(flyway);
        ReleaseMigrations.migrate(flyway);
        assertThat(flyway.info().current().getVersion().getVersion()).isEqualTo("2");
        assertThat(snapshot(flyway)).isEqualTo(retained);
        String text = "校".repeat(64) + "🌿".repeat(32);
        assertThat(text.length()).isEqualTo(128);
        try (var c = flyway.getConfiguration().getDataSource().getConnection();
                var s = c.createStatement()) {
            try (var rows =
                    s.executeQuery(
                            "SELECT id,business_updated_at FROM ifd_object_note ORDER BY id")) {
                assertThat(rows.next()).isTrue();
                assertThat(rows.getString(2)).isEqualTo(STAMP);
                assertThat(rows.next()).isTrue();
                assertThat(rows.getString(2)).isNull();
            }
            try (var p =
                    c.prepareStatement(
                            "UPDATE ifd_object_note SET business_updated_at=? WHERE id=1")) {
                if (vendor.equals("oracle") || vendor.equals("sqlserver")) p.setNString(1, text);
                else p.setString(1, text);
                assertThat(p.executeUpdate()).isEqualTo(1);
            }
        }
        assertThat(flyway.migrate().migrationsExecuted).isZero();
        assertThat(snapshot(flyway)).isEqualTo(retained);
        String version;
        try (var c = flyway.getConfiguration().getDataSource().getConnection();
                var s = c.createStatement();
                var rows =
                        s.executeQuery(
                                "SELECT business_updated_at FROM ifd_object_note WHERE id=1")) {
            assertThat(rows.next()).isTrue();
            assertThat(rows.getString(1)).isEqualTo(text);
            version = c.getMetaData().getDatabaseProductVersion();
        }
        json.writerWithDefaultPrettyPrinter()
                .writeValue(
                        reports.resolve(vendor + "-" + kind + ".json").toFile(),
                        Map.of(
                                "status",
                                "PASS",
                                "vendor",
                                vendor,
                                "version",
                                version,
                                "scenario",
                                kind,
                                "currentMigration",
                                "2",
                                "timestampAndNullPreserved",
                                true,
                                "unrelatedValuesPreserved",
                                true,
                                "unicode128Utf16UnitsRoundTrip",
                                true,
                                "repeatMigrationCount",
                                0));
    }

    private void seed(Connection c, String vendor, boolean legacy) throws Exception {
        try (var p =
                c.prepareStatement(
                        "INSERT INTO"
                            + " ifd_datasource(id,name,enabled,schema_name,row_revision,content_revision,created_at,updated_at)"
                            + " VALUES(1,'campus',?,'campus',5,7,?,?)")) {
            p.setBoolean(1, true);
            time(p, 2, vendor);
            time(p, 3, vendor);
            p.executeUpdate();
        }
        for (int id = 1; id <= 2; id++) {
            try (var p =
                    c.prepareStatement(
                            "INSERT INTO"
                                + " ifd_object_note(id,source_id,resource_key,comment_mode,description,update_frequency,business_updated_at,row_revision,created_at,updated_at,visible_to_users)"
                                + " VALUES(?,1,?,'INHERIT','retained description','each"
                                + " week',?,7,?,?,?)")) {
                p.setInt(1, id);
                p.setString(2, "campus_room_" + id);
                if (id == 2)
                    p.setNull(
                            3,
                            legacy && !vendor.equals("sqlite") ? Types.TIMESTAMP : Types.VARCHAR);
                else if (legacy) time(p, 3, vendor);
                else p.setString(3, STAMP);
                time(p, 4, vendor);
                time(p, 5, vendor);
                p.setBoolean(6, true);
                p.executeUpdate();
            }
        }
    }

    private void time(PreparedStatement p, int index, String vendor) throws Exception {
        if (vendor.equals("sqlite")) p.setString(index, STAMP);
        else p.setTimestamp(index, Timestamp.valueOf(STAMP));
    }

    private List<String> snapshot(Flyway flyway) throws Exception {
        var result = new ArrayList<String>();
        try (var c = flyway.getConfiguration().getDataSource().getConnection();
                var s = c.createStatement()) {
            for (String query :
                    List.of(
                            "SELECT * FROM ifd_datasource ORDER BY id",
                            "SELECT"
                                + " id,source_id,resource_key,comment_mode,description,update_frequency,row_revision,created_at,updated_at,visible_to_users"
                                + " FROM ifd_object_note ORDER BY id",
                            "SELECT * FROM ifd_id_alloc ORDER BY 1")) {
                try (var rows = s.executeQuery(query)) {
                    while (rows.next()) {
                        var row = new LinkedHashMap<String, String>();
                        for (int i = 1; i <= rows.getMetaData().getColumnCount(); i++)
                            row.put(rows.getMetaData().getColumnName(i), rows.getString(i));
                        result.add(row.toString());
                    }
                }
            }
        }
        return result;
    }
}
