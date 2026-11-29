// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.infra.entity;

import java.time.LocalDateTime;

public record MetaObjectRow(
        Long id,
        Long sourceId,
        String resourceKey,
        String identityJson,
        String catalogName,
        String schemaName,
        String objectType,
        String objectName,
        String routineSignature,
        String sourceComment,
        String definitionText,
        String definitionStatus,
        String structureHash,
        String propertiesJson,
        LocalDateTime updatedAt) {}
