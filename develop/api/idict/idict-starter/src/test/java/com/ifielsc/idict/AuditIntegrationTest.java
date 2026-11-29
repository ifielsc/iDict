// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.ifielsc.idict.api.security.Sessions;
import com.ifielsc.idict.common.BusinessException;
import com.ifielsc.idict.contract.user.UserRequest;
import com.ifielsc.idict.core.audit.AuditQueryService;
import com.ifielsc.idict.core.audit.AuditService;
import com.ifielsc.idict.core.auth.AuthService;
import com.ifielsc.idict.core.user.UserService;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

@SpringBootTest
@AutoConfigureMockMvc
class AuditIntegrationTest {
    static final Path RUNTIME = MetadataIntegrationTest.runtime();
    static final String PASSWORD = UUID.randomUUID().toString();

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", () -> "jdbc:sqlite:" + RUNTIME.resolve("platform.db"));
        r.add("idict.runtime-directory", RUNTIME::toString);
        r.add("idict.bootstrap.enabled", () -> true);
        r.add("idict.bootstrap.username", () -> "administrator");
        r.add("idict.bootstrap.password", () -> PASSWORD);
        r.add("idict.scheduler.enabled", () -> false);
    }

    @Autowired AuditQueryService query;
    @Autowired AuditService audit;
    @Autowired AuthService auth;
    @Autowired UserService users;
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;
    @Autowired Sessions sessions;

    MockHttpSession session(String name) {
        var request = new MockHttpServletRequest();
        sessions.login(request, auth.login(name, PASSWORD, UUID.randomUUID().toString()));
        return (MockHttpSession) request.getSession(false);
    }

    @Test
    void auditEndpointsAndServiceRequireSystemAdministrator() throws Exception {
        String name = "u" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        long reader =
                users.create(new UserRequest(name, PASSWORD, true, "en", List.of("2"), null), 1);
        assertThatThrownBy(
                        () ->
                                query.queryPage(
                                        reader, 1, 20, null, null, null, null, null, null, null))
                .isInstanceOf(BusinessException.class)
                .hasMessage("FORBIDDEN");
        assertThat(
                        mvc.perform(get("/api/admin/audits").session(session(name)))
                                .andReturn()
                                .getResponse()
                                .getStatus())
                .isEqualTo(403);
        assertThat(
                        query.queryPage(
                                        1,
                                        1,
                                        20,
                                        null,
                                        null,
                                        name,
                                        "ACCESS_DENIED",
                                        "FORBIDDEN",
                                        null,
                                        null)
                                .total())
                .isEqualTo(1);
        assertThat(mvc.perform(get("/api/admin/audits")).andReturn().getResponse().getStatus())
                .isEqualTo(401);
        assertThat(
                        mvc.perform(get("/api/admin/audits").session(session("administrator")))
                                .andReturn()
                                .getResponse()
                                .getStatus())
                .isEqualTo(200);
        assertThat(mvc.perform(get("/admin/audits")).andReturn().getResponse().getForwardedUrl())
                .isEqualTo("/index.html");
    }

    @Test
    void stablePaginationEscapedFiltersContextAndTraceRemainReadable() {
        String label = "Campus_%_" + UUID.randomUUID();
        String trace = UUID.randomUUID().toString();
        try (var ignored = org.slf4j.MDC.putCloseable("traceId", trace)) {
            audit.record(
                    1L,
                    "SOURCE_UPDATE",
                    987654L,
                    "OK",
                    "objects=2",
                    new AuditService.Context("SOURCE", 987654L, label, label));
            audit.record(
                    1L,
                    "SOURCE_UPDATE",
                    987654L,
                    "SOURCE_CONNECTION_FAILED",
                    null,
                    new AuditService.Context("SOURCE", 987654L, label, label));
        }
        var first =
                query.queryPage(
                        1,
                        1,
                        1,
                        null,
                        null,
                        "administrator",
                        "SOURCE_UPDATE",
                        null,
                        987654L,
                        label);
        var second =
                query.queryPage(
                        1,
                        2,
                        1,
                        null,
                        null,
                        "administrator",
                        "SOURCE_UPDATE",
                        null,
                        987654L,
                        label);
        assertThat(first.total()).isEqualTo(2);
        assertThat(first.list().getFirst().id()).isNotEqualTo(second.list().getFirst().id());
        var detail = query.getDetail(1, Long.parseLong(first.list().getFirst().id()));
        assertThat(detail.traceId()).isEqualTo(trace);
        assertThat(detail.sourceName()).isEqualTo(label);
        assertThat(
                        query.queryPage(
                                        1,
                                        1,
                                        20,
                                        detail.occurredAt(),
                                        detail.occurredAt(),
                                        null,
                                        null,
                                        "OK",
                                        987654L,
                                        label)
                                .total())
                .isEqualTo(1);
        assertThatThrownBy(
                        () ->
                                query.queryPage(
                                        1,
                                        1,
                                        20,
                                        "2026-02-30 00:00:00",
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        null))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(
                        () ->
                                query.queryPage(
                                        1,
                                        1,
                                        20,
                                        "2026-12-01 00:00:00",
                                        "2026-01-01 00:00:00",
                                        null,
                                        null,
                                        null,
                                        null,
                                        null))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void failedAuthenticationDoesNotInventAnActorAndRepeatedFailuresAreBounded() {
        String login = "missing" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        String address = UUID.randomUUID().toString();
        for (int i = 0; i < 3; i++)
            assertThatThrownBy(() -> auth.login(login, PASSWORD, address))
                    .isInstanceOf(BusinessException.class);
        var result =
                query.queryPage(1, 1, 20, null, null, null, "LOGIN_FAILURE", null, null, login);
        assertThat(result.total()).isEqualTo(1);
        assertThat(result.list().getFirst().actorId()).isNull();
        assertThat(result.list().getFirst().targetName()).isEqualTo(login);
        assertThat(result.list().getFirst().summary()).isNull();
    }

    @Test
    void deletedTargetKeepsItsRecordedNameAndLogoutIsAudited() throws Exception {
        String name = "gone" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        long id = users.create(new UserRequest(name, PASSWORD, true, "en", List.of("2"), null), 1);
        users.delete(id, 1);
        var row =
                query.queryPage(1, 1, 20, null, null, null, "USER_DELETE", null, null, name)
                        .list()
                        .getFirst();
        assertThat(row.targetName()).isEqualTo(name);
        assertThat(row.targetId()).isEqualTo(Long.toString(id));
        var admin = session("administrator");
        var response =
                mvc.perform(
                                post("/api/auth/logout")
                                        .session(admin)
                                        .header("X-Idict-CSRF", sessions.token(admin)))
                        .andReturn();
        assertThat(response.getResponse().getStatus()).isEqualTo(200);
        assertThat(query.queryPage(1, 1, 20, null, null, null, "LOGOUT", null, null, null).total())
                .isPositive();
    }

    @Test
    void legacyRowsRemainVisibleWithoutInventedContext() {
        jdbc.update(
                "INSERT INTO"
                    + " ifd_audit_log(id,actor_id,action,target_id,occurred_at,result_code,summary)"
                    + " VALUES(900001,42,'OLD_ACTION',77,'2026-11-01 10:00:00','OK','objects=1')");
        var row = query.getDetail(1, 900001);
        assertThat(row.actorId()).isEqualTo("42");
        assertThat(row.targetId()).isEqualTo("77");
        assertThat(row.targetName()).isNull();
        assertThat(row.targetType()).isNull();
    }

    @Test
    void groupedFiltersApplyBeforePaginationAndUnknownCodesRemainQueryable() {
        String source = "Campus_%_" + UUID.randomUUID();
        var context = new AuditService.Context("EXPORT", 876543L, source, "PDF");
        for (String result :
                List.of("OK", "SUCCESS_WITH_WARNINGS", "EXPORT_INTERRUPTED", "FUTURE_RESULT")) {
            audit.record(1L, "EXPORT_FINISH", 876544L, result, null, context);
        }
        audit.record(1L, "FUTURE_ACTION", 876544L, "FUTURE_RESULT", null, context);
        var first =
                query.queryPage(
                        1, 1, 1, null, null, null, null, null, null, source, "OUTPUT", null);
        var second =
                query.queryPage(
                        1, 2, 1, null, null, null, null, null, null, source, "OUTPUT", null);
        assertThat(first.total()).isEqualTo(4);
        assertThat(first.list().getFirst().id()).isNotEqualTo(second.list().getFirst().id());
        for (String group : List.of("SUCCESS", "ATTENTION", "FAILED", "OTHER")) {
            var rows =
                    query.queryPage(
                            1, 1, 20, null, null, null, null, null, null, source, "OUTPUT", group);
            assertThat(rows.total()).isEqualTo(1);
            assertThat(rows.list().getFirst().resultGroup()).isEqualTo(group);
        }
        assertThat(
                        query.queryPage(
                                        1, 1, 20, null, null, null, null, null, null, source,
                                        "OTHER", "OTHER")
                                .total())
                .isEqualTo(1);
        assertThat(
                        query.queryPage(
                                        1,
                                        1,
                                        20,
                                        null,
                                        null,
                                        null,
                                        "EXPORT_FINISH",
                                        "OK",
                                        876543L,
                                        source)
                                .total())
                .isEqualTo(1);
        assertThatThrownBy(
                        () ->
                                query.queryPage(
                                        1, 1, 20, null, null, null, null, null, null, source,
                                        "INVALID", null))
                .hasMessage("BAD_REQUEST");
        jdbc.update(
                "INSERT INTO ifd_audit_log(id,actor_id,action,target_id,occurred_at,result_code)"
                        + " VALUES(900002,42,'SOURCE_UPDATE',77,'2026-11-01 10:00:00','OK')");
        var legacy = query.getDetail(1, 900002);
        assertThat(legacy.targetType()).isNull();
        assertThat(legacy.targetName()).isNull();
        assertThat(legacy.targetKind()).isEqualTo("SOURCE");
    }
}
