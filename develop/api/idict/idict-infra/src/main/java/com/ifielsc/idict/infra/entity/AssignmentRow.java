// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.infra.entity;

import java.time.LocalDateTime;

public record AssignmentRow(
        Long id,
        Long sourceId,
        String resourceKey,
        Long categoryId,
        String assignmentOrigin,
        Long rowRevision,
        LocalDateTime updatedAt) {}
