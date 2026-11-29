// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.contract.sync;

public record TaskDTO(
        String id,
        String sourceId,
        String status,
        String startedAt,
        String finishedAt,
        int totalCount,
        int successCount,
        int failureCount,
        int addedCount,
        int changedCount,
        int deletedCount,
        String errorCode,
        String warningCode,
        String taskType,
        String triggerType) {}
