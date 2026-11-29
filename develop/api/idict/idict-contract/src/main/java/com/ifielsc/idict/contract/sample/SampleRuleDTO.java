// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.contract.sample;

public record SampleRuleDTO(
        String id,
        String name,
        Integer priority,
        Boolean enabled,
        com.ifielsc.idict.contract.knowledge.RuleCondition condition,
        SampleAction action,
        String revision) {}
