// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ifielsc.idict.framework.ReleaseMigrations;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

import java.sql.DriverManager;
import java.util.ArrayList;

class PlatformBaselineTest {
    private Flyway fresh(String name) {
        return Flyway.configure()
                .dataSource(
                        "jdbc:sqlite:" + FoundationIntegrationTest.createRuntime().resolve(name),
                        "",
                        "")
                .locations("classpath:db/release/sqlite")
                .table("ifd_schema_history")
                .load();
    }

    @Test
    void installsOnlyCurrentSchemaAndSafeSeeds() throws Exception {
        var flyway = fresh("baseline.db");
        assertThat(flyway.migrate().migrationsExecuted).isEqualTo(2);
        assertThat(flyway.info().current().getVersion().getVersion()).isEqualTo("2");
        try (var c = flyway.getConfiguration().getDataSource().getConnection();
                var s = c.createStatement()) {
            try (var rows =
                    s.executeQuery(
                            "SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name LIKE"
                                    + " 'ifd_%'")) {
                rows.next();
                assertThat(rows.getInt(1)).isEqualTo(32);
            }
            try (var rows = s.executeQuery("SELECT COUNT(*) FROM ifd_user")) {
                rows.next();
                assertThat(rows.getInt(1)).isZero();
            }
            try (var rows = s.executeQuery("SELECT MIN(next_value) FROM ifd_id_alloc")) {
                rows.next();
                assertThat(rows.getLong(1)).isGreaterThanOrEqualTo(1);
            }
            for (String table :
                    new String[] {
                        "ifd_object_note", "ifd_column_note", "ifd_sample", "ifd_sample_config"
                    }) {
                try (var rows = s.executeQuery("PRAGMA table_info(" + table + ")")) {
                    while (rows.next())
                        assertThat(rows.getString("name"))
                                .isNotIn(
                                        "extensions",
                                        "expires_at",
                                        "default_target_schema",
                                        "connection_mode");
                }
            }
            assertThatThrownBy(() -> s.executeUpdate("INSERT INTO ifd_instance_guard VALUES(2)"))
                    .isInstanceOf(java.sql.SQLException.class);
        }
        assertThat(flyway.migrate().migrationsExecuted).isZero();
    }

    @Test
    void repeatedStartupPreservesIdentityNotesReadingAccountsSamplesAndNullableAudit()
            throws Exception {
        var flyway = fresh("retained.db");
        ReleaseMigrations.migrate(flyway);
        try (var c = flyway.getConfiguration().getDataSource().getConnection();
                var s = c.createStatement()) {
            s.execute("PRAGMA foreign_keys=ON");
            s.execute(
                    "INSERT INTO"
                        + " ifd_user(id,login_name,password_hash,enabled,locale,auth_version,row_revision,created_at,updated_at,display_name)"
                        + " VALUES(1,'existing','synthetic-hash',1,'en',7,9,'2026-11-29"
                        + " 10:00:00','2026-11-29 11:00:00','校园管理员')");
            s.execute("INSERT INTO ifd_user_role VALUES(1,1)");
            s.execute(
                    "INSERT INTO"
                        + " ifd_datasource(id,name,enabled,schema_name,row_revision,content_revision,created_at,updated_at)"
                        + " VALUES(1,'campus',1,'campus',5,7,'2026-11-29 10:00:00','2026-11-29"
                        + " 11:00:00')");
            s.execute("INSERT INTO ifd_read_account VALUES(1,'reader','synthetic-cipher')");
            s.execute(
                    "INSERT INTO"
                        + " ifd_sample_config(source_id,account_mode,store_type,row_revision,updated_at)"
                        + " VALUES(1,'SEPARATE','PLATFORM',4,'2026-11-29 11:00:00')");
            s.execute(
                    "INSERT INTO"
                        + " ifd_column_note(id,source_id,resource_key,column_key,comment_mode,comment_override,description,row_revision,created_at,updated_at,field_label_override,field_remark_override,field_pair_set)"
                        + " VALUES(1,1,'room','capacity','OVERRIDE','','人工资料',8,'2026-11-29"
                        + " 10:00:00','2026-11-29 11:00:00','容量','',1)");
            s.execute(
                    "INSERT INTO"
                        + " ifd_sample(id,source_id,resource_key,store_type,schema_hash,rule_hash,sampled_at,row_count,status,payload)"
                        + " VALUES(1,1,'room','PLATFORM','schema','rule','2026-11-29"
                        + " 11:00:00',1,'VALID','synthetic payload')");
            s.execute(
                    "INSERT INTO"
                            + " ifd_audit_log(id,actor_id,action,target_id,occurred_at,result_code)"
                            + " VALUES(1,NULL,'LOGIN_FAILURE',NULL,'2026-11-29"
                            + " 11:00:00','INVALID_CREDENTIALS')");
        }
        var before = snapshot(flyway);
        ReleaseMigrations.migrate(flyway);
        assertThat(snapshot(flyway)).isEqualTo(before);
    }

    @Test
    void upgradesV1BusinessTimeWithoutChangingNotesAndAcceptsFreeText() throws Exception {
        var flyway = fresh("business-time-v1.db");
        Flyway.configure().configuration(flyway.getConfiguration()).target("1").load().migrate();
        try (var c = flyway.getConfiguration().getDataSource().getConnection();
                var s = c.createStatement()) {
            s.execute(
                    "INSERT INTO"
                        + " ifd_datasource(id,name,enabled,schema_name,row_revision,content_revision,created_at,updated_at)"
                        + " VALUES(1,'campus',1,'campus',1,1,'2026-12-07 10:00:00','2026-12-07"
                        + " 10:00:00')");
            s.execute(
                    "INSERT INTO"
                        + " ifd_object_note(id,source_id,resource_key,comment_mode,description,business_updated_at,row_revision,created_at,updated_at)"
                        + " VALUES(1,1,'room','INHERIT','校园资料','2026-11-06 10:20:30',7,'2026-12-07"
                        + " 10:00:00','2026-12-07 10:00:00')");
            s.execute(
                    "INSERT INTO"
                        + " ifd_object_note(id,source_id,resource_key,comment_mode,row_revision,created_at,updated_at)"
                        + " VALUES(2,1,'building','INHERIT',3,'2026-12-07 10:00:00','2026-12-07"
                        + " 10:00:00')");
        }
        ReleaseMigrations.migrate(flyway);
        try (var c = flyway.getConfiguration().getDataSource().getConnection();
                var s = c.createStatement()) {
            try (var rows =
                    s.executeQuery(
                            "SELECT business_updated_at,description,row_revision FROM"
                                    + " ifd_object_note WHERE id=1")) {
                assertThat(rows.next()).isTrue();
                assertThat(rows.getString(1)).isEqualTo("2026-11-06 10:20:30");
                assertThat(rows.getString(2)).isEqualTo("校园资料");
                assertThat(rows.getInt(3)).isEqualTo(7);
            }
            try (var rows =
                    s.executeQuery("SELECT business_updated_at FROM ifd_object_note WHERE id=2")) {
                assertThat(rows.next()).isTrue();
                assertThat(rows.getString(1)).isNull();
            }
            s.executeUpdate(
                    "UPDATE ifd_object_note SET business_updated_at='截至昨日 / through yesterday'"
                            + " WHERE id=1");
        }
        assertThat(flyway.migrate().migrationsExecuted).isZero();
    }

    @Test
    void developmentHistoryIsRejectedBeforeAnyMigration() throws Exception {
        var flyway = fresh("development-history.db");
        flyway.migrate();
        try (var c = flyway.getConfiguration().getDataSource().getConnection();
                var s = c.createStatement()) {
            s.executeUpdate(
                    "UPDATE ifd_schema_history SET script='V1__foundation.sql' WHERE version='1'");
        }
        assertThatThrownBy(() -> ReleaseMigrations.migrate(flyway))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("offline V1 conversion");
        try (var c = DriverManager.getConnection(flyway.getConfiguration().getUrl());
                var s = c.createStatement();
                var rows =
                        s.executeQuery("SELECT script FROM ifd_schema_history WHERE version='1'")) {
            rows.next();
            assertThat(rows.getString(1)).isEqualTo("V1__foundation.sql");
        }
    }

    private ArrayList<String> snapshot(Flyway flyway) throws Exception {
        var result = new ArrayList<String>();
        try (var c = flyway.getConfiguration().getDataSource().getConnection();
                var s = c.createStatement()) {
            for (String table :
                    new String[] {
                        "ifd_user",
                        "ifd_user_role",
                        "ifd_datasource",
                        "ifd_read_account",
                        "ifd_sample_config",
                        "ifd_column_note",
                        "ifd_sample",
                        "ifd_audit_log",
                        "ifd_id_alloc"
                    }) {
                try (var rows = s.executeQuery("SELECT * FROM " + table + " ORDER BY 1")) {
                    while (rows.next())
                        for (int i = 1; i <= rows.getMetaData().getColumnCount(); i++)
                            result.add(table + ":" + i + ":" + rows.getString(i));
                }
            }
        }
        return result;
    }
}
