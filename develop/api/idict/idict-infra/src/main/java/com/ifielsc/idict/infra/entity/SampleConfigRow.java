// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.infra.entity;

import java.time.LocalDateTime;

public record SampleConfigRow(
        Long sourceId,
        String accountMode,
        String storeType,
        Long rowRevision,
        LocalDateTime updatedAt) {}
