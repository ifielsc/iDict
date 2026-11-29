// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.infra.entity;

/** Search reads only names and effective-comment inputs, never rich descriptions or sample data. */
public record SearchFieldRow(
        Long objectId,
        String name,
        String sourceComment,
        String commentMode,
        String commentOverride,
        String fieldLabelOverride,
        String fieldRemarkOverride,
        Integer fieldPairSet) {}
