// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.infra.entity;

import java.time.LocalDateTime;

public record SampleRuleRow(
        Long id,
        Long sourceId,
        String name,
        Integer priority,
        Boolean enabled,
        String conditionJson,
        String actionJson,
        Long rowRevision,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {}
