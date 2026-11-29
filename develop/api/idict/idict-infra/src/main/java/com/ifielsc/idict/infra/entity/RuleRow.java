// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.infra.entity;

import java.time.LocalDateTime;

public record RuleRow(
        Long id,
        Long sourceId,
        String kind,
        String name,
        Integer priority,
        Boolean enabled,
        String conditionJson,
        Long categoryId,
        Long rowRevision,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {}
