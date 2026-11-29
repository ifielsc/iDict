// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.infra.entity;

public record ConstraintRow(
        Long id,
        String name,
        String kind,
        String expression,
        String referenceJson,
        String updateRule,
        String deleteRule) {}
