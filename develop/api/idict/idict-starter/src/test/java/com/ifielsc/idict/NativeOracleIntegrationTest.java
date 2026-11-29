// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ifielsc.idict.common.BusinessException;
import com.ifielsc.idict.contract.export.ExportRequest;
import com.ifielsc.idict.contract.knowledge.CategoryRequest;
import com.ifielsc.idict.contract.knowledge.NoteRequest;
import com.ifielsc.idict.contract.knowledge.RuleCondition;
import com.ifielsc.idict.contract.role.RoleRequest;
import com.ifielsc.idict.contract.sample.QueryRequest;
import com.ifielsc.idict.contract.sample.SampleAction;
import com.ifielsc.idict.contract.sample.SampleConfigRequest;
import com.ifielsc.idict.contract.sample.SampleRuleRequest;
import com.ifielsc.idict.contract.source.SourceRequest;
import com.ifielsc.idict.contract.user.UserRequest;
import com.ifielsc.idict.core.catalog.CatalogService;
import com.ifielsc.idict.core.catalog.OverviewService;
import com.ifielsc.idict.core.export.ExportService;
import com.ifielsc.idict.core.knowledge.CategoryService;
import com.ifielsc.idict.core.knowledge.NoteService;
import com.ifielsc.idict.core.role.RoleService;
import com.ifielsc.idict.core.sample.QueryService;
import com.ifielsc.idict.core.sample.SampleConfiguration;
import com.ifielsc.idict.core.sample.SampleService;
import com.ifielsc.idict.core.source.SourceService;
import com.ifielsc.idict.core.sync.SyncService;
import com.ifielsc.idict.core.user.UserService;
import com.ifielsc.idict.infra.mapper.MetadataMapper;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/** Explicitly registered Oracle-only integration fixture, not the P6 platform/source matrix. */
@SpringBootTest
@EnabledIfSystemProperty(named = "idict.oracleRoot", matches = ".+")
class NativeOracleIntegrationTest {
    private static final java.nio.file.Path RUNTIME = MetadataIntegrationTest.runtime();

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry r) {
        var account = OracleFixture.account("platform");
        r.add("spring.datasource.url", () -> OracleFixture.configuration().path("url").asText());
        r.add("spring.datasource.username", () -> account.path("username").asText());
        r.add("spring.datasource.password", () -> account.path("password").asText());
        r.add("idict.platform-db", () -> "oracle");
        r.add("spring.flyway.locations", () -> "classpath:db/release/oracle");
        r.add("idict.runtime-directory", () -> RUNTIME.toString());
        r.add("idict.bootstrap.enabled", () -> true);
        r.add("idict.bootstrap.username", () -> "administrator");
        r.add("idict.bootstrap.password", () -> UUID.randomUUID().toString());
        r.add("idict.scheduler.enabled", () -> false);
    }

    @Autowired SourceService sources;
    @Autowired SyncService sync;
    @Autowired UserService users;
    @Autowired RoleService roles;
    @Autowired MetadataMapper metadata;
    @Autowired CatalogService catalog;
    @Autowired CategoryService categories;
    @Autowired NoteService notes;
    @Autowired SampleConfiguration configuration;
    @Autowired SampleService samples;
    @Autowired QueryService queries;
    @Autowired ExportService exports;
    @Autowired OverviewService overview;
    @Autowired com.ifielsc.idict.core.audit.AuditQueryService auditQuery;

    private void fixture() throws Exception {
        try (var c = OracleFixture.connect("source");
                var s = c.createStatement()) {
            boolean exists;
            try (var rs =
                    s.executeQuery(
                            "SELECT COUNT(*) FROM user_tables WHERE table_name='CAMPUS_ROOM'")) {
                rs.next();
                exists = rs.getInt(1) > 0;
            }
            if (!exists) {
                s.execute(
                        "CREATE TABLE CAMPUS_ROOM (ID NUMBER(10) PRIMARY KEY,NAME"
                            + " NVARCHAR2(128),CAPACITY NUMBER(10),CREATED_AT DATE,REMARK CLOB)");
                s.execute("COMMENT ON TABLE CAMPUS_ROOM IS '校园房间'");
                s.execute("COMMENT ON COLUMN CAMPUS_ROOM.NAME IS '房间名称'");
                s.execute("INSERT INTO CAMPUS_ROOM VALUES(1,N'教学楼101',30,SYSDATE,'synthetic')");
                s.execute(
                        "CREATE VIEW CAMPUS_ROOM_VIEW AS SELECT ID,NAME,CAPACITY FROM CAMPUS_ROOM");
                s.execute(
                        "CREATE OR REPLACE FUNCTION CAMPUS_CAPACITY(p_room IN NUMBER) RETURN NUMBER"
                                + " IS BEGIN RETURN p_room+1; END;");
                String reader = OracleFixture.account("reader").path("username").asText();
                if (!reader.matches("IDICT_[A-Z0-9_]+")) throw new IllegalArgumentException();
                s.execute("GRANT SELECT ON CAMPUS_ROOM TO " + reader);
                s.execute("GRANT SELECT ON CAMPUS_ROOM_VIEW TO " + reader);
            }
        }
    }

    private void await(long task) throws Exception {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(45);
        while (sync.getDetail(task).status().equals("RUNNING") && System.nanoTime() < end)
            Thread.sleep(20);
        var result = sync.getDetail(task);
        assertThat(result.status()).as("task error %s", result.errorCode()).isEqualTo("SUCCESS");
    }

    @Test
    void platformAndReadOnlySourceUseOracle11gAcrossCorePaths() throws Exception {
        fixture();
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        long role =
                roles.create(
                        new RoleRequest(
                                "O" + suffix.toUpperCase(java.util.Locale.ROOT),
                                "Oracle角色",
                                true,
                                null),
                        1);
        long user =
                users.create(
                        new UserRequest(
                                "o" + suffix,
                                UUID.randomUUID().toString(),
                                true,
                                "zh-CN",
                                List.of(Long.toString(role)),
                                null),
                        1);
        assertThat(users.getDetail(user).loginName()).isEqualTo("o" + suffix);
        assertThat(users.queryPage(1, 1, null, null, null).list()).hasSize(1);
        assertThat(users.queryPage(2, 1, null, null, null).list()).hasSize(1);
        assertThat(roles.queryPage(1, 1, null).list()).hasSize(1);
        var cfg = OracleFixture.configuration();
        var reader = OracleFixture.account("reader");
        long source =
                sources.create(
                        new SourceRequest(
                                "校园 Oracle " + suffix,
                                true,
                                "ORACLE",
                                cfg.path("host").asText(),
                                cfg.path("port").asInt(),
                                cfg.path("service").asText(),
                                OracleFixture.account("source").path("username").asText(),
                                reader.path("username").asText(),
                                "REPLACE",
                                reader.path("password").asText(),
                                false,
                                null),
                        1);
        assertThat(sources.queryPage(1, 1, null).list()).hasSize(1);
        try (var connection = OracleFixture.connect("reader")) {
            // Keep raw adapter diagnostics visible in this synthetic compatibility test.
            new com.ifielsc.idict.connector.catalog.OracleMetadataReader()
                    .read(connection, sources.scope(sources.require(source)));
        }
        await(sync.synchronize(source, 1));
        var objects = metadata.all(source);
        assertThat(objects).anyMatch(o -> o.objectType().equals("FUNCTION"));
        var room =
                objects.stream()
                        .filter(o -> o.objectName().equals("CAMPUS_ROOM"))
                        .findFirst()
                        .orElseThrow();
        assertThat(metadata.page(source, null, null, 0, 1)).hasSize(1);
        assertThat(catalog.queryPage(1, source, null, null, null, false, 1, 1).list()).hasSize(1);
        categories.create(1, source, new CategoryRequest(null, "校园设施", 1, null));
        assertThat(categories.query(1, source, true, null)).anyMatch(c -> "校园设施".equals(c.name()));
        notes.update(
                1,
                room.id(),
                null,
                new NoteRequest(
                        "OVERRIDE",
                        "人工房间说明",
                        "中文说明".repeat(1500),
                        null,
                        "2026-11-29 00:00:00",
                        null));
        assertThat(notes.dto(room, null, room.sourceComment()).effectiveComment())
                .isEqualTo("人工房间说明");
        assertThat(catalog.queryPage(1, source, null, "人工房间说明", null, false, 1, 20).total())
                .isPositive();
        var sc = configuration.getDetail(1, source);
        configuration.update(
                1,
                source,
                new SampleConfigRequest(
                        "INHERIT",
                        "PLATFORM",
                        null,
                        null,
                        null,
                        sc.revision(),
                        sc.sourceRevision()));
        configuration.saveRule(
                1,
                source,
                null,
                new SampleRuleRequest(
                        "房间样例",
                        1,
                        true,
                        new RuleCondition(null, null, null, "NAME", "EQUALS", "CAMPUS_ROOM"),
                        new SampleAction(
                                10,
                                List.of("ID", "NAME", "CAPACITY"),
                                List.of(),
                                List.of(),
                                "FIRST",
                                null,
                                List.of(),
                                Map.of()),
                        null));
        await(samples.synchronize(1, source, "MANUAL"));
        assertThat(samples.read(1, room.id()).status()).isEqualTo("READY");
        var query =
                queries.execute(
                        1,
                        source,
                        new QueryRequest(
                                UUID.randomUUID().toString(),
                                "SELECT ID,NAME FROM CAMPUS_ROOM",
                                List.of(),
                                10,
                                5));
        assertThat(query.rows()).hasSize(1);
        assertThatThrownBy(
                        () ->
                                queries.execute(
                                        1,
                                        source,
                                        new QueryRequest(
                                                UUID.randomUUID().toString(),
                                                "DELETE FROM CAMPUS_ROOM",
                                                List.of(),
                                                10,
                                                5)))
                .isInstanceOf(BusinessException.class);
        long second = sync.synchronize(source, 1);
        await(second);
        assertThat(sync.getDetail(second).addedCount()).isZero();
        assertThat(notes.dto(room, null, room.sourceComment()).effectiveComment())
                .isEqualTo("人工房间说明");
        assertThat(sync.queryPage(source, 1, 1).list()).hasSize(1);
        assertThat(overview.read(1).tableCount()).isPositive();
        var request =
                new ExportRequest(
                        List.of(room.id().toString()),
                        null,
                        "DDL",
                        "zh-CN",
                        false,
                        "NATIVE",
                        null,
                        null);
        long export = Long.parseLong(exports.create(1, request).id());
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (exports.detail(1, export).status().equals("RUNNING") && System.nanoTime() < end)
            Thread.sleep(20);
        var result = exports.detail(1, export);
        assertThat(result.status())
                .as("export: %s / %s", result.errorCode(), result.ddl())
                .isIn("SUCCESS", "PARTIAL_SUCCESS");
        assertThat(exports.download(1, export).bytes()).isNotEmpty();
        var auditPage =
                auditQuery.queryPage(
                        1, 1, 1, null, null, null, "SOURCE_CREATE", "OK", source, null);
        assertThat(auditPage.total()).isEqualTo(1);
        assertThat(auditPage.list().getFirst().sourceId()).isEqualTo(Long.toString(source));
        assertThat(
                        auditQuery
                                .getDetail(1, Long.parseLong(auditPage.list().getFirst().id()))
                                .targetType())
                .isEqualTo("SOURCE");
    }

    @Test
    void secondRuntimeCannotOwnTheActiveOraclePlatform() throws Exception {
        var runtime = FoundationIntegrationTest.createRuntime();
        var account = OracleFixture.account("platform");
        var physical =
                new org.springframework.jdbc.datasource.DriverManagerDataSource(
                        OracleFixture.configuration().path("url").asText(),
                        account.path("username").asText(),
                        account.path("password").asText());
        try (var second = new com.ifielsc.idict.framework.SingleInstance(runtime.toString())) {
            org.assertj.core.api.Assertions.assertThatThrownBy(
                            () -> second.acquirePlatform(physical, "oracle", false))
                    .isInstanceOf(IllegalStateException.class);
        }
    }
}
