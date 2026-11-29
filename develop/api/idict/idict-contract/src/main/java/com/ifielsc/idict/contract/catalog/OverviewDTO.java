// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.contract.catalog;

import java.util.List;

public record OverviewDTO(
        long sourceCount,
        long tableCount,
        long viewCount,
        long fieldCount,
        long sampledObjectCount,
        long sampleEligibleCount,
        long uncategorizedCount,
        List<Source> sources,
        List<Task> recentTasks,
        List<Task> attentionTasks) {
    public record Source(String id, String name, long uncategorizedCount) {}

    public record Task(
            String id,
            String sourceId,
            String sourceName,
            String taskType,
            String status,
            String finishedAt) {}
}
