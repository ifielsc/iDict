// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.contract.knowledge;

public record NoteDTO(
        String columnKey,
        String commentMode,
        String commentOverride,
        String effectiveComment,
        String description,
        String updateFrequency,
        String businessUpdatedAt,
        String revision,
        String editedAt,
        String fieldLabel,
        String fieldRemark,
        String sourceComment,
        String parseStatus,
        String sourceFieldLabel,
        String sourceFieldRemark,
        Boolean visibleToUsers) {
    public NoteDTO(
            String columnKey,
            String commentMode,
            String commentOverride,
            String effectiveComment,
            String description,
            String updateFrequency,
            String businessUpdatedAt,
            String revision,
            String editedAt) {
        this(
                columnKey,
                commentMode,
                commentOverride,
                effectiveComment,
                description,
                updateFrequency,
                businessUpdatedAt,
                revision,
                editedAt,
                null,
                null,
                null,
                null,
                null,
                null,
                columnKey == null ? true : null);
    }
}
