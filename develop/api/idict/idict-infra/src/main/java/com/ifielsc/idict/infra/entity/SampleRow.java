// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.infra.entity;

import java.time.LocalDateTime;

public record SampleRow(
        Long id,
        Long sourceId,
        String resourceKey,
        String storeType,
        String schemaHash,
        String ruleHash,
        LocalDateTime sampledAt,
        Integer rowCount,
        String status,
        String payload,
        String errorCode) {}
