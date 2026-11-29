// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.contract.source;

public record SourceDTO(
        String id,
        String name,
        boolean enabled,
        String databaseType,
        String host,
        int port,
        String databaseName,
        String schemaName,
        String username,
        boolean credentialConfigured,
        boolean tls,
        String revision,
        String createdAt,
        String updatedAt,
        String lastSyncAt,
        long objectCount,
        java.util.List<String> actions) {}
