// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.infra.entity;

import java.time.LocalDateTime;

public record ScheduleRow(
        Long id,
        Long sourceId,
        String taskType,
        String cron,
        Boolean enabled,
        Long requestedBy,
        Long rowRevision,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {}
