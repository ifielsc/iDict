// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.infra.entity;

import java.time.LocalDateTime;

public record TaskRow(
        Long id,
        Long sourceId,
        Long requestedBy,
        String status,
        LocalDateTime startedAt,
        LocalDateTime finishedAt,
        Integer totalCount,
        Integer successCount,
        Integer failureCount,
        Integer addedCount,
        Integer changedCount,
        Integer deletedCount,
        String errorCode,
        String warningCode,
        String diffLogRef,
        String taskType,
        String triggerType) {
    @org.apache.ibatis.annotations.AutomapConstructor
    public TaskRow {}

    public TaskRow(
            Long id,
            Long sourceId,
            Long requestedBy,
            String status,
            LocalDateTime startedAt,
            LocalDateTime finishedAt,
            Integer totalCount,
            Integer successCount,
            Integer failureCount,
            Integer addedCount,
            Integer changedCount,
            Integer deletedCount,
            String errorCode,
            String warningCode,
            String diffLogRef) {
        this(
                id,
                sourceId,
                requestedBy,
                status,
                startedAt,
                finishedAt,
                totalCount,
                successCount,
                failureCount,
                addedCount,
                changedCount,
                deletedCount,
                errorCode,
                warningCode,
                diffLogRef,
                "METADATA_SYNC",
                "MANUAL");
    }
}
