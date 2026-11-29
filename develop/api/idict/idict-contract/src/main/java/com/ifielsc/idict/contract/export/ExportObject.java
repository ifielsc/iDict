// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.contract.export;

public record ExportObject(
        String id,
        String sourceId,
        String sourceName,
        String schema,
        String objectName,
        String objectType,
        String comment) {}
