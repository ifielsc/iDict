// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.infra.entity;

import java.time.LocalDateTime;

public record CategoryRow(
        Long id,
        Long sourceId,
        Long parentId,
        String name,
        Integer sortOrder,
        Long rowRevision,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {}
