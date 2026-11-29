// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.infra.entity;

import java.time.LocalDateTime;

public record ExportRow(
        Long id,
        Long requestedBy,
        String format,
        String locale,
        String status,
        String requestJson,
        String manifestJson,
        String policyVersion,
        Integer objectCount,
        LocalDateTime startedAt,
        LocalDateTime finishedAt,
        LocalDateTime expiresAt,
        String errorCode,
        String storageKey) {}
