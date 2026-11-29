// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ifielsc.idict.common.BusinessException;
import com.ifielsc.idict.contract.source.SourceRequest;
import com.ifielsc.idict.core.catalog.MetadataCodec;
import com.ifielsc.idict.core.catalog.MetadataStore;
import com.ifielsc.idict.core.source.SourceDeletionService;
import com.ifielsc.idict.core.source.SourceLocks;
import com.ifielsc.idict.core.source.SourceService;
import com.ifielsc.idict.core.sync.DifferenceLogs;
import com.ifielsc.idict.core.sync.SyncService;
import com.ifielsc.idict.infra.mapper.TaskMapper;
import com.ifielsc.idict.spi.CollectionException;
import com.ifielsc.idict.spi.DatabaseType;
import com.ifielsc.idict.spi.MetadataSnapshot;
import com.ifielsc.idict.spi.ObjectIdentity;
import com.ifielsc.idict.spi.ReadScope;
import com.ifielsc.idict.spi.SourceConnection;
import com.ifielsc.idict.spi.SourceConnector;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

@SpringBootTest
@AutoConfigureMockMvc
class MetadataIntegrationTest {
    static final Path RUNTIME = runtime();
    static final String PASSWORD = java.util.UUID.randomUUID().toString();
    @Autowired SourceService sources;
    @Autowired SourceDeletionService deletion;
    @Autowired SyncService sync;
    @Autowired MetadataStore metadata;
    @Autowired MetadataCodec codec;
    @Autowired JdbcTemplate jdbc;
    @Autowired SourceLocks locks;
    @Autowired TaskMapper tasks;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    @MockitoBean(name = "mysqlConnector")
    SourceConnector connector;

    @MockitoSpyBean DifferenceLogs logs;

    static Path runtime() {
        try {
            Path path = FoundationIntegrationTest.createRuntime();
            Files.createDirectories(path.resolve("secrets"));
            Files.writeString(path.resolve("secrets/connection.key"), "ab".repeat(32));
            return path;
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add(
                "spring.datasource.url", () -> "jdbc:sqlite:" + RUNTIME.resolve("platform.db"));
        registry.add("idict.runtime-directory", RUNTIME::toString);
        registry.add("idict.bootstrap.enabled", () -> true);
        registry.add("idict.bootstrap.username", () -> "administrator");
        registry.add("idict.bootstrap.password", () -> PASSWORD);
    }

    @BeforeEach
    void connector() {
        when(connector.type()).thenReturn(DatabaseType.MYSQL);
    }

    SourceRequest request(String schema, String action, String password, String revision) {
        return new SourceRequest(
                "Fixture",
                true,
                "MYSQL",
                "127.0.0.1",
                13362,
                schema,
                schema,
                "reader",
                action,
                password,
                false,
                revision);
    }

    long source() {
        return sources.create(request("fixture", "REPLACE", "synthetic-source-password", null), 1);
    }

    MetadataSnapshot.DbObject object(String name, String raw) {
        return new MetadataSnapshot.DbObject(
                new ObjectIdentity("fixture", "fixture", "TABLE", name, null),
                "源备注",
                null,
                "NOT_APPLICABLE",
                Map.of(),
                List.of(
                        new MetadataSnapshot.Column(
                                "CaseColumn",
                                1,
                                raw,
                                "INTEGER",
                                null,
                                10,
                                0,
                                false,
                                null,
                                null,
                                "字段备注",
                                Map.of())),
                List.of(
                        new MetadataSnapshot.Constraint(
                                "pk_" + name,
                                "PRIMARY_KEY",
                                null,
                                null,
                                null,
                                null,
                                List.of(
                                        new MetadataSnapshot.ConstraintColumn(
                                                1, "CaseColumn", null)))),
                List.of(),
                List.of(),
                List.of());
    }

    void snapshot(MetadataSnapshot.DbObject... objects) {
        org.mockito.Mockito.doReturn(new MetadataSnapshot(List.of(objects)))
                .when(connector)
                .read(any(), any());
    }

    long run(long source) throws Exception {
        long id = sync.synchronize(source, 1);
        await(id);
        return id;
    }

    void await(long id) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < deadline) {
            var row = tasks.find(id);
            if (!row.status().equals("RUNNING")) {
                try (var ignored = locks.acquire(row.sourceId())) {
                    return;
                } catch (BusinessException busy) {
                    /* Final log is still being written. */
                }
            }
            Thread.sleep(10);
        }
        throw new AssertionError("Task did not finish");
    }

    @Test
    void draftConnectionTestsDoNotPersistConfigurationOrMetadata() {
        var before = jdbc.queryForList("SELECT * FROM ifd_datasource ORDER BY id");
        var connections = jdbc.queryForList("SELECT * FROM ifd_connection ORDER BY id");
        var runs = jdbc.queryForList("SELECT * FROM ifd_task_run ORDER BY id");
        sources.testDraft(null, request("draft", "REPLACE", "test-only-secret", null), 1);
        var captured = ArgumentCaptor.forClass(SourceConnection.class);
        var scope = ArgumentCaptor.forClass(ReadScope.class);
        verify(connector).test(captured.capture(), scope.capture());
        assertThat(captured.getValue().database()).isEqualTo("draft");
        assertThat(captured.getValue().password()).isEqualTo("test-only-secret");
        assertThat(scope.getValue().schema()).isEqualTo("draft");
        assertThat(jdbc.queryForList("SELECT * FROM ifd_datasource ORDER BY id")).isEqualTo(before);
        assertThat(jdbc.queryForList("SELECT * FROM ifd_connection ORDER BY id"))
                .isEqualTo(connections);
        assertThat(jdbc.queryForList("SELECT * FROM ifd_task_run ORDER BY id")).isEqualTo(runs);
        assertThatThrownBy(() -> sources.testDraft(null, request("draft", "KEEP", null, null), 1))
                .hasMessage("BAD_REQUEST");
    }

    @Test
    void editingDraftUsesSelectedCredentialsAndRejectsConflictsWithoutSaving() throws Exception {
        long id = source();
        var original = sources.require(id);
        for (String action : List.of("KEEP", "REPLACE", "CLEAR")) {
            var draft =
                    new SourceRequest(
                            "Draft",
                            false,
                            "MYSQL",
                            "127.0.0.2",
                            13363,
                            "fixture",
                            "fixture",
                            "draft_reader",
                            action,
                            action.equals("REPLACE") ? "replacement-test-secret" : null,
                            true,
                            "1");
            sources.testDraft(id, draft, 1);
        }
        var captured = ArgumentCaptor.forClass(SourceConnection.class);
        verify(connector, times(3)).test(captured.capture(), any());
        assertThat(captured.getAllValues())
                .extracting(SourceConnection::password)
                .containsExactly("synthetic-source-password", "replacement-test-secret", "");
        assertThat(captured.getAllValues())
                .allSatisfy(
                        c -> {
                            assertThat(c.host()).isEqualTo("127.0.0.2");
                            assertThat(c.port()).isEqualTo(13363);
                            assertThat(c.username()).isEqualTo("draft_reader");
                            assertThat(c.tls()).isTrue();
                        });
        assertThat(sources.require(id)).isEqualTo(original);
        assertThatThrownBy(() -> sources.testDraft(id, request("fixture", "KEEP", null, "2"), 1))
                .hasMessage("CONFLICT");
        assertThatThrownBy(() -> sources.testDraft(id, request("other", "KEEP", null, "1"), 1))
                .hasMessage("BAD_REQUEST");
        try (var ignored = locks.acquire(id)) {
            assertThatThrownBy(
                            () -> sources.testDraft(id, request("fixture", "KEEP", null, "1"), 1))
                    .hasMessage("SOURCE_BUSY");
        }
        doThrow(new CollectionException("SOURCE_PERMISSION_DENIED"))
                .when(connector)
                .test(any(), any());
        assertThatThrownBy(() -> sources.testDraft(id, request("fixture", "KEEP", null, "1"), 1))
                .hasMessage("SOURCE_PERMISSION_DENIED");
        assertThat(sources.require(id)).isEqualTo(original);
    }

    @Test
    void credentialsAreEncryptedBoundAndNeverReturned() throws Exception {
        long id = source();
        String ciphertext =
                jdbc.queryForObject(
                        "SELECT credential_cipher FROM ifd_connection WHERE source_id=?",
                        String.class,
                        id);
        assertThat(ciphertext).startsWith("v1.").doesNotContain("synthetic-source-password");
        assertThat(json.writeValueAsString(sources.getDetail(id)))
                .doesNotContain("synthetic-source-password", "credentialCipher", ciphertext);
        sources.update(id, request("fixture", "KEEP", null, "1"), 1);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT credential_cipher FROM ifd_connection WHERE source_id=?",
                                String.class,
                                id))
                .isEqualTo(ciphertext);
        assertThatThrownBy(() -> sources.update(id, request("fixture", "CLEAR", null, "1"), 1))
                .hasMessage("CONFLICT");
        sources.update(id, request("fixture", "CLEAR", null, "2"), 1);
        assertThat(sources.getDetail(id).credentialConfigured()).isFalse();
    }

    @Test
    void firstImportNoOpAndChangesPreserveObjectIdentity() throws Exception {
        long id = source();
        snapshot(object("alpha", "int"));
        long first = run(id);
        assertThat(sync.getDetail(first).status()).isEqualTo("SUCCESS");
        assertThat(sync.getDetail(first).addedCount()).isEqualTo(1);
        var initial = metadata.queryPage(id, null, null, 1, 20).list().getFirst();
        String timestamp = initial.updatedAt();
        long second = run(id);
        assertThat(sync.getDetail(second).addedCount()).isZero();
        assertThat(sync.differences(second)).isEmpty();
        var unchanged = metadata.queryPage(id, null, null, 1, 20).list().getFirst();
        assertThat(unchanged.id()).isEqualTo(initial.id());
        assertThat(unchanged.updatedAt()).isEqualTo(timestamp);
        snapshot(object("alpha", "bigint"), object("beta", "int"));
        long third = run(id);
        assertThat(sync.getDetail(third).changedCount()).isEqualTo(1);
        assertThat(sync.getDetail(third).addedCount()).isEqualTo(1);
        assertThat(
                        metadata.getDetail(Long.parseLong(initial.id()))
                                .structure()
                                .columns()
                                .getFirst()
                                .rawType())
                .isEqualTo("bigint");
        assertThat(
                        sync.differences(third).stream()
                                .filter(d -> d.change().equals("CHANGED"))
                                .findFirst()
                                .orElseThrow()
                                .changedParts())
                .contains("COLUMNS");
        snapshot(object("beta", "int"));
        assertThat(sync.getDetail(run(id)).deletedCount()).isEqualTo(1);
        assertThat(metadata.queryPage(id, null, null, 1, 20).total()).isEqualTo(1);
    }

    @Test
    void failureAndDuplicateIdentityRollBackCurrentStructure() throws Exception {
        long id = source();
        snapshot(object("alpha", "int"));
        run(id);
        when(connector.read(any(), any()))
                .thenThrow(new CollectionException("SOURCE_PERMISSION_DENIED"));
        long failed = run(id);
        assertThat(sync.getDetail(failed).errorCode()).isEqualTo("SOURCE_PERMISSION_DENIED");
        assertThat(metadata.queryPage(id, null, null, 1, 20).total()).isEqualTo(1);
        snapshot(object("alpha", "bigint"), object("alpha", "bigint"));
        assertThat(sync.getDetail(run(id)).status()).isEqualTo("FAILED");
        long objectId =
                Long.parseLong(metadata.queryPage(id, null, null, 1, 20).list().getFirst().id());
        assertThat(metadata.getDetail(objectId).structure().columns().getFirst().rawType())
                .isEqualTo("int");
    }

    @Test
    void sourceLockRejectsParallelSyncEditAndDelete() throws Exception {
        long id = source();
        CountDownLatch started = new CountDownLatch(1), release = new CountDownLatch(1);
        when(connector.read(any(), any()))
                .thenAnswer(
                        call -> {
                            started.countDown();
                            release.await(5, TimeUnit.SECONDS);
                            return new MetadataSnapshot(List.of());
                        });
        long task = sync.synchronize(id, 1);
        assertThat(started.await(3, TimeUnit.SECONDS)).isTrue();
        try {
            assertThatThrownBy(() -> sync.synchronize(id, 1)).hasMessage("SOURCE_BUSY");
            assertThatThrownBy(() -> sources.update(id, request("fixture", "KEEP", null, "1"), 1))
                    .hasMessage("SOURCE_BUSY");
            assertThatThrownBy(() -> deletion.preview(id, 1)).hasMessage("SOURCE_BUSY");
        } finally {
            release.countDown();
            await(task);
        }
    }

    @Test
    void deletionIsBoundToActorAndScopeAndDeletesOnlyItsSource() throws Exception {
        long first = source(), second = source();
        snapshot(object("alpha", "int"));
        run(first);
        run(second);
        var preview = deletion.preview(first, 1);
        assertThatThrownBy(() -> deletion.delete(first, 2, preview.confirmationToken()))
                .hasMessage("DELETE_PREVIEW_EXPIRED");
        sources.update(first, request("fixture", "KEEP", null, "1"), 1);
        assertThatThrownBy(() -> deletion.delete(first, 1, preview.confirmationToken()))
                .hasMessage("CONFLICT");
        var current = deletion.preview(first, 1);
        assertThat(current.counts()).containsEntry("objects", 1L).containsEntry("columns", 1L);
        assertThat(deletion.delete(first, 1, current.confirmationToken())).isTrue();
        assertThatThrownBy(() -> sources.getDetail(first)).hasMessage("NOT_FOUND");
        assertThat(metadata.queryPage(second, null, null, 1, 20).total()).isEqualTo(1);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT COUNT(*) FROM ifd_task_run WHERE source_id=?",
                                Long.class,
                                first))
                .isZero();
        assertThat(Files.exists(RUNTIME.resolve("differences/" + first))).isFalse();
        long replacement = source();
        assertThat(replacement).isNotEqualTo(first);
    }

    @Test
    void logFailureDoesNotRetryOrReclassifyCommittedMerge() throws Exception {
        long id = source();
        snapshot(object("alpha", "int"));
        doThrow(new java.io.IOException("fixture failure"))
                .when(logs)
                .write(anyLong(), anyLong(), any());
        long task = run(id);
        assertThat(sync.getDetail(task).status()).isEqualTo("SUCCESS");
        assertThat(sync.getDetail(task).warningCode()).isEqualTo("DIFF_LOG_WRITE_FAILED");
        assertThat(metadata.queryPage(id, null, null, 1, 20).total()).isEqualTo(1);
    }

    @Test
    void interruptedTaskIsFailedWithoutRestartingSourceWork() {
        long id = source();
        jdbc.update(
                "INSERT INTO"
                    + " ifd_task_run(id,source_id,requested_by,task_type,trigger_type,status,started_at,total_count,success_count,failure_count,added_count,changed_count,deleted_count)"
                    + " VALUES(999999,?,1,'METADATA_SYNC','MANUAL','RUNNING','2026-11-06"
                    + " 01:00:00',0,0,0,0,0,0)",
                id);
        sync.markInterrupted();
        assertThat(sync.getDetail(999999).status()).isEqualTo("FAILED");
        assertThat(sync.getDetail(999999).errorCode()).isEqualTo("SERVICE_INTERRUPTED");
    }

    @Test
    void apiRejectsForbiddenModesAndUnauthorizedReads() throws Exception {
        assertThat(mvc.perform(get("/api/datasources")).andReturn().getResponse().getStatus())
                .isEqualTo(401);
        var initial = mvc.perform(get("/api/auth/session")).andReturn();
        var anon = (MockHttpSession) initial.getRequest().getSession();
        String token =
                json.readTree(initial.getResponse().getContentAsString())
                        .path("data")
                        .path("csrfToken")
                        .asText();
        var login =
                mvc.perform(
                                post("/api/auth/login")
                                        .session(anon)
                                        .header("X-Idict-CSRF", token)
                                        .contentType("application/json")
                                        .content(
                                                json.writeValueAsString(
                                                        Map.of(
                                                                "loginName",
                                                                "administrator",
                                                                "password",
                                                                PASSWORD))))
                        .andReturn();
        var session = (MockHttpSession) login.getRequest().getSession();
        String csrf =
                json.readTree(login.getResponse().getContentAsString())
                        .path("data")
                        .path("csrfToken")
                        .asText();
        long id = source();
        String draft = json.writeValueAsString(request("fixture", "REPLACE", "draft-secret", null));
        assertThat(
                        mvc.perform(
                                        post("/api/datasources/test")
                                                .session(session)
                                                .contentType("application/json")
                                                .content(draft))
                                .andReturn()
                                .getResponse()
                                .getStatus())
                .isEqualTo(403);
        var tested =
                mvc.perform(
                                post("/api/datasources/test")
                                        .session(session)
                                        .header("X-Idict-CSRF", csrf)
                                        .contentType("application/json")
                                        .content(draft))
                        .andReturn()
                        .getResponse();
        assertThat(tested.getStatus()).isEqualTo(200);
        assertThat(tested.getContentAsString()).doesNotContain("draft-secret", "password");
        assertThat(
                        mvc.perform(
                                        post("/api/datasources/" + id + "/test")
                                                .session(session)
                                                .header("X-Idict-CSRF", csrf)
                                                .contentType("application/json")
                                                .content(
                                                        json.writeValueAsString(
                                                                request(
                                                                        "fixture", "KEEP", null,
                                                                        "1"))))
                                .andReturn()
                                .getResponse()
                                .getStatus())
                .isEqualTo(200);
        assertThat(
                        mvc.perform(
                                        post("/api/datasources/" + id + "/test")
                                                .session(session)
                                                .header("X-Idict-CSRF", csrf))
                                .andReturn()
                                .getResponse()
                                .getStatus())
                .isEqualTo(200);
        assertThat(
                        mvc.perform(
                                        post("/api/datasources/" + id + "/sync")
                                                .session(session)
                                                .header("X-Idict-CSRF", csrf)
                                                .contentType("application/json")
                                                .content("{\"mode\":\"FULL\"}"))
                                .andReturn()
                                .getResponse()
                                .getStatus())
                .isEqualTo(400);
        assertThat(
                        mvc.perform(
                                        post("/api/datasources/" + id + "/reset")
                                                .session(session)
                                                .header("X-Idict-CSRF", csrf))
                                .andReturn()
                                .getResponse()
                                .getStatus())
                .isEqualTo(404);
    }

    @Test
    void canonicalIdentitySeparatesNullEmptyCaseAndRoutineSignatures() {
        String a = codec.key(1, new ObjectIdentity(null, "s", "FUNCTION", "f", "integer"));
        assertThat(a)
                .isNotEqualTo(codec.key(1, new ObjectIdentity("", "s", "FUNCTION", "f", "integer")))
                .isNotEqualTo(
                        codec.key(1, new ObjectIdentity(null, "s", "FUNCTION", "F", "integer")))
                .isNotEqualTo(codec.key(1, new ObjectIdentity(null, "s", "FUNCTION", "f", "text")))
                .isNotEqualTo(
                        codec.key(2, new ObjectIdentity(null, "s", "FUNCTION", "f", "integer")));
    }
}
