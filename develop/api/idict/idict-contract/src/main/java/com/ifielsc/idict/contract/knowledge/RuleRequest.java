// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.contract.knowledge;

public record RuleRequest(
        String name,
        Integer priority,
        Boolean enabled,
        RuleCondition condition,
        String categoryId,
        String revision) {}
