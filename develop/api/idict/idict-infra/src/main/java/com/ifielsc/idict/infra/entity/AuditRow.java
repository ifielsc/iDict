// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.infra.entity;

import java.time.LocalDateTime;

public record AuditRow(
        Long id,
        Long actorId,
        String action,
        Long targetId,
        LocalDateTime occurredAt,
        String resultCode,
        String summary,
        String targetType,
        Long sourceId,
        String sourceName,
        String traceId,
        String actorName,
        String targetName) {}
