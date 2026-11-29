// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.contract.knowledge;

import java.util.List;

public record RuleCondition(
        List<RuleCondition> all,
        List<RuleCondition> any,
        RuleCondition not,
        String field,
        String operator,
        String value) {}
