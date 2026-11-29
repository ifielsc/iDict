// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.contract.knowledge;

public record NoteRequest(
        String commentMode,
        String commentOverride,
        String description,
        String updateFrequency,
        String businessUpdatedAt,
        String revision,
        String fieldLabel,
        String fieldRemark,
        Boolean visibleToUsers) {
    public NoteRequest(
            String commentMode,
            String commentOverride,
            String description,
            String updateFrequency,
            String businessUpdatedAt,
            String revision,
            String fieldLabel,
            String fieldRemark) {
        this(
                commentMode,
                commentOverride,
                description,
                updateFrequency,
                businessUpdatedAt,
                revision,
                fieldLabel,
                fieldRemark,
                null);
    }

    public NoteRequest(
            String commentMode,
            String commentOverride,
            String description,
            String updateFrequency,
            String businessUpdatedAt,
            String revision) {
        this(
                commentMode,
                commentOverride,
                description,
                updateFrequency,
                businessUpdatedAt,
                revision,
                null,
                null);
    }
}
