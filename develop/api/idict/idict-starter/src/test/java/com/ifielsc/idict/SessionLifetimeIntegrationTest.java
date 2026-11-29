// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.servlet.Filter;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"server.address=127.0.0.1", "idict.scheduler.enabled=false"})
@Import(SessionLifetimeIntegrationTest.Capture.class)
class SessionLifetimeIntegrationTest {
    static final Path RUNTIME = MetadataIntegrationTest.runtime();
    static final String PASSWORD = UUID.randomUUID().toString();
    static final AtomicInteger OBSERVED_TIMEOUT = new AtomicInteger();
    @LocalServerPort int port;
    @Autowired ObjectMapper json;
    @Autowired ServletWebServerApplicationContext context;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", () -> "jdbc:sqlite:" + RUNTIME.resolve("platform.db"));
        r.add("idict.runtime-directory", RUNTIME::toString);
        r.add("idict.bootstrap.enabled", () -> true);
        r.add("idict.bootstrap.username", () -> "administrator");
        r.add("idict.bootstrap.password", () -> PASSWORD);
    }

    @TestConfiguration
    static class Capture {
        @Bean
        FilterRegistrationBean<Filter> observedSessionTimeout() {
            Filter filter =
                    (request, response, chain) -> {
                        chain.doFilter(request, response);
                        var http = (jakarta.servlet.http.HttpServletRequest) request;
                        if (http.getRequestURI().equals("/api/auth/login")
                                && http.getSession(false) != null)
                            OBSERVED_TIMEOUT.set(http.getSession(false).getMaxInactiveInterval());
                    };
            return new FilterRegistrationBean<>(filter);
        }
    }

    @Test
    void realContainerUsesOneDayIdleTimeoutAndLogoutStillRevokesSession() throws Exception {
        var cookies = new CookieManager();
        try (var client = HttpClient.newBuilder().cookieHandler(cookies).build()) {
            String base = "http://127.0.0.1:" + port;
            var init =
                    client.send(
                            HttpRequest.newBuilder(URI.create(base + "/api/auth/session"))
                                    .GET()
                                    .build(),
                            HttpResponse.BodyHandlers.ofString());
            String csrf = json.readTree(init.body()).path("data").path("csrfToken").asText();
            var login =
                    client.send(
                            HttpRequest.newBuilder(URI.create(base + "/api/auth/login"))
                                    .header("Content-Type", "application/json")
                                    .header("X-Idict-CSRF", csrf)
                                    .POST(
                                            HttpRequest.BodyPublishers.ofString(
                                                    json.writeValueAsString(
                                                            Map.of(
                                                                    "loginName",
                                                                    "administrator",
                                                                    "password",
                                                                    PASSWORD))))
                                    .build(),
                            HttpResponse.BodyHandlers.ofString());
            assertThat(login.statusCode()).isEqualTo(200);
            assertThat(context.getServletContext().getSessionTimeout()).isEqualTo(1440);
            assertThat(OBSERVED_TIMEOUT.get()).isEqualTo(86400);
            String token = json.readTree(login.body()).path("data").path("csrfToken").asText();
            var logout =
                    client.send(
                            HttpRequest.newBuilder(URI.create(base + "/api/auth/logout"))
                                    .header("X-Idict-CSRF", token)
                                    .POST(HttpRequest.BodyPublishers.noBody())
                                    .build(),
                            HttpResponse.BodyHandlers.ofString());
            assertThat(logout.statusCode()).isEqualTo(200);
            var protectedRequest =
                    client.send(
                            HttpRequest.newBuilder(URI.create(base + "/api/auth/me")).GET().build(),
                            HttpResponse.BodyHandlers.ofString());
            assertThat(protectedRequest.statusCode()).isEqualTo(401);
        }
    }
}
