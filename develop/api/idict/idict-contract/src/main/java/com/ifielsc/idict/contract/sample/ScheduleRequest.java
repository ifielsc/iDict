// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.contract.sample;

public record ScheduleRequest(String taskType, String cron, Boolean enabled, String revision) {}
