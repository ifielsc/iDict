// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ifielsc.idict.common.BusinessException;
import com.ifielsc.idict.contract.sample.SampleAction;
import com.ifielsc.idict.contract.sample.SampleRuleRequest;
import com.ifielsc.idict.contract.source.SourceRequest;
import com.ifielsc.idict.contract.user.UserRequest;
import com.ifielsc.idict.core.catalog.MetadataStore;
import com.ifielsc.idict.core.catalog.OverviewService;
import com.ifielsc.idict.core.sample.SampleConfiguration;
import com.ifielsc.idict.core.source.SourceService;
import com.ifielsc.idict.core.support.IdAllocator;
import com.ifielsc.idict.core.support.ManagementTransactions;
import com.ifielsc.idict.core.user.UserService;
import com.ifielsc.idict.infra.entity.MetaObjectRow;
import com.ifielsc.idict.infra.entity.SampleRow;
import com.ifielsc.idict.infra.entity.TaskRow;
import com.ifielsc.idict.infra.mapper.MetadataMapper;
import com.ifielsc.idict.infra.mapper.SampleMapper;
import com.ifielsc.idict.infra.mapper.TaskMapper;
import com.ifielsc.idict.infra.sample.RedisSamplePayloads;
import com.ifielsc.idict.spi.MetadataSnapshot;
import com.ifielsc.idict.spi.ObjectIdentity;
import com.ifielsc.idict.spi.SourceConnector;

import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@SpringBootTest
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class OverviewIntegrationTest {
    static final Path RUNTIME = MetadataIntegrationTest.runtime();
    static final String PASSWORD = UUID.randomUUID().toString();
    @Autowired OverviewService overview;
    @Autowired SourceService sources;
    @Autowired MetadataStore store;
    @Autowired MetadataMapper metadata;
    @Autowired SampleConfiguration config;
    @Autowired SampleMapper samples;
    @Autowired TaskMapper tasks;
    @Autowired IdAllocator ids;
    @Autowired ManagementTransactions transactions;
    @Autowired UserService users;
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    @MockitoBean(name = "mysqlConnector")
    SourceConnector connector;

    @MockitoBean RedisSamplePayloads redis;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", () -> "jdbc:sqlite:" + RUNTIME.resolve("platform.db"));
        r.add("idict.runtime-directory", RUNTIME::toString);
        r.add("idict.bootstrap.enabled", () -> true);
        r.add("idict.bootstrap.username", () -> "administrator");
        r.add("idict.bootstrap.password", () -> PASSWORD);
    }

    long source() {
        return sources.create(
                new SourceRequest(
                        "Campus " + UUID.randomUUID(),
                        true,
                        "MYSQL",
                        "127.0.0.1",
                        13362,
                        "campus",
                        "campus",
                        "reader",
                        "CLEAR",
                        null,
                        false,
                        null),
                1);
    }

    MetaObjectRow object(long source, String name, String type) {
        transactions.execute(
                () -> {
                    store.save(
                            source,
                            new MetadataSnapshot.DbObject(
                                    new ObjectIdentity("campus", "campus", type, name, null),
                                    "Campus fixture",
                                    null,
                                    "NOT_APPLICABLE",
                                    Map.of(),
                                    List.of(
                                            new MetadataSnapshot.Column(
                                                    "id",
                                                    1,
                                                    "INTEGER",
                                                    "INTEGER",
                                                    null,
                                                    10,
                                                    0,
                                                    false,
                                                    null,
                                                    null,
                                                    "Identifier",
                                                    Map.of())),
                                    List.of(),
                                    List.of(),
                                    List.of(),
                                    List.of()),
                            null,
                            LocalDateTime.now());
                    return null;
                });
        return metadata.all(source).stream()
                .filter(o -> o.objectName().equals(name))
                .findFirst()
                .orElseThrow();
    }

    @Test
    @Order(1)
    void emptyOverviewUsesRealZeroes() {
        var result = overview.read(1);
        assertThat(result.sourceCount()).isZero();
        assertThat(result.tableCount()).isZero();
        assertThat(result.fieldCount()).isZero();
        assertThat(result.sampledObjectCount()).isZero();
        assertThat(result.sources()).isEmpty();
        assertThat(result.recentTasks()).isEmpty();
    }

    @Test
    @Order(2)
    void countsCurrentObjectsAndFieldsWithoutSourceReads() {
        var before = overview.read(1);
        long source = source();
        source();
        object(source, "campus_room", "TABLE");
        object(source, "campus_spaces", "VIEW");
        object(source, "campus_summary", "MATERIALIZED_VIEW");
        object(source, "campus_function", "FUNCTION");
        var after = overview.read(1);
        assertThat(after.sourceCount()).isEqualTo(before.sourceCount() + 2);
        assertThat(after.tableCount()).isEqualTo(before.tableCount() + 1);
        assertThat(after.viewCount()).isEqualTo(before.viewCount() + 2);
        assertThat(after.fieldCount()).isEqualTo(before.fieldCount() + 3);
        assertThat(after.sampleEligibleCount()).isEqualTo(before.sampleEligibleCount() + 2);
        assertThat(after.uncategorizedCount()).isEqualTo(before.uncategorizedCount() + 3);
        assertThat(
                        after.sources().stream()
                                .filter(s -> s.id().equals("" + source))
                                .findFirst()
                                .orElseThrow()
                                .uncategorizedCount())
                .isEqualTo(3);
        verify(connector, never()).read(any(), any());
    }

    @Test
    @Order(3)
    void sampleCoverageRejectsStaleEmptyFailedAndMissingStoreEntries() {
        long source = source();
        config.saveRule(
                1,
                source,
                null,
                new SampleRuleRequest(
                        "Campus samples",
                        1,
                        true,
                        null,
                        new SampleAction(
                                10,
                                List.of("id"),
                                List.of(),
                                List.of(),
                                "FIRST",
                                null,
                                List.of(),
                                Map.of()),
                        null));
        for (String name :
                List.of(
                        "ready",
                        "zero",
                        "invalid",
                        "schema_changed",
                        "rule_changed",
                        "failed",
                        "missing",
                        "redis_ready")) {
            var object = object(source, name, "TABLE");
            String hash =
                    config.fingerprint(sources.require(source), object, config.select(object));
            samples.insertSample(
                    new SampleRow(
                            transactions.execute(() -> ids.next("sample")),
                            source,
                            object.resourceKey(),
                            name.startsWith("redis") || name.equals("missing")
                                    ? "REDIS"
                                    : "PLATFORM",
                            name.equals("schema_changed") ? "old-schema" : object.structureHash(),
                            name.equals("rule_changed") ? "old-rule" : hash,
                            LocalDateTime.now(),
                            name.equals("zero") ? 0 : 1,
                            name.equals("invalid") ? "INVALID" : "VALID",
                            name.equals("redis_ready")
                                    ? "present"
                                    : name.equals("missing")
                                            ? "missing"
                                            : "{\"columns\":[],\"rows\":[]}",
                            name.equals("failed") ? "SAMPLE_READ_FAILED" : null));
        }
        when(redis.countExisting(any()))
                .thenAnswer(
                        call ->
                                ((List<RedisSamplePayloads.Reference>) call.getArgument(0))
                                        .stream().filter(r -> r.key().equals("present")).count());
        assertThat(overview.read(1).sampledObjectCount()).isEqualTo(2);
        verify(redis, never()).read(anyLong(), anyString());
        org.mockito.Mockito.doThrow(new IllegalStateException("Synthetic unavailable store"))
                .when(redis)
                .countExisting(any());
        assertThat(overview.read(1).sampledObjectCount()).isEqualTo(1);
        jdbc.update(
                "UPDATE ifd_sample SET payload=NULL WHERE source_id=? AND store_type='PLATFORM'",
                source);
        assertThat(overview.read(1).sampledObjectCount()).isZero();
    }

    long task(long source, String type, String status, LocalDateTime finished) {
        long id = transactions.execute(() -> ids.next("task"));
        tasks.insert(
                new TaskRow(
                        id,
                        source,
                        1L,
                        "RUNNING",
                        LocalDateTime.of(2026, 11, 26, 9, 0),
                        null,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        null,
                        null,
                        null,
                        type,
                        "MANUAL"));
        if (finished != null)
            tasks.finish(
                    new TaskRow(
                            id,
                            source,
                            1L,
                            status,
                            LocalDateTime.of(2026, 11, 26, 9, 0),
                            finished,
                            1,
                            status.equals("SUCCESS") ? 1 : 0,
                            status.equals("SUCCESS") ? 0 : 1,
                            0,
                            0,
                            0,
                            null,
                            null,
                            null,
                            type,
                            "MANUAL"));
        return id;
    }

    @Test
    @Order(4)
    void recentRecordsAreBoundedAndResolvedFailuresDisappearPerTaskType() {
        long source = source(), other = source();
        var now = LocalDateTime.of(2026, 11, 26, 12, 0);
        task(source, "METADATA_SYNC", "FAILED", now.minusMinutes(10));
        long success = task(source, "METADATA_SYNC", "SUCCESS", now.minusMinutes(8));
        long partial = task(source, "SAMPLE_SYNC", "PARTIAL_SUCCESS", now.minusMinutes(5));
        long retry = task(other, "METADATA_SYNC", "RUNNING", null);
        long latest = task(other, "SAMPLE_SYNC", "FAILED", now.minusMinutes(1));
        var result = overview.read(1);
        assertThat(result.recentTasks())
                .extracting(t -> t.id())
                .containsExactly("" + latest, "" + partial, "" + success);
        assertThat(result.recentTasks().getFirst().finishedAt()).startsWith("2026-11-26 11:59");
        assertThat(result.attentionTasks())
                .extracting(t -> t.id())
                .containsExactly("" + latest, "" + retry, "" + partial);
        task(source, "SAMPLE_SYNC", "SUCCESS", now);
        assertThat(overview.read(1).attentionTasks())
                .extracting(t -> t.id())
                .doesNotContain("" + partial);
    }

    MockHttpSession login(String username) throws Exception {
        var initial = mvc.perform(get("/api/auth/session")).andReturn();
        var session = (MockHttpSession) initial.getRequest().getSession();
        String csrf =
                json.readTree(initial.getResponse().getContentAsString())
                        .path("data")
                        .path("csrfToken")
                        .asText();
        var result =
                mvc.perform(
                                post("/api/auth/login")
                                        .session(session)
                                        .header("X-Idict-CSRF", csrf)
                                        .contentType("application/json")
                                        .content(
                                                json.writeValueAsString(
                                                        Map.of(
                                                                "loginName",
                                                                username,
                                                                "password",
                                                                PASSWORD))))
                        .andReturn();
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        return (MockHttpSession) result.getRequest().getSession();
    }

    @Test
    @Order(5)
    void apiRequiresEnabledSystemAdministratorAndDoesNotWrite() throws Exception {
        long reader =
                users.create(
                        new UserRequest("campus_reader", PASSWORD, true, "zh-CN", List.of(), null),
                        1);
        assertThatThrownBy(() -> overview.read(reader)).isInstanceOf(BusinessException.class);
        assertThat(mvc.perform(get("/api/admin/overview")).andReturn().getResponse().getStatus())
                .isEqualTo(401);
        assertThat(
                        mvc.perform(get("/api/admin/overview").session(login("campus_reader")))
                                .andReturn()
                                .getResponse()
                                .getStatus())
                .isEqualTo(403);
        var session = login("administrator");
        var sourceRows = jdbc.queryForList("SELECT * FROM ifd_datasource");
        var sampleRows = jdbc.queryForList("SELECT * FROM ifd_sample");
        var taskRows = jdbc.queryForList("SELECT * FROM ifd_task_run");
        var result =
                mvc.perform(get("/api/admin/overview").session(session)).andReturn().getResponse();
        assertThat(result.getStatus()).isEqualTo(200);
        assertThat(
                        json.readTree(result.getContentAsString())
                                .path("data")
                                .path("recentTasks")
                                .size())
                .isLessThanOrEqualTo(3);
        assertThat(result.getContentAsString())
                .doesNotContain("credential", "payload", "reader_password");
        assertThat(jdbc.queryForList("SELECT * FROM ifd_datasource")).isEqualTo(sourceRows);
        assertThat(jdbc.queryForList("SELECT * FROM ifd_sample")).isEqualTo(sampleRows);
        assertThat(jdbc.queryForList("SELECT * FROM ifd_task_run")).isEqualTo(taskRows);
        jdbc.update("UPDATE ifd_role SET enabled=0 WHERE system_admin=1");
        try {
            assertThatThrownBy(() -> overview.read(1)).isInstanceOf(BusinessException.class);
        } finally {
            jdbc.update("UPDATE ifd_role SET enabled=1 WHERE system_admin=1");
        }
        verify(connector, never()).read(any(), any());
        verify(redis, never()).read(anyLong(), anyString());
    }
}
