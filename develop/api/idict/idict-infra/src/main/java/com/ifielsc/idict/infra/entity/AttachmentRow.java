// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.infra.entity;

import java.time.LocalDateTime;

public record AttachmentRow(
        Long id,
        Long sourceId,
        String ownerResourceKey,
        String storageKey,
        String mimeType,
        Long sizeBytes,
        String originalName,
        LocalDateTime createdAt) {}
