// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.infra.entity;

import java.time.LocalDateTime;

public record GrantRow(
        Long id,
        Long roleId,
        String action,
        String effect,
        String scopeType,
        Long sourceId,
        String schemaKey,
        String resourceKey,
        Long rowRevision,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {}
