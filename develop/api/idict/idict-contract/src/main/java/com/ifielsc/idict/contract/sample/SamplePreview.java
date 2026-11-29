// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.contract.sample;

public record SamplePreview(String revision, java.util.List<Match> matches) {
    public record Match(
            String objectId, String objectName, String ruleId, String ruleName, String state) {}
}
