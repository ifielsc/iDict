// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict;

import static org.assertj.core.api.Assertions.assertThat;

import com.ifielsc.idict.framework.ReleaseMigrations;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.io.StringReader;

@EnabledIfSystemProperty(named = "idict.oracleRoot", matches = ".+")
class NativeOracleBaselineTest {
    @Test
    void installsV1AndPreservesUnicodeClobsOnOracle11g() throws Exception {
        var account = OracleFixture.account("baseline");
        var flyway =
                Flyway.configure()
                        .dataSource(
                                OracleFixture.configuration().path("url").asText(),
                                account.path("username").asText(),
                                account.path("password").asText())
                        .locations("classpath:db/release/oracle")
                        .table("ifd_schema_history")
                        .load();
        ReleaseMigrations.migrate(flyway);
        assertThat(flyway.info().current().getVersion().getVersion()).isEqualTo("2");
        try (var connection = OracleFixture.connect("baseline");
                var sql = connection.createStatement()) {
            sql.executeUpdate(
                    "INSERT INTO"
                        + " ifd_datasource(id,name,enabled,schema_name,row_revision,content_revision,created_at,updated_at)"
                        + " VALUES(999001,'baseline"
                        + " fixture',1,'fixture',1,1,LOCALTIMESTAMP,LOCALTIMESTAMP)");
            try (var write =
                    connection.prepareStatement(
                            "INSERT INTO"
                                + " ifd_object_note(id,source_id,resource_key,comment_mode,description,row_revision,created_at,updated_at)"
                                + " VALUES(999001,999001,'fixture','INHERIT',?,1,LOCALTIMESTAMP,LOCALTIMESTAMP)")) {
                write.setNCharacterStream(1, new StringReader("校园资源😀"));
                write.executeUpdate();
            }
        }
        ReleaseMigrations.migrate(flyway);
        try (var connection = OracleFixture.connect("baseline");
                var sql = connection.createStatement();
                var rows =
                        sql.executeQuery(
                                "SELECT description,visible_to_users FROM ifd_object_note WHERE"
                                        + " id=999001")) {
            assertThat(rows.next()).isTrue();
            assertThat(rows.getNString(1)).isEqualTo("校园资源😀");
            assertThat(rows.getInt(2)).isEqualTo(1);
        }
        assertThat(flyway.migrate().migrationsExecuted).isZero();
    }
}
