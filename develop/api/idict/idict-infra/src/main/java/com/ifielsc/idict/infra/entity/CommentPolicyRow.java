// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.infra.entity;

public record CommentPolicyRow(
        Long sourceId, String parseType, String ruleText, Long rowRevision) {}
