// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.infra.entity;

import java.time.LocalDateTime;

public record NoteRow(
        Long id,
        Long sourceId,
        String resourceKey,
        String columnKey,
        String commentMode,
        String commentOverride,
        String description,
        String updateFrequency,
        LocalDateTime businessUpdatedAt,
        Long rowRevision,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        String fieldLabelOverride,
        String fieldRemarkOverride,
        Integer fieldPairSet,
        Boolean visibleToUsers) {}
