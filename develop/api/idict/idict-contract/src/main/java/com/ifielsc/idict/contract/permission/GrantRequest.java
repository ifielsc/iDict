// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.contract.permission;

public record GrantRequest(
        String action,
        String effect,
        String scopeType,
        String sourceId,
        String schemaKey,
        String resourceKey,
        String revision) {}
