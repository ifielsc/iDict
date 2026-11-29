// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.contract.catalog;

public record ObjectSummary(
        String id,
        String sourceId,
        String resourceKey,
        String catalog,
        String schema,
        String objectType,
        String objectName,
        String routineSignature,
        String sourceComment,
        String definitionStatus,
        String updatedAt,
        String effectiveComment) {
    public ObjectSummary(
            String id,
            String sourceId,
            String resourceKey,
            String catalog,
            String schema,
            String objectType,
            String objectName,
            String routineSignature,
            String sourceComment,
            String definitionStatus,
            String updatedAt) {
        this(
                id,
                sourceId,
                resourceKey,
                catalog,
                schema,
                objectType,
                objectName,
                routineSignature,
                sourceComment,
                definitionStatus,
                updatedAt,
                sourceComment);
    }
}
