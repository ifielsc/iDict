// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ifielsc.idict.common.BusinessException;
import com.ifielsc.idict.contract.export.ExportRequest;
import com.ifielsc.idict.contract.knowledge.CategoryRequest;
import com.ifielsc.idict.contract.knowledge.NoteRequest;
import com.ifielsc.idict.contract.knowledge.RuleCondition;
import com.ifielsc.idict.contract.permission.GrantRequest;
import com.ifielsc.idict.contract.role.RoleRequest;
import com.ifielsc.idict.contract.sample.QueryRequest;
import com.ifielsc.idict.contract.sample.SampleAction;
import com.ifielsc.idict.contract.sample.SampleConfigRequest;
import com.ifielsc.idict.contract.sample.SampleRuleRequest;
import com.ifielsc.idict.contract.source.SourceRequest;
import com.ifielsc.idict.contract.user.UserRequest;
import com.ifielsc.idict.core.audit.AuditQueryService;
import com.ifielsc.idict.core.catalog.CatalogService;
import com.ifielsc.idict.core.catalog.OverviewService;
import com.ifielsc.idict.core.export.ExportService;
import com.ifielsc.idict.core.knowledge.CategoryService;
import com.ifielsc.idict.core.knowledge.NoteService;
import com.ifielsc.idict.core.permission.GrantService;
import com.ifielsc.idict.core.role.RoleService;
import com.ifielsc.idict.core.sample.QueryService;
import com.ifielsc.idict.core.sample.SampleConfiguration;
import com.ifielsc.idict.core.sample.SampleService;
import com.ifielsc.idict.core.source.SourceService;
import com.ifielsc.idict.core.sync.SyncService;
import com.ifielsc.idict.core.user.UserService;
import com.ifielsc.idict.infra.mapper.MetadataMapper;

import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

/** Opt-in core paths against registered independent platform databases and synthetic sources. */
@SpringBootTest
@EnabledIfSystemProperty(named = "idict.platformFixtureRoot", matches = ".+")
class NativePlatformMatrixTest {
    private static final Path RUNTIME = MetadataIntegrationTest.runtime();
    private static final String PLATFORM = System.getProperty("idict.matrixPlatform", "sqlite");
    private static final ObjectMapper JSON = new ObjectMapper();

    private static JsonNode fixtures() {
        try {
            return JSON.readTree(
                    Path.of(
                                    System.getProperty("idict.platformFixtureRoot"),
                                    "secrets/platform-matrix.json")
                            .toFile());
        } catch (Exception e) {
            throw new IllegalStateException("Registered platform fixture is unavailable", e);
        }
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry r) {
        var p = fixtures().path("platforms").path(PLATFORM);
        r.add(
                "spring.datasource.url",
                () ->
                        PLATFORM.equals("sqlite")
                                ? "jdbc:sqlite:" + RUNTIME.resolve("platform.db")
                                : p.path("url").asText());
        r.add("spring.datasource.username", () -> p.path("username").asText());
        r.add("spring.datasource.password", () -> p.path("password").asText());
        r.add("idict.platform-db", () -> PLATFORM);
        r.add("spring.flyway.locations", () -> "classpath:db/release/" + PLATFORM);
        r.add("idict.runtime-directory", RUNTIME::toString);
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
    @Autowired GrantService grants;
    @Autowired SampleConfiguration configuration;
    @Autowired SampleService samples;
    @Autowired QueryService queries;
    @Autowired ExportService exports;
    @Autowired OverviewService overview;
    @Autowired AuditQueryService audits;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactions;
    @Autowired com.ifielsc.idict.core.source.SourceLocks sourceLocks;

    @TestFactory
    Stream<DynamicTest> fourReadOnlySources() {
        var tests = new ArrayList<DynamicTest>();
        fixtures()
                .path("sources")
                .forEach(
                        source ->
                                tests.add(
                                        DynamicTest.dynamicTest(
                                                PLATFORM + " -> " + source.path("type").asText(),
                                                () -> verify(source))));
        return tests.stream();
    }

    private void await(long task) throws Exception {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(90);
        while (sync.getDetail(task).status().equals("RUNNING") && System.nanoTime() < end)
            Thread.sleep(20);
        assertThat(sync.getDetail(task).status())
                .as("task %s", sync.getDetail(task).errorCode())
                .isEqualTo("SUCCESS");
        // Commit precedes difference-log finalization; wait for the worker to release its lock.
        while (true) {
            try (var ignored =
                    sourceLocks.acquire(Long.parseLong(sync.getDetail(task).sourceId()))) {
                return;
            } catch (BusinessException busy) {
                if (busy.code() != com.ifielsc.idict.common.ErrorCode.SOURCE_BUSY
                        || System.nanoTime() >= end) throw busy;
                Thread.sleep(20);
            }
        }
    }

    private void verify(JsonNode f) throws Exception {
        long started = System.nanoTime();
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        String type = f.path("type").asText(), table = f.path("table").asText();
        long role =
                roles.create(
                        new RoleRequest(
                                "M" + suffix.toUpperCase(java.util.Locale.ROOT),
                                "校园角色",
                                true,
                                null),
                        1);
        long user =
                users.create(
                        new UserRequest(
                                "m" + suffix,
                                UUID.randomUUID().toString(),
                                true,
                                "zh-CN",
                                List.of(Long.toString(role)),
                                null),
                        1);
        assertThat(users.queryPage(1, 1, null, null, null).list()).hasSize(1);
        assertThat(roles.queryPage(1, 1, null).list()).hasSize(1);
        var request =
                new SourceRequest(
                        "校园 " + type + " " + suffix,
                        true,
                        type,
                        f.path("host").asText(),
                        f.path("port").asInt(),
                        f.path("database").asText(),
                        f.path("schema").asText(),
                        f.path("username").asText(),
                        "REPLACE",
                        f.path("password").asText(),
                        false,
                        null);
        long source = sources.create(request, 1);
        await(sync.synchronize(source, 1));
        var room =
                metadata.all(source).stream()
                        .filter(o -> table.equals(o.objectName()) && "TABLE".equals(o.objectType()))
                        .findFirst()
                        .orElseThrow();
        assertThat(metadata.all(source)).anyMatch(o -> o.objectType().equals("VIEW"));
        assertThat(catalog.queryPage(user, source, null, null, null, false, 1, 20).total())
                .isZero();
        long grant =
                grants.create(
                        role,
                        new GrantRequest(
                                "RESOURCE_READ",
                                "ALLOW",
                                "DATASOURCE",
                                Long.toString(source),
                                null,
                                null,
                                null),
                        1);
        assertThat(catalog.queryPage(user, source, null, null, null, false, 1, 1).list())
                .hasSize(1);
        categories.create(1, source, new CategoryRequest(null, "校园设施", 1, null));
        assertThat(categories.query(1, source, true, null)).anyMatch(c -> "校园设施".equals(c.name()));
        notes.update(
                1,
                room.id(),
                null,
                new NoteRequest(
                        "OVERRIDE",
                        "人工房间说明😀",
                        "中文说明".repeat(1500),
                        null,
                        "校".repeat(64) + "🌿".repeat(32),
                        null));
        assertThat(notes.dto(room, null, room.sourceComment()).businessUpdatedAt())
                .isEqualTo("校".repeat(64) + "🌿".repeat(32));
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
                        new RuleCondition(null, null, null, "NAME", "EQUALS", table),
                        new SampleAction(
                                10,
                                List.of(f.path("idColumn").asText(), f.path("nameColumn").asText()),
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
                                "SELECT "
                                        + f.path("idColumn").asText()
                                        + ","
                                        + f.path("nameColumn").asText()
                                        + " FROM "
                                        + table,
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
                                                "DELETE FROM " + table,
                                                List.of(),
                                                10,
                                                5)))
                .isInstanceOf(BusinessException.class);
        long second = sync.synchronize(source, 1);
        await(second);
        assertThat(sync.getDetail(second).addedCount()).isZero();
        assertThat(notes.dto(room, null, room.sourceComment()).effectiveComment())
                .isEqualTo("人工房间说明😀");
        assertThat(overview.read(1).tableCount()).isPositive();
        for (String format : List.of("DDL", "XLSX")) {
            long export =
                    Long.parseLong(
                            exports.create(
                                            1,
                                            new ExportRequest(
                                                    List.of(room.id().toString()),
                                                    null,
                                                    format,
                                                    "zh-CN",
                                                    false,
                                                    format.equals("DDL") ? "NATIVE" : null,
                                                    null,
                                                    null))
                                    .id());
            long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(60);
            while (exports.detail(1, export).status().equals("RUNNING") && System.nanoTime() < end)
                Thread.sleep(20);
            var result = exports.detail(1, export);
            assertThat(result.status())
                    .as("export %s: %s", format, result.errorCode())
                    .isIn("SUCCESS", "SUCCESS_WITH_WARNINGS", "PARTIAL_SUCCESS");
            assertThat(exports.download(1, export).bytes()).isNotEmpty();
        }
        assertThat(
                        audits.queryPage(
                                        1,
                                        1,
                                        1,
                                        null,
                                        null,
                                        null,
                                        "SOURCE_CREATE",
                                        "OK",
                                        source,
                                        null)
                                .total())
                .isEqualTo(1);
        var savedGrant = grants.getDetail(role, grant, 1);
        grants.delete(role, grant, savedGrant.revision(), 1);
        assertThat(catalog.queryPage(user, source, null, null, null, false, 1, 20).total())
                .isZero();
        new TransactionTemplate(transactions)
                .executeWithoutResult(
                        status -> {
                            jdbc.update(
                                    "UPDATE ifd_role SET name=? WHERE id=?",
                                    "rollback marker",
                                    role);
                            status.setRollbackOnly();
                        });
        assertThat(jdbc.queryForObject("SELECT name FROM ifd_role WHERE id=?", String.class, role))
                .isEqualTo("校园角色");
        assertThat(
                        jdbc.queryForList(
                                PLATFORM.equals("oracle")
                                        ? "SELECT \"version\" FROM \"ifd_schema_history\" WHERE"
                                                + " \"success\"=1"
                                        : "SELECT version FROM ifd_schema_history WHERE success="
                                                + (PLATFORM.equals("postgresql") ? "true" : "1"),
                                String.class))
                .containsExactlyInAnyOrder("1", "2");
        Path report = Path.of(System.getProperty("idict.reportRoot"), "matrix");
        Files.createDirectories(report);
        try (var connection = jdbc.getDataSource().getConnection()) {
            JSON.writeValue(
                    report.resolve(PLATFORM + "-" + type + ".json").toFile(),
                    Map.of(
                            "platform",
                            PLATFORM,
                            "source",
                            type,
                            "status",
                            "PASS",
                            "platformVersion",
                            connection.getMetaData().getDatabaseProductVersion(),
                            "elapsedMs",
                            TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started),
                            "checks",
                            List.of(
                                    "V1+V2",
                                    "CRUD",
                                    "paging",
                                    "incremental-idempotence",
                                    "notes-unicode",
                                    "search",
                                    "category",
                                    "grant-revoke",
                                    "platform-sample",
                                    "read-query",
                                    "write-rejected",
                                    "DDL-XLSX-download",
                                    "overview-audit",
                                    "rollback")));
        }
    }
}
