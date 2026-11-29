// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.infra.entity;

import java.time.LocalDateTime;

public record SourceRow(
        Long id,
        String name,
        Boolean enabled,
        String schemaName,
        String dbType,
        String host,
        Integer port,
        String databaseName,
        String username,
        String credentialCipher,
        Boolean tls,
        Long rowRevision,
        Long contentRevision,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        LocalDateTime lastSyncAt) {
    @Override
    public String toString() {
        return "SourceRow[id=" + id + "]";
    }
}
