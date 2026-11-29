// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict;

import com.ifielsc.idict.core.user.UserService;

import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.time.Clock;

@Component
public final class Bootstrap implements ApplicationRunner {
    private final UserService users;
    private final com.ifielsc.idict.core.catalog.MetadataStore metadata;
    private final com.ifielsc.idict.core.sync.SyncService sync;
    private final Clock clock;
    private final com.ifielsc.idict.core.export.ExportService exports;
    private final boolean enabled;
    private final String username;
    private final String password;

    public Bootstrap(
            UserService users,
            com.ifielsc.idict.core.catalog.MetadataStore metadata,
            com.ifielsc.idict.core.sync.SyncService sync,
            Clock clock,
            com.ifielsc.idict.core.export.ExportService exports,
            @Value("${idict.bootstrap.enabled}") boolean enabled,
            @Value("${idict.bootstrap.username}") String username,
            @Value("${idict.bootstrap.password}") String password) {
        this.users = users;
        this.metadata = metadata;
        this.sync = sync;
        this.clock = clock;
        this.exports = exports;
        this.enabled = enabled;
        this.username = username;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments arguments) {
        metadata.initializeSchemaKeys();
        users.bootstrap(enabled, username, password);
        sync.markInterrupted();
        exports.markInterrupted();
        LoggerFactory.getLogger(Bootstrap.class)
                .info("iDict initialized; server time zone={}", clock.getZone());
    }
}
