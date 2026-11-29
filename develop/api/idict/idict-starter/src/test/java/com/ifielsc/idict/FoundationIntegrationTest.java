// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ifielsc.idict.contract.sync.SynchronizeRequest;
import com.ifielsc.idict.contract.user.UserRequest;
import com.ifielsc.idict.core.user.UserService;
import com.ifielsc.idict.framework.SingleInstance;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;

@SpringBootTest
@AutoConfigureMockMvc
class FoundationIntegrationTest {
    @Test
    void searchWorkspaceSupportsDirectNavigationAndReload() throws Exception {
        assertThat(mvc.perform(get("/admin/search")).andReturn().getResponse().getForwardedUrl())
                .isEqualTo("/index.html");
    }

    static final Path RUNTIME = createRuntime();
    static final String PASSWORD = UUID.randomUUID().toString();
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired UserService users;

    static Path createRuntime() {
        try {
            Path root = Path.of(System.getProperty("idict.testRoot"));
            if (!root.isAbsolute())
                throw new IllegalStateException("Test root must be an external absolute path");
            Files.createDirectories(root);
            return Files.createTempDirectory(root, "foundation-");
        } catch (Exception ex) {
            throw new IllegalStateException(
                    "Set -Didict.testRoot to the registered environment temp directory", ex);
        }
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add(
                "spring.datasource.url", () -> "jdbc:sqlite:" + RUNTIME.resolve("platform.db"));
        registry.add("idict.runtime-directory", RUNTIME::toString);
        registry.add("idict.bootstrap.enabled", () -> "true");
        registry.add("idict.bootstrap.username", () -> "administrator");
        registry.add("idict.bootstrap.password", () -> PASSWORD);
    }

    record Client(MockHttpSession session, String csrf) {}

    JsonNode body(MvcResult result) throws Exception {
        return json.readTree(
                result.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
    }

    Client login(String username, String password) throws Exception {
        MvcResult init = mvc.perform(get("/api/auth/session")).andReturn();
        Client anonymous =
                new Client(
                        (MockHttpSession) init.getRequest().getSession(),
                        body(init).path("data").path("csrfToken").asText());
        MvcResult result =
                mvc.perform(
                                post("/api/auth/login")
                                        .session(anonymous.session())
                                        .header("X-Idict-CSRF", anonymous.csrf())
                                        .contentType("application/json")
                                        .content(
                                                json.writeValueAsString(
                                                        Map.of(
                                                                "loginName",
                                                                username,
                                                                "password",
                                                                password))))
                        .andReturn();
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        assertThat(anonymous.session().isInvalid()).isTrue();
        return new Client(
                (MockHttpSession) result.getRequest().getSession(),
                body(result).path("data").path("csrfToken").asText());
    }

    Client admin() throws Exception {
        return login("administrator", PASSWORD);
    }

    String unique() {
        return "u" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
    }

    long createUser(String name, List<String> roles) {
        return users.create(new UserRequest(name, PASSWORD, true, "zh-CN", roles, null), 1);
    }

    @Test
    void authenticationCsrfAndBilingualErrors() throws Exception {
        MvcResult denied =
                mvc.perform(get("/api/admin/users").header("Accept-Language", "en-US")).andReturn();
        assertThat(denied.getResponse().getStatus()).isEqualTo(401);
        assertThat(body(denied).path("messageKey").asText()).isEqualTo("error.UNAUTHENTICATED");
        assertThat(body(denied).path("displayMessage").asText()).contains("session");
        assertThat(body(denied).path("traceId").asText()).isNotBlank();
        MvcResult login =
                mvc.perform(post("/api/auth/login").contentType("application/json").content("{}"))
                        .andReturn();
        assertThat(login.getResponse().getStatus()).isEqualTo(403);
        assertThat(body(login).path("code").asText()).isEqualTo("CSRF_INVALID");
        Client client = admin();
        MvcResult csrf =
                mvc.perform(delete("/api/admin/users/1").session(client.session())).andReturn();
        assertThat(body(csrf).path("code").asText()).isEqualTo("CSRF_INVALID");
        MvcResult logout =
                mvc.perform(
                                post("/api/auth/logout")
                                        .session(client.session())
                                        .header("X-Idict-CSRF", client.csrf()))
                        .andReturn();
        assertThat(logout.getResponse().getStatus()).isEqualTo(200);
        assertThat(client.session().isInvalid()).isTrue();
    }

    @Test
    void crudUsesStringIdsRevisionAndSafeResponses() throws Exception {
        Client client = admin();
        String name = unique();
        var request = new UserRequest(name, PASSWORD, true, "en", List.of("2"), null);
        MvcResult created =
                mvc.perform(
                                post("/api/admin/users")
                                        .session(client.session())
                                        .header("X-Idict-CSRF", client.csrf())
                                        .contentType("application/json")
                                        .content(json.writeValueAsString(request)))
                        .andReturn();
        assertThat(created.getResponse().getStatus()).isEqualTo(201);
        String location = created.getResponse().getHeader("Location");
        JsonNode detail =
                body(mvc.perform(get(location).session(client.session())).andReturn()).path("data");
        assertThat(detail.path("id").isTextual()).isTrue();
        assertThat(detail.path("revision").asText()).isEqualTo("1");
        assertThat(detail.path("createdAt").asText())
                .matches("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}");
        assertThat(detail.toString()).doesNotContain("password", PASSWORD);
        var update = new UserRequest(name, null, true, "zh-CN", List.of("2"), "1");
        String content = json.writeValueAsString(update);
        assertThat(
                        mvc.perform(
                                        put(location)
                                                .session(client.session())
                                                .header("X-Idict-CSRF", client.csrf())
                                                .contentType("application/json")
                                                .content(content))
                                .andReturn()
                                .getResponse()
                                .getStatus())
                .isEqualTo(200);
        assertThat(
                        mvc.perform(
                                        put(location)
                                                .session(client.session())
                                                .header("X-Idict-CSRF", client.csrf())
                                                .contentType("application/json")
                                                .content(content))
                                .andReturn()
                                .getResponse()
                                .getStatus())
                .isEqualTo(409);
        login(name, PASSWORD); // Null preserved the hash.
        MvcResult page =
                mvc.perform(
                                get("/api/admin/users")
                                        .param("keywords", name)
                                        .param("pageSize", "1")
                                        .session(client.session()))
                        .andReturn();
        assertThat(body(page).path("data").path("total").asLong()).isEqualTo(1);
        assertThat(body(page).path("data").path("list").size()).isEqualTo(1);
        assertThat(
                        mvc.perform(
                                        delete(location)
                                                .session(client.session())
                                                .header("X-Idict-CSRF", client.csrf()))
                                .andReturn()
                                .getResponse()
                                .getStatus())
                .isEqualTo(200);
    }

    @Test
    void ordinaryUserCannotUseAdminApisAndRevocationIsImmediate() throws Exception {
        String name = unique();
        long id = createUser(name, List.of("2"));
        Client client = login(name, PASSWORD);
        assertThat(
                        mvc.perform(get("/api/admin/roles").session(client.session()))
                                .andReturn()
                                .getResponse()
                                .getStatus())
                .isEqualTo(403);
        assertThat(
                        mvc.perform(get("/api/system").session(client.session()))
                                .andReturn()
                                .getResponse()
                                .getStatus())
                .isEqualTo(200);
        users.update(id, new UserRequest(name, null, false, "zh-CN", List.of("2"), "1"), 1);
        assertThat(
                        mvc.perform(get("/api/auth/me").session(client.session()))
                                .andReturn()
                                .getResponse()
                                .getStatus())
                .isEqualTo(401);
        users.delete(id, 1);
    }

    @Test
    void lastAdminAndBatchDeleteAreAtomic() throws Exception {
        String name = unique();
        long id = createUser(name, List.of("2"));
        assertThatThrownBy(() -> users.deleteBatch(List.of(id, 1L), 1))
                .hasMessageContaining("LAST_ADMIN");
        assertThat(users.getDetail(id)).isNotNull();
        assertThat(users.getDetail(1)).isNotNull();
        users.delete(id, 1);
    }

    @Test
    void concurrentAdminRemovalCannotRemoveBoth() throws Exception {
        String name = unique();
        long id = createUser(name, List.of("1"));
        CountDownLatch start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var a =
                    pool.submit(
                            () -> {
                                start.await();
                                try {
                                    users.delete(id, 1);
                                    return true;
                                } catch (com.ifielsc.idict.common.BusinessException ex) {
                                    return false;
                                }
                            });
            // Demote rather than delete bootstrap user; restore below without replacing its
            // password.
            var admin = users.getDetail(1);
            var b =
                    pool.submit(
                            () -> {
                                start.await();
                                try {
                                    users.update(
                                            1,
                                            new UserRequest(
                                                    "administrator",
                                                    null,
                                                    true,
                                                    "zh-CN",
                                                    List.of("2"),
                                                    admin.revision()),
                                            1);
                                    return true;
                                } catch (com.ifielsc.idict.common.BusinessException ex) {
                                    return false;
                                }
                            });
            start.countDown();
            boolean first = a.get();
            boolean second = b.get();
            assertThat(first ^ second).isTrue();
        } finally {
            var admin = users.getDetail(1);
            users.update(
                    1,
                    new UserRequest(
                            "administrator", null, true, "zh-CN", List.of("1"), admin.revision()),
                    1);
            if (jdbc.queryForObject("SELECT COUNT(*) FROM ifd_user WHERE id=?", Integer.class, id)
                    > 0) users.delete(id, 1);
        }
    }

    @Test
    void strictContractsAndLiteralSearch() throws Exception {
        Client client = admin();
        assertThatThrownBy(
                        () ->
                                json.readValue(
                                        "{\"ids\":[1]}",
                                        com.ifielsc.idict.contract.BatchDeleteRequest.class))
                .isInstanceOf(com.fasterxml.jackson.databind.exc.MismatchedInputException.class);
        assertThatThrownBy(
                        () ->
                                json.readValue(
                                        "{\"revision\":1}",
                                        com.ifielsc.idict.contract.role.RoleRequest.class))
                .isInstanceOf(com.fasterxml.jackson.databind.exc.MismatchedInputException.class);
        MvcResult invalid =
                mvc.perform(
                                post("/api/admin/users")
                                        .session(client.session())
                                        .header("X-Idict-CSRF", client.csrf())
                                        .contentType("application/json")
                                        .content(
                                                "{\"loginName\":123,\"enabled\":true,\"locale\":\"en\",\"roleIds\":[]}"))
                        .andReturn();
        assertThat(invalid.getResponse().getStatus()).isEqualTo(400);
        assertThatThrownBy(() -> json.readValue("{\"mode\":\"FULL\"}", SynchronizeRequest.class))
                .isInstanceOf(
                        com.fasterxml.jackson.databind.exc.UnrecognizedPropertyException.class);
        assertThat(json.readValue("{}", SynchronizeRequest.class)).isNotNull();
        assertThat(
                        mvc.perform(get("/api/admin/users/01").session(client.session()))
                                .andReturn()
                                .getResponse()
                                .getStatus())
                .isEqualTo(400);
        assertThat(
                        mvc.perform(
                                        get("/api/admin/users")
                                                .param("pageSize", "101")
                                                .session(client.session()))
                                .andReturn()
                                .getResponse()
                                .getStatus())
                .isEqualTo(400);
        JsonNode page =
                body(
                        mvc.perform(
                                        get("/api/admin/users")
                                                .param("keywords", "%")
                                                .session(client.session()))
                                .andReturn());
        assertThat(page.path("data").path("total").asLong()).isZero();
    }

    @Test
    void platformForeignKeysAndBootstrapAndSingleInstance() throws Exception {
        assertThatThrownBy(
                        () ->
                                jdbc.update(
                                        "INSERT INTO ifd_user_role(user_id,role_id) VALUES(-99,2)"))
                .isInstanceOf(org.springframework.dao.DataAccessException.class);
        String hash =
                jdbc.queryForObject("SELECT password_hash FROM ifd_user WHERE id=1", String.class);
        assertThat(hash).startsWith("$2").doesNotContain(PASSWORD);
        users.bootstrap(true, "replacement", UUID.randomUUID().toString());
        assertThat(
                        jdbc.queryForObject(
                                "SELECT password_hash FROM ifd_user WHERE id=1", String.class))
                .isEqualTo(hash);
        assertThatThrownBy(() -> new SingleInstance(RUNTIME.toString()))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void roleCrudBuiltinAndReferences() throws Exception {
        Client client = admin();
        MvcResult created =
                mvc.perform(
                                post("/api/admin/roles")
                                        .session(client.session())
                                        .header("X-Idict-CSRF", client.csrf())
                                        .contentType("application/json")
                                        .content(
                                                "{\"code\":\"REVIEWER\",\"name\":\"审核员\",\"enabled\":true}"))
                        .andReturn();
        assertThat(created.getResponse().getStatus()).isEqualTo(201);
        String location = created.getResponse().getHeader("Location");
        assertThat(
                        mvc.perform(
                                        put(location)
                                                .session(client.session())
                                                .header("X-Idict-CSRF", client.csrf())
                                                .contentType("application/json")
                                                .content(
                                                        "{\"code\":\"REVIEWER\",\"name\":\"Reviewer\",\"enabled\":false,\"revision\":\"1\"}"))
                                .andReturn()
                                .getResponse()
                                .getStatus())
                .isEqualTo(200);
        assertThat(
                        mvc.perform(
                                        delete(location)
                                                .session(client.session())
                                                .header("X-Idict-CSRF", client.csrf()))
                                .andReturn()
                                .getResponse()
                                .getStatus())
                .isEqualTo(200);
        assertThat(
                        mvc.perform(
                                        delete("/api/admin/roles/1")
                                                .session(client.session())
                                                .header("X-Idict-CSRF", client.csrf()))
                                .andReturn()
                                .getResponse()
                                .getStatus())
                .isEqualTo(409);
    }

    MvcResult identityWrite(Client client, String path, boolean command, Object request)
            throws Exception {
        var builder = command ? post(path) : put(path);
        return mvc.perform(
                        builder.session(client.session())
                                .header("X-Idict-CSRF", client.csrf())
                                .contentType("application/json")
                                .content(json.writeValueAsString(request)))
                .andReturn();
    }

    @Test
    void profileSaveWithoutLanguagePreservesHeaderPreference() {
        long id =
                users.create(
                        new UserRequest(unique(), PASSWORD, true, null, List.of("2"), null), 1);
        try {
            assertThat(users.getDetail(id).locale()).isEqualTo("zh-CN");
            users.updateLocale(id, "en");
            var old = users.getDetail(id);
            users.update(
                    id,
                    new UserRequest(
                            old.loginName(), null, true, null, old.roleIds(), old.revision()),
                    1);
            assertThat(users.getDetail(id).locale()).isEqualTo("en");
        } finally {
            users.delete(id, 1);
        }
    }

    @Test
    void profileFieldsSearchAndOrdinaryUpdatesPreserveSessions() throws Exception {
        String login = unique();
        long id =
                users.create(
                        new UserRequest(
                                login,
                                PASSWORD,
                                true,
                                "zh-CN",
                                List.of("2"),
                                null,
                                "林晓",
                                "Data%_!Team",
                                "+86 10 5550 0101",
                                login + "@example.com",
                                "Admin-only note"),
                        1);
        try {
            Client admin = admin(), self = login(login, PASSWORD);
            for (String term : List.of(login, "林晓", "%_!")) {
                var result =
                        body(mvc.perform(
                                                get("/api/admin/users")
                                                        .session(admin.session())
                                                        .param("keywords", term)
                                                        .param("enabled", "true")
                                                        .param("roleId", "2"))
                                        .andReturn())
                                .path("data");
                assertThat(result.path("total").asInt()).isEqualTo(1);
                assertThat(result.path("list").get(0).path("id").asText())
                        .isEqualTo(Long.toString(id));
            }
            for (String term : List.of("5550", login + "@example.com")) {
                var excluded =
                        body(mvc.perform(
                                                get("/api/admin/users")
                                                        .session(admin.session())
                                                        .param("keywords", term))
                                        .andReturn())
                                .path("data");
                assertThat(excluded.path("total").asInt()).isZero();
            }
            var other =
                    body(mvc.perform(
                                            get("/api/admin/users")
                                                    .session(admin.session())
                                                    .param("keywords", login)
                                                    .param("enabled", "false"))
                                    .andReturn())
                            .path("data");
            assertThat(other.path("total").asInt()).isZero();
            var update =
                    new UserRequest(
                            login,
                            null,
                            true,
                            "en",
                            List.of("2"),
                            "1",
                            "New display",
                            "Platform",
                            "",
                            "",
                            "");
            assertThat(
                            identityWrite(admin, "/api/admin/users/" + id, false, update)
                                    .getResponse()
                                    .getStatus())
                    .isEqualTo(200);
            var me =
                    body(mvc.perform(get("/api/auth/me").session(self.session())).andReturn())
                            .path("data");
            assertThat(me.path("displayName").asText()).isEqualTo("New display");
            assertThat(users.getDetail(id).phone()).isNull();
            assertThat(users.getDetail(id).remark()).isNull();
            assertThat(
                            identityWrite(admin, "/api/admin/users/" + id, false, update)
                                    .getResponse()
                                    .getStatus())
                    .isEqualTo(409);
            var forbiddenPassword = new UserRequest(login, PASSWORD, true, "en", List.of("2"), "2");
            assertThat(
                            identityWrite(admin, "/api/admin/users/" + id, false, forbiddenPassword)
                                    .getResponse()
                                    .getStatus())
                    .isEqualTo(400);
            var roleChange = new UserRequest(login, null, true, "en", List.of(), "2");
            assertThat(
                            identityWrite(admin, "/api/admin/users/" + id, false, roleChange)
                                    .getResponse()
                                    .getStatus())
                    .isEqualTo(200);
            assertThat(
                            mvc.perform(get("/api/auth/me").session(self.session()))
                                    .andReturn()
                                    .getResponse()
                                    .getStatus())
                    .isEqualTo(401);
        } finally {
            users.delete(id, 1);
        }
    }

    @Test
    void selfProfileHasNoPrivilegeOrAdministrativeNoteWriteAccess() throws Exception {
        String name = unique();
        long id =
                users.create(
                        new UserRequest(
                                name,
                                PASSWORD,
                                true,
                                "zh-CN",
                                List.of("2"),
                                null,
                                null,
                                "Managed department",
                                null,
                                null,
                                "Private administrative note"),
                        1);
        try {
            Client self = login(name, PASSWORD);
            var profile =
                    body(mvc.perform(get("/api/auth/profile").session(self.session())).andReturn())
                            .path("data");
            assertThat(profile.path("department").asText()).isEqualTo("Managed department");
            assertThat(profile.toString())
                    .doesNotContain("remark", "Private administrative", "passwordHash");
            var body =
                    Map.of(
                            "displayName",
                            "我",
                            "phone",
                            "+1 555 0101",
                            "email",
                            "self@example.com",
                            "locale",
                            "en",
                            "revision",
                            "1");
            assertThat(
                            identityWrite(self, "/api/auth/profile", false, body)
                                    .getResponse()
                                    .getStatus())
                    .isEqualTo(200);
            assertThat(users.getDetail(id).department()).isEqualTo("Managed department");
            assertThat(users.getDetail(id).remark()).isEqualTo("Private administrative note");
            assertThat(users.getDetail(id).roleIds()).containsExactly("2");
            assertThat(
                            mvc.perform(get("/api/auth/me").session(self.session()))
                                    .andReturn()
                                    .getResponse()
                                    .getStatus())
                    .isEqualTo(200);
            assertThat(
                            identityWrite(self, "/api/auth/profile", false, body)
                                    .getResponse()
                                    .getStatus())
                    .isEqualTo(409);
            for (String field : List.of("roleIds", "enabled", "department", "remark")) {
                var extra = new java.util.HashMap<String, Object>(body);
                extra.put("revision", "2");
                extra.put(field, field.equals("enabled") ? false : "changed");
                assertThat(
                                identityWrite(self, "/api/auth/profile", false, extra)
                                        .getResponse()
                                        .getStatus())
                        .isEqualTo(400);
            }
            var invalid = new java.util.HashMap<String, Object>(body);
            invalid.put("revision", "2");
            invalid.put("email", "not an email");
            assertThat(
                            identityWrite(self, "/api/auth/profile", false, invalid)
                                    .getResponse()
                                    .getStatus())
                    .isEqualTo(400);
            invalid.put("email", "valid@example.com");
            invalid.put("displayName", "a".repeat(129));
            assertThat(
                            identityWrite(self, "/api/auth/profile", false, invalid)
                                    .getResponse()
                                    .getStatus())
                    .isEqualTo(400);
        } finally {
            users.delete(id, 1);
        }
    }

    @Test
    void changingPasswordChecksOldPasswordAndRevokesAllSessions() throws Exception {
        String name = unique(), changed = UUID.randomUUID().toString();
        long id = createUser(name, List.of("2"));
        try {
            Client self = login(name, PASSWORD), second = login(name, PASSWORD);
            String path = "/api/auth/change-password";
            assertThat(
                            body(identityWrite(
                                            self,
                                            path,
                                            true,
                                            Map.of(
                                                    "currentPassword",
                                                    "wrong",
                                                    "newPassword",
                                                    changed,
                                                    "confirmation",
                                                    changed)))
                                    .path("code")
                                    .asText())
                    .isEqualTo("CURRENT_PASSWORD_INCORRECT");
            assertThat(
                            body(identityWrite(
                                            self,
                                            path,
                                            true,
                                            Map.of(
                                                    "currentPassword",
                                                    PASSWORD,
                                                    "newPassword",
                                                    changed,
                                                    "confirmation",
                                                    PASSWORD)))
                                    .path("code")
                                    .asText())
                    .isEqualTo("PASSWORD_MISMATCH");
            assertThat(
                            body(identityWrite(
                                            self,
                                            path,
                                            true,
                                            Map.of(
                                                    "currentPassword",
                                                    PASSWORD,
                                                    "newPassword",
                                                    PASSWORD,
                                                    "confirmation",
                                                    PASSWORD)))
                                    .path("code")
                                    .asText())
                    .isEqualTo("PASSWORD_UNCHANGED");
            assertThat(
                            body(identityWrite(
                                            self,
                                            path,
                                            true,
                                            Map.of(
                                                    "currentPassword",
                                                    PASSWORD,
                                                    "newPassword",
                                                    "密".repeat(25),
                                                    "confirmation",
                                                    "密".repeat(25))))
                                    .path("code")
                                    .asText())
                    .isEqualTo("INVALID_PASSWORD");
            assertThat(
                            identityWrite(
                                            self,
                                            path,
                                            true,
                                            Map.of(
                                                    "currentPassword",
                                                    PASSWORD,
                                                    "newPassword",
                                                    changed,
                                                    "confirmation",
                                                    changed))
                                    .getResponse()
                                    .getStatus())
                    .isEqualTo(200);
            assertThat(self.session().isInvalid()).isTrue();
            assertThat(
                            mvc.perform(get("/api/auth/me").session(second.session()))
                                    .andReturn()
                                    .getResponse()
                                    .getStatus())
                    .isEqualTo(401);
            login(name, changed);
            assertThat(
                            jdbc.queryForObject(
                                    "SELECT COUNT(*) FROM ifd_audit_log WHERE"
                                            + " action='USER_PASSWORD_CHANGE' AND target_id=?",
                                    Long.class,
                                    id))
                    .isEqualTo(1);
        } finally {
            users.delete(id, 1);
        }
    }

    @Test
    void settingPasswordRequiresManagementAndRevisionAndCannotBypassSelfCheck() throws Exception {
        String name = unique(), changed = UUID.randomUUID().toString();
        long id = createUser(name, List.of("2"));
        try {
            Client admin = admin(), self = login(name, PASSWORD);
            var body = Map.of("newPassword", changed, "confirmation", changed, "revision", "1");
            String path = "/api/admin/users/" + id + "/password";
            assertThat(identityWrite(self, path, true, body).getResponse().getStatus())
                    .isEqualTo(403);
            assertThat(
                            identityWrite(admin, "/api/admin/users/1/password", true, body)
                                    .getResponse()
                                    .getStatus())
                    .isEqualTo(400);
            assertThat(
                            identityWrite(
                                            admin,
                                            path,
                                            true,
                                            Map.of(
                                                    "newPassword",
                                                    changed,
                                                    "confirmation",
                                                    changed,
                                                    "revision",
                                                    "99"))
                                    .getResponse()
                                    .getStatus())
                    .isEqualTo(409);
            assertThat(identityWrite(admin, path, true, body).getResponse().getStatus())
                    .isEqualTo(200);
            assertThat(identityWrite(admin, path, true, body).getResponse().getStatus())
                    .isEqualTo(409);
            assertThat(
                            mvc.perform(get("/api/auth/me").session(self.session()))
                                    .andReturn()
                                    .getResponse()
                                    .getStatus())
                    .isEqualTo(401);
            login(name, changed);
            assertThat(users.getDetail(id).revision()).isEqualTo("2");
        } finally {
            users.delete(id, 1);
        }
    }

    @Test
    void repeatedIncorrectCurrentPasswordsAreThrottled() throws Exception {
        String name = unique(), changed = UUID.randomUUID().toString();
        long id = createUser(name, List.of("2"));
        try {
            Client self = login(name, PASSWORD);
            var wrong =
                    Map.of(
                            "currentPassword",
                            "wrong",
                            "newPassword",
                            changed,
                            "confirmation",
                            changed);
            for (int index = 0; index < 10; index++)
                assertThat(
                                identityWrite(self, "/api/auth/change-password", true, wrong)
                                        .getResponse()
                                        .getStatus())
                        .isEqualTo(400);
            assertThat(
                            identityWrite(
                                            self,
                                            "/api/auth/change-password",
                                            true,
                                            Map.of(
                                                    "currentPassword",
                                                    PASSWORD,
                                                    "newPassword",
                                                    changed,
                                                    "confirmation",
                                                    changed))
                                    .getResponse()
                                    .getStatus())
                    .isEqualTo(429);
            login(name, PASSWORD);
        } finally {
            users.delete(id, 1);
        }
    }

    @Test
    void preferencesAndSystemTimeRemainLocalStrings() throws Exception {
        Client client = admin();
        assertThat(
                        mvc.perform(
                                        put("/api/auth/preferences")
                                                .session(client.session())
                                                .header("X-Idict-CSRF", client.csrf())
                                                .contentType("application/json")
                                                .content("{\"locale\":\"en\"}"))
                                .andReturn()
                                .getResponse()
                                .getStatus())
                .isEqualTo(200);
        assertThat(
                        body(mvc.perform(get("/api/auth/me").session(client.session())).andReturn())
                                .path("data")
                                .path("locale")
                                .asText())
                .isEqualTo("en");
        JsonNode info =
                body(mvc.perform(get("/api/system").session(client.session())).andReturn())
                        .path("data");
        assertThat(info.path("catalogAvailable").asBoolean()).isTrue();
        assertThat(info.path("serverTime").asText())
                .matches("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}");
    }
}
