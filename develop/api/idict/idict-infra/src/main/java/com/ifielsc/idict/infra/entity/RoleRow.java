// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.infra.entity;

import java.time.LocalDateTime;

public record RoleRow(
        Long id,
        String code,
        String name,
        Boolean enabled,
        Boolean systemAdmin,
        Long rowRevision,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {}
