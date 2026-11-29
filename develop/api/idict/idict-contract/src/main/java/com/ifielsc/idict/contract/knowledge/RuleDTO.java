// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.contract.knowledge;

public record RuleDTO(
        String id,
        String name,
        int priority,
        boolean enabled,
        RuleCondition condition,
        String categoryId,
        String revision) {}
