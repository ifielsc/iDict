// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;

final class OracleFixture {
    static Path root() {
        return Path.of(System.getProperty("idict.oracleRoot"));
    }

    static JsonNode configuration() {
        try {
            return new ObjectMapper()
                    .readTree(root().resolve("config/oracle-fixture.json").toFile());
        } catch (Exception e) {
            throw new IllegalStateException("Oracle fixture configuration unavailable");
        }
    }

    static JsonNode account(String name) {
        try {
            Path file = root().resolve(configuration().path("credentials").asText()).normalize();
            if (!file.startsWith(root())) throw new IllegalStateException();
            return new ObjectMapper().readTree(file.toFile()).path(name);
        } catch (Exception e) {
            throw new IllegalStateException("Oracle fixture credentials unavailable");
        }
    }

    static Connection connect(String name) throws Exception {
        var account = account(name);
        return DriverManager.getConnection(
                configuration().path("url").asText(),
                account.path("username").asText(),
                account.path("password").asText());
    }
}
