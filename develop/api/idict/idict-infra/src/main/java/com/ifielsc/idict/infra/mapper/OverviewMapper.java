// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.infra.mapper;

import java.time.LocalDateTime;
import java.util.List;

public interface OverviewMapper {
    record Counts(long tableCount, long viewCount, long fieldCount) {}

    record Source(Long id, String name, long uncategorizedCount) {}

    record Task(
            Long id,
            Long sourceId,
            String sourceName,
            String taskType,
            String status,
            LocalDateTime finishedAt) {}

    record Sample(
            Long objectId, Long sourceId, String storeType, String ruleHash, String reference) {}

    Counts counts();

    long sampleViewCount();

    List<Source> sources();

    List<Task> recentTasks();

    List<Task> attentionTasks();

    List<Sample> samples();

    String redisReference(long objectId);
}
