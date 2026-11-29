// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.contract.audit;

public record AuditDTO(
        String id,
        String actorId,
        String actorName,
        String action,
        String targetType,
        String targetId,
        String targetName,
        String sourceId,
        String sourceName,
        String occurredAt,
        String resultCode,
        String summary,
        String traceId,
        String targetKind,
        String resultGroup) {}
