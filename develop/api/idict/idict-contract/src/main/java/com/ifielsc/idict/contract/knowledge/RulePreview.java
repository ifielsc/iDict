// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.contract.knowledge;

import java.util.List;

public record RulePreview(String revision, List<Match> matches) {
    public record Match(
            String objectId,
            String objectName,
            String categoryId,
            String origin,
            String ruleId,
            String previousCategoryId) {}
}
