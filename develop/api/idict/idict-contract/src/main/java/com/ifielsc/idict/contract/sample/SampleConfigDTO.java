// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.contract.sample;

public record SampleConfigDTO(
        String accountMode,
        String storeType,
        String databaseType,
        String host,
        Integer port,
        String databaseName,
        String schemaName,
        String structureUsername,
        String username,
        Boolean tls,
        boolean credentialConfigured,
        String revision,
        String sourceRevision) {}
