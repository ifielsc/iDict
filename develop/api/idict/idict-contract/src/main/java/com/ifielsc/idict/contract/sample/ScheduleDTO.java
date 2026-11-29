// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.contract.sample;

public record ScheduleDTO(
        String id,
        String taskType,
        String cron,
        boolean enabled,
        String nextRunAt,
        String revision) {}
