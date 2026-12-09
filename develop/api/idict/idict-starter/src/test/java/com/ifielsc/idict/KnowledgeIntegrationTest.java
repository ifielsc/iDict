// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ifielsc.idict.contract.knowledge.AssignmentRequest;
import com.ifielsc.idict.contract.knowledge.CategoryRequest;
import com.ifielsc.idict.contract.knowledge.NoteRequest;
import com.ifielsc.idict.contract.knowledge.RuleCondition;
import com.ifielsc.idict.contract.knowledge.RuleRequest;
import com.ifielsc.idict.contract.permission.GrantBatchRequest;
import com.ifielsc.idict.contract.permission.GrantRequest;
import com.ifielsc.idict.contract.permission.GrantVersion;
import com.ifielsc.idict.contract.role.RoleRequest;
import com.ifielsc.idict.contract.source.SourceRequest;
import com.ifielsc.idict.contract.user.UserRequest;
import com.ifielsc.idict.core.catalog.CatalogService;
import com.ifielsc.idict.core.catalog.MetadataCodec;
import com.ifielsc.idict.core.catalog.MetadataStore;
import com.ifielsc.idict.core.knowledge.AttachmentService;
import com.ifielsc.idict.core.knowledge.CategoryService;
import com.ifielsc.idict.core.knowledge.NoteService;
import com.ifielsc.idict.core.knowledge.RuleService;
import com.ifielsc.idict.core.permission.GrantService;
import com.ifielsc.idict.core.permission.PermissionService;
import com.ifielsc.idict.core.role.RoleService;
import com.ifielsc.idict.core.source.SourceDeletionService;
import com.ifielsc.idict.core.source.SourceLocks;
import com.ifielsc.idict.core.source.SourceService;
import com.ifielsc.idict.core.sync.SyncService;
import com.ifielsc.idict.core.user.UserService;
import com.ifielsc.idict.infra.mapper.KnowledgeMapper;
import com.ifielsc.idict.infra.mapper.MetadataMapper;
import com.ifielsc.idict.spi.DatabaseType;
import com.ifielsc.idict.spi.MetadataSnapshot;
import com.ifielsc.idict.spi.ObjectIdentity;
import com.ifielsc.idict.spi.SourceConnector;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import javax.imageio.ImageIO;

@SpringBootTest
@AutoConfigureMockMvc
class KnowledgeIntegrationTest {
    static final Path RUNTIME = MetadataIntegrationTest.runtime();
    static final String PASSWORD = UUID.randomUUID().toString();
    @Autowired SourceService sources;
    @Autowired SourceDeletionService deletion;
    @Autowired SyncService sync;
    @Autowired MetadataStore store;
    @Autowired MetadataMapper metadata;
    @Autowired MetadataCodec codec;
    @Autowired CatalogService catalog;
    @Autowired NoteService notes;

    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    AttachmentService attachments;

    @Autowired CategoryService categories;
    @Autowired RuleService rules;
    @Autowired RoleService roles;
    @Autowired UserService users;
    @Autowired GrantService grants;
    @Autowired com.ifielsc.idict.core.catalog.PortalCatalogService portal;
    @Autowired PermissionService permissions;
    @Autowired KnowledgeMapper knowledge;
    @Autowired SourceLocks locks;
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    @MockitoBean(name = "mysqlConnector")
    SourceConnector connector;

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
                        "Knowledge",
                        true,
                        "MYSQL",
                        "127.0.0.1",
                        13362,
                        "fixture",
                        "fixture",
                        "reader",
                        "CLEAR",
                        null,
                        false,
                        null),
                1);
    }

    MetadataSnapshot.DbObject object(
            String name, String type, String comment, String fieldComment) {
        return new MetadataSnapshot.DbObject(
                new ObjectIdentity("fixture", "fixture", type, name, null),
                comment,
                "SELECT * FROM hidden_salary",
                "AVAILABLE",
                Map.of("unsafeDependency", "hidden_salary"),
                List.of(
                        new MetadataSnapshot.Column(
                                "customer_code",
                                1,
                                "varchar(64)",
                                "STRING",
                                64L,
                                null,
                                null,
                                true,
                                "secret_function()",
                                null,
                                fieldComment,
                                Map.of()),
                        new MetadataSnapshot.Column(
                                "customer_name",
                                2,
                                "varchar(64)",
                                "STRING",
                                64L,
                                null,
                                null,
                                true,
                                null,
                                null,
                                fieldComment,
                                Map.of())),
                List.of(),
                List.of(),
                List.of(),
                List.of(new MetadataSnapshot.Dependency("hidden_salary", "VIEW")));
    }

    void sync(long source, MetadataSnapshot.DbObject... objects) throws Exception {
        when(connector.type()).thenReturn(DatabaseType.MYSQL);
        when(connector.read(any(), any())).thenReturn(new MetadataSnapshot(List.of(objects)));
        long task = sync.synchronize(source, 1),
                deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < deadline) {
            if (!sync.getDetail(task).status().equals("RUNNING")) {
                try (var ignored = locks.acquire(source)) {
                    assertThat(sync.getDetail(task).status()).isEqualTo("SUCCESS");
                    return;
                } catch (com.ifielsc.idict.common.BusinessException busy) {
                }
            }
            Thread.sleep(10);
        }
        throw new AssertionError("Sync did not complete");
    }

    long id(long source, String name) {
        return metadata.all(source).stream()
                .filter(o -> o.objectName().equals(name))
                .findFirst()
                .orElseThrow()
                .id();
    }

    long role() {
        return roles.create(
                new RoleRequest(
                        "R" + UUID.randomUUID().toString().replace("-", "").toUpperCase(),
                        "Fixture role",
                        true,
                        null),
                1);
    }

    long user(long... roleIds) {
        return users.create(
                new UserRequest(
                        "u" + UUID.randomUUID().toString().replace("-", ""),
                        PASSWORD,
                        true,
                        "en",
                        java.util.Arrays.stream(roleIds).mapToObj(Long::toString).toList(),
                        null),
                1);
    }

    long grant(long role, long source, String action, String effect, String key) {
        return grants.create(
                role,
                new GrantRequest(
                        action,
                        effect,
                        key == null ? "DATASOURCE" : "OBJECT",
                        Long.toString(source),
                        null,
                        key,
                        null),
                1);
    }

    long legacyGrant(long role, long source, String action, String effect) {
        long id = grant(role, source, "RESOURCE_READ", effect, null);
        jdbc.update("UPDATE ifd_grant SET action=? WHERE id=?", action, id);
        if (List.of("USER_MANAGE", "AUDIT_READ").contains(action))
            jdbc.update("UPDATE ifd_grant SET scope_type='GLOBAL',source_id=NULL WHERE id=?", id);
        return id;
    }

    NoteRequest note(String mode, String value, String revision) {
        return new NoteRequest(
                mode, value, "# Business note", "Daily", "2026-11-06 10:20:30", revision);
    }

    byte[] png() throws Exception {
        var out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(4, 3, BufferedImage.TYPE_INT_RGB), "png", out);
        return out.toByteArray();
    }

    record Login(MockHttpSession session, String csrf) {}

    @Test
    void sourceDraftTestsRequireGlobalOrMatchingSourceManagement() throws Exception {
        when(connector.type()).thenReturn(DatabaseType.MYSQL);
        long s = source(), other = source(), r = role(), u = user(r);
        var draft =
                new SourceRequest(
                        "Test draft",
                        true,
                        "MYSQL",
                        "127.0.0.1",
                        13362,
                        "fixture",
                        "fixture",
                        "reader",
                        "CLEAR",
                        null,
                        false,
                        "1");
        assertThatThrownBy(() -> sources.testDraft(null, draft, u)).hasMessage("FORBIDDEN");
        assertThatThrownBy(() -> sources.testDraft(s, draft, u)).hasMessage("FORBIDDEN");
        legacyGrant(r, s, "DATASOURCE_MANAGE", "ALLOW");
        assertThatThrownBy(() -> sources.testDraft(s, draft, u)).hasMessage("FORBIDDEN");
        sources.testDraft(s, draft, 1);
        assertThatThrownBy(() -> sources.testDraft(null, draft, u)).hasMessage("FORBIDDEN");
        assertThatThrownBy(() -> sources.testDraft(other, draft, u)).hasMessage("FORBIDDEN");
        var account = login(users.getDetail(u).loginName());
        String body = json.writeValueAsString(draft);
        assertThat(
                        mvc.perform(
                                        post("/api/datasources/test")
                                                .session(account.session())
                                                .header("X-Idict-CSRF", account.csrf())
                                                .contentType("application/json")
                                                .content(body))
                                .andReturn()
                                .getResponse()
                                .getStatus())
                .isEqualTo(403);
        assertThat(
                        mvc.perform(
                                        post("/api/datasources/" + s + "/test")
                                                .session(account.session())
                                                .header("X-Idict-CSRF", account.csrf())
                                                .contentType("application/json")
                                                .content(body))
                                .andReturn()
                                .getResponse()
                                .getStatus())
                .isEqualTo(403);
        legacyGrant(r, s, "DATASOURCE_MANAGE", "DENY");
        assertThatThrownBy(() -> sources.testDraft(s, draft, u)).hasMessage("FORBIDDEN");
    }

    @Test
    void newManagementIdentifiersRequireJsonStringsAndDescriptionsRejectInjection()
            throws Exception {
        long s = source();
        sync(s, object("alpha", "TABLE", "a", "a"));
        long id = id(s, "alpha");
        notes.update(1, id, null, note("OVERRIDE", "initial", null));
        long category = categories.create(1, s, new CategoryRequest(null, "Root", 0, null));
        var admin = login("administrator");
        assertThat(
                        mvc.perform(
                                        put("/api/catalog/objects/" + id + "/note")
                                                .session(admin.session())
                                                .header("X-Idict-CSRF", admin.csrf())
                                                .contentType("application/json")
                                                .content(
                                                        "{\"commentMode\":\"OVERRIDE\",\"commentOverride\":\"new\",\"description\":\"\",\"extensions\":{},\"revision\":1}"))
                                .andReturn()
                                .getResponse()
                                .getStatus())
                .isEqualTo(400);
        assertThat(
                        mvc.perform(
                                        post("/api/datasources/" + s + "/categories")
                                                .session(admin.session())
                                                .header("X-Idict-CSRF", admin.csrf())
                                                .contentType("application/json")
                                                .content(
                                                        "{\"parentId\":"
                                                                + category
                                                                + ",\"name\":\"child\",\"sortOrder\":0}"))
                                .andReturn()
                                .getResponse()
                                .getStatus())
                .isEqualTo(400);
        assertThat(
                        mvc.perform(
                                        post("/api/datasources/" + s + "/rules/apply")
                                                .session(admin.session())
                                                .header("X-Idict-CSRF", admin.csrf())
                                                .contentType("application/json")
                                                .content("{\"revision\":1}"))
                                .andReturn()
                                .getResponse()
                                .getStatus())
                .isEqualTo(400);
        for (String description :
                List.of(
                        "<script>alert(1)</script>",
                        "![x](https://example.invalid/x.png)",
                        "[x](javascript:alert(1))"))
            assertThatThrownBy(
                            () ->
                                    notes.update(
                                            1,
                                            id,
                                            null,
                                            new NoteRequest(
                                                    "INHERIT", null, description, null, null, "1")))
                    .hasMessage("INVALID_DESCRIPTION");
    }

    @Test
    void attachmentCleanupFailureIsExplicitAndResidualFileHasNoEntryPoint() throws Exception {
        long source = source();
        sync(source, object("alpha", "TABLE", "a", "a"));
        var image =
                attachments.create(
                        1,
                        id(source, "alpha"),
                        "fixture.png",
                        "image/png",
                        new ByteArrayInputStream(png()));
        org.mockito.Mockito.doThrow(
                        new com.ifielsc.idict.common.BusinessException(
                                com.ifielsc.idict.common.ErrorCode.ATTACHMENT_STORAGE_FAILED))
                .when(attachments)
                .cleanupExternal(source);
        assertThat(deletion.delete(source, 1, deletion.preview(source, 1).confirmationToken()))
                .isFalse();
        assertThat(Files.exists(RUNTIME.resolve("attachments/" + source))).isTrue();
        assertThatThrownBy(() -> attachments.download(1, Long.parseLong(image.id())))
                .hasMessage("NOT_FOUND");
    }

    @Test
    void concurrentNoteWritesDoNotOverwriteAndEditingNeedsReadPermission() throws Exception {
        long s = source();
        sync(s, object("alpha", "TABLE", "a", "a"));
        long id = id(s, "alpha");
        notes.update(1, id, null, note("OVERRIDE", "initial", null));
        try (var pool = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var start = new java.util.concurrent.CountDownLatch(1);
            java.util.concurrent.Callable<String> write =
                    () -> {
                        start.await();
                        try {
                            notes.update(
                                    1,
                                    id,
                                    null,
                                    note("OVERRIDE", Thread.currentThread().getName(), "1"));
                            return "OK";
                        } catch (com.ifielsc.idict.common.BusinessException ex) {
                            return ex.code().name();
                        }
                    };
            var a = pool.submit(write);
            var b = pool.submit(write);
            start.countDown();
            var results = List.of(a.get(10, TimeUnit.SECONDS), b.get(10, TimeUnit.SECONDS));
            assertThat(results.stream().filter("OK"::equals).count()).isEqualTo(1);
            assertThat(results)
                    .allMatch(value -> List.of("OK", "CONFLICT", "SOURCE_BUSY").contains(value));
        }
        long role = role(), user = user(role);
        legacyGrant(role, s, "ANNOTATION_EDIT", "ALLOW");
        assertThatThrownBy(() -> notes.update(user, id, null, note("OVERRIDE", "not allowed", "2")))
                .hasMessage("NOT_FOUND");
        assertThat(
                        permissions
                                .preview(
                                        user,
                                        "ANNOTATION_EDIT",
                                        permissions.target(metadata.find(id)))
                                .reason())
                .isEqualTo("SYSTEM_ADMIN_REQUIRED");
    }

    @Test
    void systemManagementRequiresAdministratorAndLegacyGrantsCannotElevateUsers() throws Exception {
        long s = source(), r = role(), u = user(r);
        for (String action : PermissionService.MANAGEMENT_ACTIONS) {
            assertThatThrownBy(() -> grant(r, s, action, "ALLOW", null)).hasMessage("BAD_REQUEST");
            legacyGrant(r, s, action, "ALLOW");
            assertThat(permissions.allowed(u, action, new PermissionService.Target(s, null, null)))
                    .isFalse();
            assertThat(permissions.allowed(1, action, new PermissionService.Target(s, null, null)))
                    .isTrue();
        }
        assertThat(permissions.managementActions(u)).isEmpty();
        assertThat(permissions.globalActions(u)).isEmpty();
        assertThat(permissions.managementActions(1)).containsExactly("SYSTEM_MANAGE");
        assertThat(catalog.sources(u)).isEmpty();
        assertThat(sources.queryPage(u, 1, 20, null).total()).isZero();
        var login = login(users.getDetail(u).loginName());
        for (String path :
                List.of(
                        "/api/admin/users",
                        "/api/admin/permissions/targets",
                        "/api/datasources/" + s))
            assertThat(
                            mvc.perform(get(path).session(login.session()))
                                    .andReturn()
                                    .getResponse()
                                    .getStatus())
                    .isEqualTo(403);
        assertThat(
                        mvc.perform(
                                        post("/api/admin/roles/" + r + "/grants/batch")
                                                .session(login.session())
                                                .header("X-Idict-CSRF", login.csrf())
                                                .contentType("application/json")
                                                .content(
                                                        json.writeValueAsString(
                                                                batch(
                                                                        s,
                                                                        List.of("RESOURCE_READ"),
                                                                        "ALLOW",
                                                                        null))))
                                .andReturn()
                                .getResponse()
                                .getStatus())
                .isEqualTo(403);
    }

    GrantBatchRequest batch(
            long source, List<String> actions, String effect, List<GrantVersion> originals) {
        return new GrantBatchRequest(
                actions, effect, "DATASOURCE", Long.toString(source), null, null, originals);
    }

    List<GrantVersion> versions(long role, String effect) {
        return grants.query(role, 1).stream()
                .filter(g -> g.effect().equals(effect))
                .map(g -> new GrantVersion(g.id(), g.revision()))
                .toList();
    }

    @Test
    void batchGrantsDeduplicateAndKeepExplicitDenyAndReadPrerequisites() throws Exception {
        long s = source(), r = role(), u = user(r);
        sync(s, object("alpha", "TABLE", "a", "a"));
        var target = permissions.target(metadata.find(id(s, "alpha")));
        var actions = List.of("RESOURCE_READ", "SAMPLE_READ", "QUERY_EXECUTE");
        grant(r, s, "QUERY_EXECUTE", "DENY", null);
        assertThat(grants.saveBatch(r, batch(s, actions, "ALLOW", null), false, 1).created())
                .isEqualTo(3);
        assertThat(grants.saveBatch(r, batch(s, actions, "ALLOW", null), false, 1).skipped())
                .isEqualTo(3);
        assertThat(grants.query(r, 1)).hasSize(4);
        assertThat(permissions.allowed(u, "SAMPLE_READ", target)).isTrue();
        assertThat(permissions.preview(u, "QUERY_EXECUTE", target).reason())
                .isEqualTo("EXPLICIT_DENY");
        assertThatThrownBy(
                        () ->
                                grants.saveBatch(
                                        r,
                                        batch(
                                                s,
                                                List.of("DDL_EXPORT", "SYSTEM_MANAGE"),
                                                "ALLOW",
                                                null),
                                        false,
                                        1))
                .hasMessage("BAD_REQUEST");
        assertThat(grants.query(r, 1)).hasSize(4);
        var originals = versions(r, "ALLOW");
        assertThat(
                        grants.saveBatch(
                                        r,
                                        batch(s, List.of("SAMPLE_READ"), "ALLOW", originals),
                                        true,
                                        1)
                                .removed())
                .isEqualTo(2);
        assertThat(permissions.preview(u, "SAMPLE_READ", target).reason())
                .isEqualTo("RESOURCE_READ_REQUIRED");
    }

    @Test
    void batchUpdatesAndRevocationRejectStaleIncompleteAndCrossTargetGroups() {
        long s = source(), other = source(), r = role();
        grants.saveBatch(
                r, batch(s, List.of("RESOURCE_READ", "SAMPLE_READ"), "ALLOW", null), false, 1);
        var originals = versions(r, "ALLOW");
        grant(r, s, "DDL_EXPORT", "ALLOW", null);
        assertThatThrownBy(
                        () ->
                                grants.saveBatch(
                                        r,
                                        batch(s, List.of("QUERY_EXECUTE"), "ALLOW", originals),
                                        true,
                                        1))
                .hasMessage("CONFLICT");
        assertThatThrownBy(() -> grants.deleteBatch(r, originals, 1)).hasMessage("CONFLICT");
        var current = versions(r, "ALLOW");
        assertThatThrownBy(
                        () ->
                                grants.saveBatch(
                                        r,
                                        batch(other, List.of("QUERY_EXECUTE"), "ALLOW", current),
                                        true,
                                        1))
                .hasMessage("BAD_REQUEST");
        var stale = new java.util.ArrayList<>(current);
        stale.set(0, new GrantVersion(current.getFirst().id(), "999"));
        assertThatThrownBy(
                        () ->
                                grants.saveBatch(
                                        r,
                                        batch(s, List.of("QUERY_EXECUTE"), "DENY", stale),
                                        true,
                                        1))
                .hasMessage("CONFLICT");
        assertThat(grants.query(r, 1)).hasSize(3);
        var result =
                grants.saveBatch(
                        r,
                        batch(s, List.of("QUERY_EXECUTE", "DOCUMENT_EXPORT"), "DENY", current),
                        true,
                        1);
        assertThat(result.created()).isEqualTo(2);
        assertThat(result.removed()).isEqualTo(3);
        grants.deleteBatch(r, versions(r, "DENY"), 1);
        assertThat(grants.query(r, 1)).isEmpty();
    }

    @Test
    void batchSaveRollsBackAllRowsWhenAnInsertFails() {
        long s = source(), r = role();
        String trigger = "fail_grant_" + r;
        jdbc.execute(
                "CREATE TRIGGER "
                        + trigger
                        + " BEFORE INSERT ON ifd_grant WHEN NEW.role_id="
                        + r
                        + " AND NEW.action='QUERY_EXECUTE' BEGIN SELECT RAISE(ABORT,'fixture"
                        + " failure'); END");
        try {
            assertThatThrownBy(
                            () ->
                                    grants.saveBatch(
                                            r,
                                            batch(
                                                    s,
                                                    List.of("RESOURCE_READ", "QUERY_EXECUTE"),
                                                    "ALLOW",
                                                    null),
                                            false,
                                            1))
                    .isInstanceOf(RuntimeException.class);
            assertThat(grants.query(r, 1)).isEmpty();
        } finally {
            jdbc.execute("DROP TRIGGER " + trigger);
        }
    }

    Login login(String name) throws Exception {
        var initial = mvc.perform(get("/api/auth/session")).andReturn();
        var anon = (MockHttpSession) initial.getRequest().getSession();
        String token =
                json.readTree(initial.getResponse().getContentAsString())
                        .path("data")
                        .path("csrfToken")
                        .asText();
        var logged =
                mvc.perform(
                                post("/api/auth/login")
                                        .session(anon)
                                        .header("X-Idict-CSRF", token)
                                        .contentType("application/json")
                                        .content(
                                                json.writeValueAsString(
                                                        Map.of(
                                                                "loginName",
                                                                name,
                                                                "password",
                                                                PASSWORD))))
                        .andReturn();
        assertThat(logged.getResponse().getStatus()).isEqualTo(200);
        return new Login(
                (MockHttpSession) logged.getRequest().getSession(),
                json.readTree(logged.getResponse().getContentAsString())
                        .path("data")
                        .path("csrfToken")
                        .asText());
    }

    @Test
    void businessTimeIsBoundedPlainTextAndIndependentOfSystemTime() throws Exception {
        long s = source();
        sync(s, object("campus_building", "TABLE", "Building", "Campus"));
        long id = id(s, "campus_building");
        String revision = null;
        for (String value :
                List.of(
                        "截至昨日 / through yesterday",
                        "2026-11-06 10:20:30",
                        "x".repeat(128),
                        "   ")) {
            notes.update(1, id, null, new NoteRequest("INHERIT", null, "", "每日", value, revision));
            var detail = catalog.getDetail(1, id).note();
            assertThat(detail.businessUpdatedAt()).isEqualTo(value.isBlank() ? null : value);
            assertThat(detail.editedAt())
                    .matches("[0-9]{4}-[0-9]{2}-[0-9]{2} [0-9]{2}:[0-9]{2}:[0-9]{2}");
            revision = detail.revision();
        }
        String current = revision;
        for (String invalid :
                List.of("x".repeat(129), "line\nbreak", "tab\tvalue", "line\u2028break")) {
            assertThatThrownBy(
                            () ->
                                    notes.update(
                                            1,
                                            id,
                                            null,
                                            new NoteRequest(
                                                    "INHERIT", null, "", null, invalid, current)))
                    .hasMessage("BAD_REQUEST");
        }
    }

    @Test
    void annotationsSurviveChangesDisappearanceAndReappearanceWithEmptyOverride() throws Exception {
        long s = source();
        var a = object("alpha", "TABLE", "source remark", "source field");
        sync(s, a);
        long first = id(s, "alpha");
        String resource = catalog.getDetail(1, first).summary().resourceKey();
        assertThat(portal.resolve(1, s, resource).summary().id()).isEqualTo(Long.toString(first));
        assertThatThrownBy(() -> portal.resolve(1, s + 1000000, resource)).hasMessage("NOT_FOUND");
        assertThatThrownBy(() -> portal.resolve(1, s, "invalid")).hasMessage("BAD_REQUEST");
        notes.update(1, first, null, note("OVERRIDE", "", null));
        String key = catalog.getDetail(1, first).columnNotes().get("customer_code").columnKey();
        notes.update(
                1,
                first,
                key,
                new NoteRequest("OVERRIDE", "field manual", "Column note", null, null, null));
        sync(s, a);
        sync(s, object("alpha", "TABLE", "changed source", "changed field"));
        var detail = catalog.getDetail(1, first);
        assertThat(detail.note().effectiveComment()).isEmpty();
        assertThat(detail.note().businessUpdatedAt()).isEqualTo("2026-11-06 10:20:30");
        assertThat(detail.columnNotes().get("customer_code").effectiveComment())
                .isEqualTo("field manual");
        // Oracle returns null for persisted empty text: mode, rather than nullness, controls
        // inheritance.
        jdbc.update("UPDATE ifd_object_note SET comment_override=NULL WHERE source_id=?", s);
        assertThat(catalog.getDetail(1, first).note().effectiveComment()).isEmpty();
        assertThatThrownBy(() -> notes.update(1, first, null, note("INHERIT", null, "2")))
                .hasMessage("CONFLICT");
        sync(s);
        assertThatThrownBy(() -> catalog.getDetail(1, first)).hasMessage("NOT_FOUND");
        sync(s, a);
        long reappeared = id(s, "alpha");
        assertThat(portal.resolve(1, s, resource).summary().id())
                .isEqualTo(Long.toString(reappeared));
        assertThat(reappeared).isNotEqualTo(first);
        assertThat(catalog.getDetail(1, reappeared).note().effectiveComment()).isEmpty();
        sync(s, object("renamed", "TABLE", "new source", "new field"));
        assertThat(catalog.getDetail(1, id(s, "renamed")).note().commentMode())
                .isEqualTo("INHERIT");
        sync(s, a);
        notes.update(1, id(s, "alpha"), null, note("INHERIT", null, "1"));
        assertThat(catalog.getDetail(1, id(s, "alpha")).note().effectiveComment())
                .isEqualTo("source remark");
    }

    @Test
    void denyAcrossRolesPrecedesPagingCountsDefinitionsAndNewObjectInheritance() throws Exception {
        long s = source();
        sync(
                s,
                object("alpha", "TABLE", "customer", "hit"),
                object("salary", "TABLE", "customer", "hit"));
        long allow = role(), deny = role(), u = user(allow, deny);
        grant(allow, s, "RESOURCE_READ", "ALLOW", null);
        long salary = id(s, "salary");
        var key = metadata.find(salary).resourceKey();
        grant(deny, s, "RESOURCE_READ", "DENY", key);
        var page = catalog.queryPage(u, s, null, "customer", null, false, 1, 1);
        assertThat(page.total()).isEqualTo(1);
        assertThat(page.list()).extracting(o -> o.objectName()).containsExactly("alpha");
        assertThat(catalog.queryPage(u, s, null, "hit", null, false, 2, 1).list()).isEmpty();
        assertThatThrownBy(() -> catalog.getDetail(u, salary)).hasMessage("NOT_FOUND");
        var detail = catalog.getDetail(u, id(s, "alpha"));
        assertThat(detail.structure().definition()).isNull();
        assertThat(detail.structure().dependencies()).isEmpty();
        assertThat(json.writeValueAsString(detail))
                .doesNotContain("hidden_salary", "secret_function");
        grant(allow, s, "DDL_EXPORT", "ALLOW", null);
        assertThat(catalog.getDetail(u, id(s, "alpha")).structure().definition())
                .contains("hidden_salary");
        grant(allow, s, "QUERY_EXECUTE", "ALLOW", key);
        assertThat(
                        permissions
                                .preview(
                                        u,
                                        "QUERY_EXECUTE",
                                        permissions.target(metadata.find(salary)))
                                .reason())
                .isEqualTo("RESOURCE_READ_REQUIRED");
        sync(
                s,
                object("alpha", "TABLE", "customer", "hit"),
                object("salary", "TABLE", "customer", "hit"),
                object("new_table", "TABLE", "customer", "hit"));
        assertThat(catalog.queryPage(u, s, null, null, null, false, 1, 100).total()).isEqualTo(2);
        var role = roles.getDetail(allow);
        roles.update(allow, new RoleRequest(role.code(), role.name(), false, role.revision()), 1);
        assertThat(catalog.queryPage(u, s, null, null, null, false, 1, 100).total()).isZero();
    }

    @Test
    void schemaScopeUsesOpaqueCaseSensitiveIdentityAndSurvivesNewObjects() throws Exception {
        long s = source();
        sync(s, object("alpha", "TABLE", "a", "a"));
        long r = role(), u = user(r);
        String schema = permissions.target(metadata.find(id(s, "alpha"))).schemaKey();
        grants.create(
                r,
                new GrantRequest(
                        "RESOURCE_READ", "ALLOW", "SCHEMA", Long.toString(s), schema, null, null),
                1);
        sync(s, object("alpha", "TABLE", "a", "a"), object("beta", "TABLE", "b", "b"));
        assertThat(catalog.queryPage(u, s, null, null, null, false, 1, 10).total()).isEqualTo(2);
        assertThatThrownBy(
                        () ->
                                grants.create(
                                        r,
                                        new GrantRequest(
                                                "RESOURCE_READ",
                                                "ALLOW",
                                                "GLOBAL",
                                                null,
                                                null,
                                                null,
                                                null),
                                        1))
                .hasMessage("BAD_REQUEST");
        assertThatThrownBy(
                        () ->
                                grants.create(
                                        r,
                                        new GrantRequest(
                                                "USER_MANAGE",
                                                "ALLOW",
                                                "OBJECT",
                                                Long.toString(s),
                                                null,
                                                metadata.find(id(s, "alpha")).resourceKey(),
                                                null),
                                        1))
                .hasMessage("BAD_REQUEST");
    }

    @Test
    void effectiveRemarksAndFieldsSearchWithoutDuplicateOrHiddenCategoryCounts() throws Exception {
        long s = source();
        sync(
                s,
                object("alpha", "TABLE", "old remark", "needle"),
                object("hidden", "TABLE", "needle", "needle"));
        long id = id(s, "alpha");
        notes.update(1, id, null, note("OVERRIDE", "manual searchable", null));
        long r = role(), u = user(r);
        grant(r, s, "RESOURCE_READ", "ALLOW", metadata.find(id).resourceKey());
        assertThat(catalog.queryPage(u, s, null, "needle", null, false, 1, 10).total())
                .isEqualTo(1);
        assertThat(catalog.queryPage(u, s, null, "old remark", null, false, 1, 10).total())
                .isZero();
        assertThat(catalog.queryPage(u, s, null, "manual searchable", null, false, 1, 10).total())
                .isEqualTo(1);
        long parent = categories.create(1, s, new CategoryRequest(null, "Parent", 0, null)),
                child =
                        categories.create(
                                1, s, new CategoryRequest(Long.toString(parent), "Child", 0, null)),
                hidden =
                        categories.create(
                                1, s, new CategoryRequest(null, "Hidden category", 0, null));
        categories.assign(1, id, new AssignmentRequest(Long.toString(child), "MANUAL", null));
        categories.assign(
                1, id(s, "hidden"), new AssignmentRequest(Long.toString(hidden), "MANUAL", null));
        var tree = categories.query(u, s, false, null);
        assertThat(tree)
                .extracting(c -> c.name())
                .doesNotContain("Hidden category")
                .contains("Parent", "Child");
        assertThat(tree.stream().mapToLong(c -> c.objectCount()).sum()).isEqualTo(1);
        assertThat(catalog.sources(u))
                .allSatisfy(src -> assertThat(src.objectCount()).isEqualTo(1));
    }

    @Test
    void categoryDepthCyclesCrossSourceMovesAndEntireSubtreeAreValidated() {
        long s = source(), other = source();
        long a = categories.create(1, s, new CategoryRequest(null, "A", 0, null)),
                b = categories.create(1, s, new CategoryRequest("" + a, "B", 0, null)),
                c = categories.create(1, s, new CategoryRequest("" + b, "C", 0, null)),
                d = categories.create(1, s, new CategoryRequest("" + c, "D", 0, null));
        assertThatThrownBy(() -> categories.create(1, s, new CategoryRequest("" + d, "E", 0, null)))
                .hasMessage("CATEGORY_INVALID");
        assertThatThrownBy(
                        () -> categories.update(1, s, a, new CategoryRequest("" + d, "A", 0, "1")))
                .hasMessage("CATEGORY_INVALID");
        long foreign = categories.create(1, other, new CategoryRequest(null, "Foreign", 0, null));
        assertThatThrownBy(
                        () ->
                                categories.update(
                                        1, s, a, new CategoryRequest("" + foreign, "A", 0, "1")))
                .hasMessage("CATEGORY_INVALID");
        long x = categories.create(1, s, new CategoryRequest(null, "X", 0, null)),
                y = categories.create(1, s, new CategoryRequest("" + x, "Y", 0, null));
        assertThatThrownBy(
                        () -> categories.update(1, s, x, new CategoryRequest("" + c, "X", 0, "1")))
                .hasMessage("CATEGORY_INVALID");
        assertThatThrownBy(() -> categories.delete(1, s, x, "1")).hasMessage("CONFLICT");
        categories.delete(1, s, y, "1");
        categories.delete(1, s, x, "1");
    }

    @Test
    void categoryRulesMatchPrefixAndSuffixWithExcludeAll() throws Exception {
        long s = source();
        sync(
                s,
                object("tbnd_eval", "TABLE", "", "id"),
                object("TBND_FINAL_EVAL", "VIEW", "", "id"),
                object("tbnd_tmp_eval", "TABLE", "", "id"),
                object("tbnd_tmp_reval", "TABLE", "", "id"),
                object("tbnd_quote", "TABLE", "", "id"),
                object("other_eval", "TABLE", "", "id"));
        long category = categories.create(1, s, new CategoryRequest(null, "Valuation", 0, null));
        var include =
                new RuleCondition(
                        List.of(
                                new RuleCondition(null, null, null, "NAME", "STARTS_WITH", "tbnd"),
                                new RuleCondition(null, null, null, "NAME", "ENDS_WITH", "eval")),
                        null,
                        null,
                        null,
                        null,
                        null);
        var exclude =
                new RuleCondition(
                        List.of(
                                new RuleCondition(
                                        null, null, null, "NAME", "STARTS_WITH", "tbnd_tmp"),
                                new RuleCondition(null, null, null, "NAME", "ENDS_WITH", "_eval")),
                        null,
                        null,
                        null,
                        null,
                        null);
        var condition =
                new RuleCondition(
                        List.of(include, new RuleCondition(null, null, exclude, null, null, null)),
                        null,
                        null,
                        null,
                        null,
                        null);
        rules.create(1, s, new RuleRequest("Valuation", 5, true, condition, "" + category, null));
        var plan = rules.preview(1, s);
        assertThat(
                        plan.matches().stream()
                                .filter(m -> m.ruleId() != null)
                                .map(m -> m.objectName())
                                .toList())
                .containsExactlyInAnyOrder("tbnd_eval", "TBND_FINAL_EVAL", "tbnd_tmp_reval");
        rules.apply(1, s, plan.revision());
        assertThat(rules.preview(1, s).matches())
                .allMatch(m -> java.util.Objects.equals(m.categoryId(), m.previousCategoryId()));
    }

    @Test
    void categoryRuleValidationIdentifiesMissingFormFieldsWithoutSaving() {
        long s = source();
        long category = categories.create(1, s, new CategoryRequest(null, "Bonds", 0, null));
        var condition = new RuleCondition(null, null, null, "NAME", "STARTS_WITH", "tbnd");
        assertThatThrownBy(
                        () ->
                                rules.create(
                                        1,
                                        s,
                                        new RuleRequest(
                                                " ", 10, true, condition, "" + category, null)))
                .hasMessage("RULE_NAME_REQUIRED");
        assertThatThrownBy(
                        () ->
                                rules.create(
                                        1,
                                        s,
                                        new RuleRequest("Bonds", 10, true, condition, null, null)))
                .hasMessage("RULE_CATEGORY_REQUIRED");
        assertThatThrownBy(
                        () ->
                                rules.create(
                                        1,
                                        s,
                                        new RuleRequest(
                                                "Bonds", -1, true, condition, "" + category, null)))
                .hasMessage("RULE_SETTINGS_INVALID");
        assertThatThrownBy(
                        () ->
                                rules.create(
                                        1,
                                        s,
                                        new RuleRequest(
                                                "Bonds",
                                                10,
                                                true,
                                                new RuleCondition(
                                                        null,
                                                        null,
                                                        null,
                                                        "NAME",
                                                        "STARTS_WITH",
                                                        "  "),
                                                "" + category,
                                                null)))
                .hasMessage("RULE_INVALID");
        assertThat(rules.query(1, s)).isEmpty();
    }

    @Test
    void rulesSharePreviewAndApplyWithStablePriorityAndManualOverrides() throws Exception {
        long s = source();
        sync(
                s,
                object("alpha", "TABLE", "Business", "field"),
                object("beta", "VIEW", "Business", "field"));
        long a = categories.create(1, s, new CategoryRequest(null, "First", 0, null)),
                b = categories.create(1, s, new CategoryRequest(null, "Second", 1, null));
        var condition =
                new RuleCondition(
                        List.of(
                                new RuleCondition(
                                        null, null, null, "COMMENT", "CONTAINS", "business"),
                                new RuleCondition(
                                        null,
                                        null,
                                        new RuleCondition(
                                                null, null, null, "NAME", "EQUALS", "never"),
                                        null,
                                        null,
                                        null)),
                        null,
                        null,
                        null,
                        null,
                        null);
        long first =
                rules.create(1, s, new RuleRequest("first", 10, true, condition, "" + a, null));
        rules.create(
                1,
                s,
                new RuleRequest(
                        "second",
                        10,
                        true,
                        new RuleCondition(null, null, null, "COLUMN_NAME", "CONTAINS", "customer"),
                        "" + b,
                        null));
        categories.assign(1, id(s, "beta"), new AssignmentRequest("" + b, "MANUAL", null));
        var preview = rules.preview(1, s);
        assertThat(preview.matches().getFirst().ruleId()).isEqualTo("" + first);
        assertThat(preview.matches().getFirst().previousCategoryId()).isNull();
        assertThat(preview.matches().getLast().previousCategoryId()).isEqualTo("" + b);
        assertThat(catalog.getDetail(1, id(s, "alpha")).category().categoryId()).isNull();
        assertThat(rules.apply(1, s, preview.revision())).isEqualTo(preview);
        assertThat(catalog.getDetail(1, id(s, "alpha")).category().categoryId()).isEqualTo("" + a);
        assertThat(catalog.getDetail(1, id(s, "beta")).category().origin()).isEqualTo("MANUAL");
        assertThatThrownBy(() -> rules.apply(1, s, preview.revision())).hasMessage("CONFLICT");
        var r = rules.query(1, s).getFirst();
        rules.update(
                1,
                s,
                first,
                new RuleRequest(
                        r.name(),
                        0,
                        true,
                        new RuleCondition(null, null, null, "NAME", "EQUALS", "absent"),
                        "" + a,
                        r.revision()));
        for (var rule : rules.query(1, s))
            rules.delete(1, s, Long.parseLong(rule.id()), rule.revision());
        var empty = rules.preview(1, s);
        assertThat(empty.matches().getFirst().previousCategoryId()).isEqualTo("" + a);
        assertThat(empty.matches().getFirst().categoryId()).isNull();
        rules.apply(1, s, empty.revision());
        assertThat(catalog.getDetail(1, id(s, "alpha")).category().categoryId()).isNull();
        assertThat(catalog.getDetail(1, id(s, "beta")).category().categoryId()).isEqualTo("" + b);
        assertThatThrownBy(
                        () ->
                                rules.create(
                                        1,
                                        s,
                                        new RuleRequest(
                                                "invalid",
                                                1,
                                                true,
                                                new RuleCondition(
                                                        List.of(), null, null, null, null, null),
                                                "" + a,
                                                null)))
                .hasMessage("RULE_INVALID");
    }

    @Test
    void attachmentValidationOwnershipRevocationAndDeletionCleanup() throws Exception {
        long s = source();
        sync(s, object("alpha", "TABLE", "a", "a"), object("beta", "TABLE", "b", "b"));
        long object = id(s, "alpha");
        byte[] png = png();
        var attachment =
                attachments.create(
                        1, object, "figure.png", "image/png", new ByteArrayInputStream(png));
        long aid = Long.parseLong(attachment.id());
        assertThat(attachments.download(1, aid).bytes()).isNotEmpty();
        assertThatThrownBy(
                        () ->
                                attachments.create(
                                        1,
                                        object,
                                        "../escape.png",
                                        "image/png",
                                        new ByteArrayInputStream(png)))
                .hasMessage("INVALID_ATTACHMENT");
        assertThatThrownBy(
                        () ->
                                attachments.create(
                                        1,
                                        object,
                                        "fake.jpg",
                                        "image/jpeg",
                                        new ByteArrayInputStream(png)))
                .hasMessage("INVALID_ATTACHMENT");
        assertThatThrownBy(
                        () ->
                                attachments.create(
                                        1,
                                        object,
                                        "fake.png",
                                        "image/png",
                                        new ByteArrayInputStream("<script/>".getBytes())))
                .hasMessage("INVALID_ATTACHMENT");
        assertThatThrownBy(
                        () ->
                                attachments.create(
                                        1,
                                        object,
                                        "big.png",
                                        "image/png",
                                        new ByteArrayInputStream(
                                                new byte[AttachmentService.MAX_BYTES + 1])))
                .hasMessage("INVALID_ATTACHMENT");
        assertThatThrownBy(
                        () ->
                                notes.update(
                                        1,
                                        id(s, "beta"),
                                        null,
                                        new NoteRequest(
                                                "INHERIT",
                                                null,
                                                "![foreign](attachment:" + aid + ")",
                                                null,
                                                null,
                                                null)))
                .hasMessage("INVALID_DESCRIPTION");
        notes.update(
                1,
                object,
                null,
                new NoteRequest(
                        "INHERIT", null, "![owned](attachment:" + aid + ")", null, null, null));
        long r = role(), u = user(r);
        long g = grant(r, s, "RESOURCE_READ", "ALLOW", metadata.find(object).resourceKey());
        assertThat(attachments.download(u, aid).bytes()).isNotEmpty();
        grants.delete(r, g, "1", 1);
        assertThatThrownBy(() -> attachments.download(u, aid)).hasMessage("NOT_FOUND");
        var preview = deletion.preview(s, 1);
        notes.update(1, object, null, note("OVERRIDE", "changed", "1"));
        assertThatThrownBy(() -> deletion.delete(s, 1, preview.confirmationToken()))
                .hasMessage("CONFLICT");
        assertThat(deletion.delete(s, 1, deletion.preview(s, 1).confirmationToken())).isTrue();
        assertThat(Files.exists(RUNTIME.resolve("attachments/" + s))).isFalse();
        assertThatThrownBy(() -> attachments.download(1, aid)).hasMessage("NOT_FOUND");
        assertThat(knowledge.noteCount(s)).isZero();
    }

    @Test
    void catalogExposesEnabledStateForDisabledSourceWithoutHidingCurrentMetadata()
            throws Exception {
        long s = source();
        sync(s, object("alpha", "TABLE", "a", "a"));
        long r = role(), u = user(r);
        grant(r, s, "RESOURCE_READ", "ALLOW", null);
        var before =
                catalog.sources(u).stream()
                        .filter(v -> v.id().equals("" + s))
                        .findFirst()
                        .orElseThrow();
        assertThat(before.enabled()).isTrue();
        jdbc.update("UPDATE ifd_datasource SET enabled=0 WHERE id=?", s);
        var after =
                catalog.sources(u).stream()
                        .filter(v -> v.id().equals("" + s))
                        .findFirst()
                        .orElseThrow();
        assertThat(after.enabled()).isFalse();
        assertThat(after.objectCount()).isEqualTo(before.objectCount()).isEqualTo(1);
    }

    @Test
    void apiUsesSafeDtosAndRevokesAllReadPathsAndChecksCsrf() throws Exception {
        long s = source();
        sync(s, object("alpha", "TABLE", "a", "a"));
        long object = id(s, "alpha");
        var image =
                attachments.create(
                        1, object, "figure.png", "image/png", new ByteArrayInputStream(png()));
        long r = role(), u = user(r);
        grant(r, s, "RESOURCE_READ", "ALLOW", null);
        var login = login(users.getDetail(u).loginName());
        String body =
                mvc.perform(get("/api/catalog/sources").session(login.session()))
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        assertThat(body).doesNotContain("username", "host", "credential", "13362", "reader");
        assertThat(
                        mvc.perform(get("/api/datasources/" + s).session(login.session()))
                                .andReturn()
                                .getResponse()
                                .getStatus())
                .isEqualTo(403);
        assertThat(
                        mvc.perform(get("/api/catalog/objects/" + object).session(login.session()))
                                .andReturn()
                                .getResponse()
                                .getStatus())
                .isEqualTo(200);
        assertThat(
                        mvc.perform(
                                        put("/api/catalog/objects/" + object + "/note")
                                                .session(login.session())
                                                .contentType("application/json")
                                                .content(
                                                        json.writeValueAsString(
                                                                note("OVERRIDE", "attempt", null))))
                                .andReturn()
                                .getResponse()
                                .getStatus())
                .isEqualTo(403);
        assertThat(
                        mvc.perform(
                                        put("/api/catalog/objects/" + object + "/note")
                                                .session(login.session())
                                                .header("X-Idict-CSRF", login.csrf())
                                                .contentType("application/json")
                                                .content(
                                                        json.writeValueAsString(
                                                                note("OVERRIDE", "attempt", null))))
                                .andReturn()
                                .getResponse()
                                .getStatus())
                .isEqualTo(404);
        String before = permissions.version(u);
        var role = roles.getDetail(r);
        roles.update(r, new RoleRequest(role.code(), role.name(), false, role.revision()), 1);
        assertThat(permissions.version(u)).isNotEqualTo(before);
        assertThat(
                        mvc.perform(get("/api/catalog/objects/" + object).session(login.session()))
                                .andReturn()
                                .getResponse()
                                .getStatus())
                .isEqualTo(404);
        assertThat(
                        mvc.perform(get("/api/attachments/" + image.id()).session(login.session()))
                                .andReturn()
                                .getResponse()
                                .getStatus())
                .isEqualTo(404);
        assertThat(
                        mvc.perform(get("/api/catalog/search").session(login.session()))
                                .andReturn()
                                .getResponse()
                                .getContentAsString())
                .contains("\"total\":0");
        assertThat(
                        mvc.perform(
                                        get("/api/datasources/" + s + "/tasks")
                                                .session(login.session()))
                                .andReturn()
                                .getResponse()
                                .getStatus())
                .isEqualTo(403);
    }

    @Test
    void sourceDeletionRemovesLogicalDataAndGrantsButPreservesOtherSourcesAndUsers()
            throws Exception {
        long s = source(), other = source();
        sync(s, object("alpha", "TABLE", "a", "a"));
        sync(other, object("other", "TABLE", "b", "b"));
        long r = role(), u = user(r);
        grant(r, s, "RESOURCE_READ", "ALLOW", null);
        grant(r, other, "RESOURCE_READ", "ALLOW", null);
        notes.update(1, id(s, "alpha"), null, note("OVERRIDE", "keep only until deletion", null));
        long c = categories.create(1, s, new CategoryRequest(null, "Category", 0, null));
        rules.create(
                1,
                s,
                new RuleRequest(
                        "rule",
                        1,
                        true,
                        new RuleCondition(null, null, null, "NAME", "CONTAINS", "a"),
                        "" + c,
                        null));
        categories.assign(1, id(s, "alpha"), new AssignmentRequest("" + c, "MANUAL", null));
        var preview = deletion.preview(s, 1);
        assertThat(preview.counts().get("grants")).isEqualTo(1);
        assertThat(deletion.delete(s, 1, preview.confirmationToken())).isTrue();
        assertThat(grants.query(r, 1)).hasSize(1);
        assertThat(users.getDetail(u)).isNotNull();
        assertThat(knowledge.ruleCount(s)).isZero();
        assertThat(knowledge.categoryCount(s)).isZero();
        assertThat(knowledge.assignmentCount(s)).isZero();
        long rebuilt = source();
        sync(rebuilt, object("alpha", "TABLE", "source", "source"));
        assertThat(catalog.queryPage(u, rebuilt, null, null, null, false, 1, 10).total()).isZero();
        assertThat(catalog.getDetail(1, id(rebuilt, "alpha")).note().revision()).isNull();
    }

    @Autowired com.ifielsc.idict.core.knowledge.CommentPolicyService commentPolicies;

    @Test
    void directoryCountsCoverAllPagesAndRespectSourceCategoryAndDeniedObjects() throws Exception {
        long source = source(), other = source();
        var objects = new java.util.ArrayList<MetadataSnapshot.DbObject>();
        for (int index = 0; index < 32; index++)
            objects.add(
                    object(
                            "table_" + String.format("%02d", index),
                            "TABLE",
                            "table",
                            index == 31 ? "needle" : "ordinary"));
        objects.add(object("visible_view", "VIEW", "view", "ordinary"));
        objects.add(object("denied_view", "VIEW", "view", "ordinary"));
        sync(source, objects.toArray(MetadataSnapshot.DbObject[]::new));
        sync(other, object("other_table", "TABLE", "table", "needle"));
        long role = role(), user = user(role);
        grant(role, source, "RESOURCE_READ", "ALLOW", null);
        grant(
                role,
                source,
                "RESOURCE_READ",
                "DENY",
                metadata.find(id(source, "table_00")).resourceKey());
        grant(
                role,
                source,
                "RESOURCE_READ",
                "DENY",
                metadata.find(id(source, "denied_view")).resourceKey());

        assertThat(catalog.kindCounts(user, source, null, null, false))
                .containsExactly(
                        new com.ifielsc.idict.contract.catalog.ObjectKindCount("TABLE", 31),
                        new com.ifielsc.idict.contract.catalog.ObjectKindCount("VIEW", 1));
        var first = catalog.queryPage(user, source, "TABLE", null, null, false, 1, 30);
        var second = catalog.queryPage(user, source, "TABLE", null, null, false, 2, 30);
        assertThat(first.list()).hasSize(30);
        assertThat(second.list()).hasSize(1);
        assertThat(first.total()).isEqualTo(31);
        assertThat(second.list().getFirst().id())
                .isNotIn(first.list().stream().map(o -> o.id()).toList());
        assertThat(catalog.kindCounts(user, other, null, null, false)).isEmpty();
        assertThat(catalog.kindCounts(user, source, "needle", null, false))
                .containsExactly(
                        new com.ifielsc.idict.contract.catalog.ObjectKindCount("TABLE", 1));

        long category = categories.create(1, source, new CategoryRequest(null, "Grouped", 0, null));
        categories.assign(
                1, id(source, "table_31"), new AssignmentRequest("" + category, "MANUAL", null));
        assertThat(catalog.kindCounts(user, source, null, category, false))
                .containsExactly(
                        new com.ifielsc.idict.contract.catalog.ObjectKindCount("TABLE", 1));
        assertThat(catalog.kindCounts(user, source, "needle", null, true)).isEmpty();
        var login = login(users.getDetail(user).loginName());
        String body =
                mvc.perform(
                                get("/api/catalog/kinds")
                                        .param("sourceId", "" + source)
                                        .session(login.session()))
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        assertThat(body)
                .contains("\"objectType\":\"TABLE\",\"objectCount\":31")
                .doesNotContain("table_00", "denied_view", "credential", "username");
        var currentRole = roles.getDetail(role);
        roles.update(
                role,
                new RoleRequest(
                        currentRole.code(), currentRole.name(), false, currentRole.revision()),
                1);
        assertThat(catalog.kindCounts(user, source, null, null, false)).isEmpty();
    }

    @Test
    void searchUsesEffectivePairsAndFiltersBeforeCounting() throws Exception {
        long source = source();
        sync(
                source,
                object("alpha", "TABLE", "表", "币种，USD;CNY;CAD"),
                object("beta", "TABLE", "表", "金额，100%_!"));
        commentPolicies.update(
                1,
                source,
                new com.ifielsc.idict.contract.knowledge.CommentPolicyRequest(
                        "SPLIT", "，|,", null));
        assertThat(catalog.queryPage(1, source, null, "USD;CNY", null, false, 1, 1).total())
                .isEqualTo(1);
        assertThat(catalog.queryPage(1, source, null, "币种，USD", null, false, 1, 1).total())
                .isZero();
        assertThat(catalog.queryPage(1, source, null, "%_!", null, false, 1, 1).total())
                .isEqualTo(1);
        long object = id(source, "alpha");
        var detail = catalog.getDetail(1, object);
        for (var note : detail.columnNotes().values())
            notes.update(
                    1,
                    object,
                    note.columnKey(),
                    new NoteRequest("OVERRIDE", null, "", null, null, null, "结算货币", "JPY;EUR"));
        assertThat(catalog.queryPage(1, source, null, "结算货币", null, false, 1, 1).total())
                .isEqualTo(1);
        assertThat(catalog.queryPage(1, source, null, "JPY", null, false, 1, 1).total())
                .isEqualTo(1);
        assertThat(catalog.queryPage(1, source, null, "USD", null, false, 1, 1).total()).isZero();
        assertThat(catalog.kindCounts(1, source, "USD", null, false)).isEmpty();
        assertThat(catalog.kindCounts(1, source, "JPY", null, false))
                .containsExactly(
                        new com.ifielsc.idict.contract.catalog.ObjectKindCount("TABLE", 1));
        long role = role(), user = user(role);
        grant(
                role,
                source,
                "RESOURCE_READ",
                "ALLOW",
                metadata.find(id(source, "beta")).resourceKey());
        assertThat(catalog.queryPage(user, source, null, "JPY", null, false, 1, 1).total())
                .isZero();
        assertThat(catalog.queryPage(user, source, null, "100", null, false, 1, 1).list())
                .hasSize(1);
        commentPolicies.update(
                1,
                source,
                new com.ifielsc.idict.contract.knowledge.CommentPolicyRequest("NONE", "", "1"));
        assertThat(catalog.queryPage(1, source, null, "金额，100", null, false, 1, 1).total())
                .isEqualTo(1);
    }

    @Test
    void portalSearchScopesRemarksAndPermissionFilteringBeforePagination() throws Exception {
        long s = source();
        sync(
                s,
                object("alpha", "TABLE", "表备注", "币种，USD;CNY"),
                object("beta", "VIEW", "视图备注", "币种，USD;EUR"),
                object("hidden", "TABLE", "表备注", "币种，USD"),
                object("routine", "PROCEDURE", "表备注", "币种，USD"));
        commentPolicies.update(
                1,
                s,
                new com.ifielsc.idict.contract.knowledge.CommentPolicyRequest(
                        "SPLIT", "，|,", null));
        notes.update(
                1,
                id(s, "hidden"),
                null,
                new NoteRequest("INHERIT", null, "", null, null, null, null, null, false));
        long r = role(), u = user(r);
        grant(r, s, "RESOURCE_READ", "ALLOW", null);
        assertThat(portal.search(u, s, "USD", "FIELD", null, false, 1, 1).total()).isEqualTo(2);
        assertThat(portal.search(u, s, "USD", "FIELD", null, false, 2, 1).list())
                .extracting(o -> o.summary().objectName())
                .containsExactly("beta");
        assertThat(portal.search(u, s, "币种", "FIELD", null, false, 1, 20).total()).isEqualTo(2);
        assertThat(portal.search(u, s, "币种，USD", "FIELD", null, false, 1, 20).total()).isZero();
        assertThat(portal.search(u, s, "USD", "OBJECT", null, false, 1, 20).total()).isZero();
        assertThat(portal.search(u, s, "表备注", "OBJECT", null, false, 1, 20).total()).isEqualTo(1);
        assertThat(portal.search(u, s, "表备注", "FIELD", null, false, 1, 20).total()).isZero();
        assertThat(portal.search(1, s, null, "ALL", null, false, 1, 20).total()).isEqualTo(2);
        assertThatThrownBy(() -> portal.detail(1, id(s, "hidden"))).hasMessage("NOT_FOUND");
        assertThatThrownBy(() -> portal.resolve(1, s, metadata.find(id(s, "hidden")).resourceKey()))
                .hasMessage("NOT_FOUND");
        assertThatThrownBy(() -> portal.detail(1, id(s, "routine"))).hasMessage("NOT_FOUND");
        var account = login(users.getDetail(u).loginName());
        var response =
                mvc.perform(
                                get("/api/catalog/portal/search")
                                        .session(account.session())
                                        .param("sourceId", Long.toString(s))
                                        .param("target", "FIELD")
                                        .param("keywords", "USD"))
                        .andReturn()
                        .getResponse();
        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(response.getContentAsString())
                .doesNotContain(
                        "\"objectName\":\"hidden\"",
                        "\"objectName\":\"routine\"",
                        "definitionText",
                        "credential");
        grant(r, s, "RESOURCE_READ", "DENY", metadata.find(id(s, "beta")).resourceKey());
        assertThat(portal.search(u, null, "USD", "ALL", null, false, 1, 1).total()).isEqualTo(1);
        assertThat(portal.sources(u))
                .singleElement()
                .satisfies(v -> assertThat(v.objectCount()).isEqualTo(1));
        assertThat(portal.detail(u, id(s, "alpha")).structure().indexes()).isEmpty();
        assertThat(
                        portal.resolve(u, s, metadata.find(id(s, "alpha")).resourceKey())
                                .structure()
                                .indexes())
                .isEmpty();
        assertThatThrownBy(() -> portal.resolve(u, s, metadata.find(id(s, "beta")).resourceKey()))
                .isInstanceOf(com.ifielsc.idict.common.BusinessException.class);
        assertThatThrownBy(() -> portal.search(u, s, "USD", "INVALID", null, false, 1, 20))
                .hasMessage("BAD_REQUEST");
    }

    @Test
    void portalHierarchyCountsDirectObjectsOtherAndOnlyVisibleAncestors() throws Exception {
        long s = source();
        sync(
                s,
                object("parent_table", "TABLE", "Parent", "field"),
                object("child_view", "VIEW", "Child", "field"),
                object("orphan", "TABLE", "Other", "field"),
                object("denied", "TABLE", "Denied", "field"));
        long parent = categories.create(1, s, new CategoryRequest(null, "Parent", 0, null));
        long child =
                categories.create(
                        1, s, new CategoryRequest(Long.toString(parent), "Child", 0, null));
        long secret = categories.create(1, s, new CategoryRequest(null, "Secret", 0, null));
        categories.assign(
                1,
                id(s, "parent_table"),
                new AssignmentRequest(Long.toString(parent), "MANUAL", null));
        categories.assign(
                1,
                id(s, "child_view"),
                new AssignmentRequest(Long.toString(child), "MANUAL", null));
        categories.assign(
                1, id(s, "denied"), new AssignmentRequest(Long.toString(secret), "MANUAL", null));
        long r = role(), u = user(r);
        grant(r, s, "RESOURCE_READ", "ALLOW", null);
        grant(r, s, "RESOURCE_READ", "DENY", metadata.find(id(s, "denied")).resourceKey());
        assertThat(portal.categories(u, s))
                .hasSize(3)
                .allSatisfy(c -> assertThat(c.objectCount()).isEqualTo(1));
        assertThat(portal.categories(u, s)).extracting(c -> c.name()).doesNotContain("Secret");
        assertThat(portal.search(u, s, null, "ALL", parent, false, 1, 20).list())
                .extracting(o -> o.summary().objectName())
                .containsExactly("parent_table");
        assertThat(portal.search(u, s, null, "ALL", child, false, 1, 20).list())
                .singleElement()
                .satisfies(o -> assertThat(o.categoryPath()).containsExactly("Parent", "Child"));
        assertThat(portal.search(u, s, null, "ALL", null, true, 1, 20).list())
                .extracting(o -> o.summary().objectName())
                .containsExactly("orphan");
        long isolated = source();
        sync(isolated, object("all_flat", "TABLE", "Flat", "field"));
        grant(r, isolated, "RESOURCE_READ", "ALLOW", null);
        assertThat(portal.categories(u, isolated))
                .singleElement()
                .satisfies(
                        c -> {
                            assertThat(c.id()).isNull();
                            assertThat(c.objectCount()).isEqualTo(1);
                        });
    }

    @Test
    void portalSubtreeIncludesThreeLevelsBeforePaginationWithoutLeakingHiddenOrDeniedObjects()
            throws Exception {
        long s = source();
        sync(
                s,
                object("a_building", "TABLE", "Building", "capacity"),
                object("b_room", "TABLE", "Room", "capacity"),
                object("c_room_view", "VIEW", "Room overview", "capacity"),
                object("denied", "TABLE", "Denied", "capacity"),
                object("hidden", "TABLE", "Hidden", "capacity"),
                object("orphan", "TABLE", "Other", "capacity"));
        long parent = categories.create(1, s, new CategoryRequest(null, "Campus", 0, null));
        long child =
                categories.create(
                        1, s, new CategoryRequest(Long.toString(parent), "Spaces", 0, null));
        long leaf =
                categories.create(
                        1, s, new CategoryRequest(Long.toString(child), "Rooms", 0, null));
        categories.assign(
                1,
                id(s, "a_building"),
                new AssignmentRequest(Long.toString(parent), "MANUAL", null));
        for (String name : List.of("b_room", "c_room_view", "denied", "hidden"))
            categories.assign(
                    1, id(s, name), new AssignmentRequest(Long.toString(leaf), "MANUAL", null));
        notes.update(
                1,
                id(s, "hidden"),
                null,
                new NoteRequest("INHERIT", null, "", null, null, null, null, null, false));
        long r = role(), u = user(r);
        grant(r, s, "RESOURCE_READ", "ALLOW", null);
        grant(r, s, "RESOURCE_READ", "DENY", metadata.find(id(s, "denied")).resourceKey());
        assertThat(portal.search(u, s, null, "ALL", parent, false, true, 1, 1).total())
                .isEqualTo(3);
        assertThat(portal.search(u, s, null, "ALL", parent, false, true, 2, 1).list())
                .extracting(o -> o.summary().objectName())
                .containsExactly("b_room");
        assertThat(portal.search(u, s, null, "ALL", child, false, true, 1, 20).list())
                .extracting(o -> o.summary().objectName())
                .containsExactly("b_room", "c_room_view");
        assertThat(portal.search(u, s, "capacity", "FIELD", parent, false, true, 1, 1).total())
                .isEqualTo(3);
        assertThat(portal.search(u, s, "Room", "OBJECT", parent, false, true, 1, 20).total())
                .isEqualTo(2);
        assertThat(portal.search(u, s, null, "ALL", leaf, false, true, 1, 20).list())
                .allSatisfy(
                        o ->
                                assertThat(o.categoryPath())
                                        .containsExactly("Campus", "Spaces", "Rooms"));
        // Directory expansion remains direct, even for an empty intermediate category.
        assertThat(portal.search(u, s, null, "ALL", parent, false, 1, 20).list())
                .extracting(o -> o.summary().objectName())
                .containsExactly("a_building");
        assertThat(portal.search(u, s, null, "ALL", child, false, 1, 20).total()).isZero();
        assertThat(portal.search(u, s, null, "ALL", null, true, true, 1, 20).list())
                .extracting(o -> o.summary().objectName())
                .containsExactly("orphan");
        assertThat(portal.search(u, s, null, "ALL", Long.MAX_VALUE, false, true, 1, 20).total())
                .isZero();
        long another = source();
        assertThat(portal.search(u, another, null, "ALL", parent, false, true, 1, 20).total())
                .isZero();
        assertThatThrownBy(() -> portal.search(u, null, null, "ALL", parent, false, true, 1, 20))
                .hasMessage("BAD_REQUEST");
        var account = login(users.getDetail(u).loginName());
        var response =
                mvc.perform(
                                get("/api/catalog/portal/search")
                                        .session(account.session())
                                        .param("sourceId", Long.toString(s))
                                        .param("categoryId", Long.toString(child))
                                        .param("includeDescendants", "true"))
                        .andReturn()
                        .getResponse();
        assertThat(response.getStatus()).isEqualTo(200);
        var data = json.readTree(response.getContentAsString()).get("data");
        assertThat(data.get("total").asInt()).isEqualTo(2);
        assertThat(data.get("list").get(0).get("summary").get("objectName").asText())
                .isEqualTo("b_room");
    }

    @Test
    void splitCommentsPreserveManualPairsAcrossSynchronizationAndPolicyChanges() throws Exception {
        long source = source();
        sync(source, object("split_demo", "TABLE", "表备注", "币种，USD;CNY;CAD"));
        long object = id(source, "split_demo");
        assertThat(catalog.getDetail(1, object).columnNotes().get("customer_code").fieldLabel())
                .isEqualTo("币种，USD;CNY;CAD");
        commentPolicies.update(
                1,
                source,
                new com.ifielsc.idict.contract.knowledge.CommentPolicyRequest(
                        "SPLIT", "，|,", null));
        var first = catalog.getDetail(1, object).columnNotes().get("customer_code");
        assertThat(first.fieldLabel()).isEqualTo("币种");
        assertThat(first.fieldRemark()).isEqualTo("USD;CNY;CAD");
        notes.update(
                1,
                object,
                first.columnKey(),
                new NoteRequest(
                        "OVERRIDE", null, "long description", null, null, null, "支付币种", ""));
        var saved = catalog.getDetail(1, object).columnNotes().get("customer_code");
        assertThat(saved.fieldRemark()).isEmpty();
        sync(source, object("split_demo", "TABLE", "表备注", "Currency(USD;EUR)"));
        commentPolicies.update(
                1,
                source,
                new com.ifielsc.idict.contract.knowledge.CommentPolicyRequest(
                        "BRACKET", "()", "1"));
        var detail = catalog.getDetail(1, object);
        assertThat(detail.columnNotes().get("customer_code").fieldLabel()).isEqualTo("支付币种");
        assertThat(detail.columnNotes().get("customer_code").fieldRemark()).isEmpty();
        assertThat(detail.columnNotes().get("customer_code").sourceComment())
                .isEqualTo("Currency(USD;EUR)");
        assertThat(detail.columnNotes().get("customer_name").fieldLabel()).isEqualTo("Currency");
        assertThat(detail.columnNotes().get("customer_name").fieldRemark()).isEqualTo("USD;EUR");
        assertThatThrownBy(
                        () ->
                                notes.update(
                                        1,
                                        object,
                                        first.columnKey(),
                                        new NoteRequest(
                                                "OVERRIDE",
                                                null,
                                                "",
                                                null,
                                                null,
                                                null,
                                                "conflict",
                                                "value")))
                .hasMessage("CONFLICT");
        notes.update(
                1,
                object,
                first.columnKey(),
                new NoteRequest(
                        "INHERIT", null, saved.description(), null, null, saved.revision()));
        assertThat(catalog.getDetail(1, object).columnNotes().get("customer_code").fieldLabel())
                .isEqualTo("Currency");
        assertThat(catalog.getDetail(1, object).columnNotes().get("customer_code").description())
                .isEqualTo("long description");
    }

    @Test
    void legacyOverridesFreezeBeforeRuleChangeAndPolicyUsesSourceAuthorization() throws Exception {
        long source = source();
        commentPolicies.update(
                1,
                source,
                new com.ifielsc.idict.contract.knowledge.CommentPolicyRequest(
                        "SPLIT", "，|,", null));
        sync(source, object("legacy", "TABLE", "表", "源，原文"));
        long object = id(source, "legacy");
        var first = catalog.getDetail(1, object).columnNotes().get("customer_code");
        notes.update(
                1,
                object,
                first.columnKey(),
                new NoteRequest("OVERRIDE", "人工名，人工备注", "kept", null, null, null));
        jdbc.update(
                "UPDATE ifd_column_note SET"
                    + " field_pair_set=0,field_label_override=NULL,field_remark_override=NULL WHERE"
                    + " source_id=?",
                source);
        commentPolicies.update(
                1,
                source,
                new com.ifielsc.idict.contract.knowledge.CommentPolicyRequest(
                        "BRACKET", "()", "1"));
        var note = catalog.getDetail(1, object).columnNotes().get("customer_code");
        assertThat(note.fieldLabel()).isEqualTo("人工名");
        assertThat(note.fieldRemark()).isEqualTo("人工备注");
        assertThat(
                        knowledge
                                .note(
                                        source,
                                        metadata.find(object).resourceKey(),
                                        first.columnKey())
                                .commentOverride())
                .isEqualTo("人工名，人工备注");
        long role = role(), user = user(role);
        grant(role, source, "RESOURCE_READ", "ALLOW", null);
        assertThatThrownBy(() -> commentPolicies.get(user, source)).hasMessage("FORBIDDEN");
        assertThatThrownBy(
                        () ->
                                commentPolicies.update(
                                        1,
                                        source,
                                        new com.ifielsc.idict.contract.knowledge
                                                .CommentPolicyRequest("NONE", "", null)))
                .hasMessage("CONFLICT");
        assertThat(commentPolicies.get(1, source).parseType()).isEqualTo("BRACKET");
        assertThat(deletion.delete(source, 1, deletion.preview(source, 1).confirmationToken()))
                .isTrue();
        assertThat(knowledge.commentPolicy(source)).isNull();
    }

    @Test
    void hiddenObjectsOverrideAllSourceGrantsAndSurviveIncrementalSync() throws Exception {
        long s = source();
        var hidden = object("private_orders", "TABLE", "private needle", "field");
        sync(s, hidden, object("public_orders", "VIEW", "public", "field"));
        long object = id(s, "private_orders"), role = role(), user = user(role);
        for (String action :
                List.of(
                        "RESOURCE_READ",
                        "SAMPLE_READ",
                        "QUERY_EXECUTE",
                        "DOCUMENT_EXPORT",
                        "DDL_EXPORT")) grant(role, s, action, "ALLOW", null);
        assertThat(catalog.queryPage(user, s, null, null, null, false, 1, 100).total())
                .isEqualTo(2);
        assertThatThrownBy(
                        () ->
                                notes.update(
                                        user,
                                        object,
                                        null,
                                        new NoteRequest(
                                                "INHERIT", null, "", null, null, null, null, null,
                                                false)))
                .hasMessage("NOT_FOUND");
        notes.update(
                1,
                object,
                null,
                new NoteRequest("INHERIT", null, "", null, null, null, null, null, false));
        assertThat(catalog.getDetail(1, object).note().visibleToUsers()).isFalse();
        assertThat(catalog.queryPage(user, s, null, null, null, false, 1, 100).total())
                .isEqualTo(1);
        assertThat(catalog.queryPage(user, s, null, "private", null, false, 1, 100).total())
                .isZero();
        assertThatThrownBy(() -> catalog.getDetail(user, object)).hasMessage("NOT_FOUND");
        for (String action :
                List.of(
                        "RESOURCE_READ",
                        "SAMPLE_READ",
                        "QUERY_EXECUTE",
                        "DOCUMENT_EXPORT",
                        "DDL_EXPORT"))
            assertThat(permissions.allowed(user, action, permissions.target(metadata.find(object))))
                    .isFalse();
        sync(s, hidden, object("public_orders", "VIEW", "updated", "field"));
        assertThat(catalog.getDetail(1, object).note().visibleToUsers()).isFalse();
        notes.update(1, object, null, new NoteRequest("INHERIT", null, "", null, null, "1"));
        assertThat(catalog.getDetail(1, object).note().visibleToUsers()).isFalse();
        notes.update(
                1,
                object,
                null,
                new NoteRequest("INHERIT", null, "", null, null, "2", null, null, true));
        assertThat(catalog.getDetail(user, object).summary().id()).isEqualTo(Long.toString(object));
    }

    @Test
    void adminCategorySubtreeUsesFourLevelsAndSharedVisibleCountsBeforePaging() throws Exception {
        long s = source();
        sync(
                s,
                object("room_a", "TABLE", "Room A", "capacity"),
                object("room_b", "VIEW", "Room B", "capacity"),
                object("hidden_room", "TABLE", "Hidden", "capacity"),
                object("denied_room", "TABLE", "Denied", "capacity"),
                object("other_room", "TABLE", "Other", "capacity"));
        long root = categories.create(1, s, new CategoryRequest(null, "Campus", 0, null));
        long child = categories.create(1, s, new CategoryRequest("" + root, "Buildings", 0, null));
        long third = categories.create(1, s, new CategoryRequest("" + child, "Floors", 0, null));
        long leaf = categories.create(1, s, new CategoryRequest("" + third, "Rooms", 0, null));
        for (String name : List.of("room_a", "room_b", "hidden_room", "denied_room"))
            categories.assign(1, id(s, name), new AssignmentRequest("" + leaf, "MANUAL", null));
        notes.update(
                1,
                id(s, "hidden_room"),
                null,
                new NoteRequest("INHERIT", null, "", null, null, null, null, null, false));
        long r = role(), u = user(r);
        grant(r, s, "RESOURCE_READ", "ALLOW", null);
        grant(r, s, "RESOURCE_READ", "DENY", metadata.find(id(s, "denied_room")).resourceKey());
        assertThat(catalog.queryPage(u, s, null, null, root, false, 1, 20).total()).isZero();
        assertThat(catalog.queryPage(u, s, null, null, root, false, 1, 1, true).total())
                .isEqualTo(2);
        assertThat(catalog.queryPage(u, s, null, null, root, false, 2, 1, true).list())
                .extracting(o -> o.objectName())
                .containsExactly("room_b");
        assertThat(catalog.queryPage(u, s, null, "capacity", child, false, 1, 20, true).total())
                .isEqualTo(2);
        assertThat(catalog.kindCounts(u, s, "capacity", root, false, true))
                .filteredOn(k -> k.objectCount() > 0)
                .extracting(k -> k.objectType())
                .containsExactly("TABLE", "VIEW");
        assertThat(catalog.queryPage(1, s, null, null, root, false, 1, 20, true).total())
                .isEqualTo(4);
        assertThat(catalog.queryPage(u, s, null, null, null, true, 1, 20, true).total())
                .isEqualTo(1);
        assertThat(catalog.queryPage(u, source(), null, null, root, false, 1, 20, true).total())
                .isZero();
        var account = login(users.getDetail(u).loginName());
        for (String endpoint : List.of("search", "kinds")) {
            var response =
                    mvc.perform(
                                    get("/api/catalog/" + endpoint)
                                            .session(account.session())
                                            .param("sourceId", "" + s)
                                            .param("categoryId", "" + root)
                                            .param("includeDescendants", "true"))
                            .andReturn()
                            .getResponse();
            assertThat(response.getStatus()).isEqualTo(200);
            assertThat(response.getContentAsString())
                    .contains(endpoint.equals("search") ? "room_a" : "TABLE");
        }
    }
}
