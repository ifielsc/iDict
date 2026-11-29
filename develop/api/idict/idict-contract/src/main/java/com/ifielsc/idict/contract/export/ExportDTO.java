// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.contract.export;

public record ExportDTO(
        String id,
        String format,
        String locale,
        String status,
        String startedAt,
        String finishedAt,
        String expiresAt,
        String errorCode,
        int objectCount,
        String filename,
        Long fileSizeBytes,
        DdlReport ddl) {}
