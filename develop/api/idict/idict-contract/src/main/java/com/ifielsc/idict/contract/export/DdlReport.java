// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.contract.export;

import java.util.List;

public record DdlReport(
        String status,
        int objectCount,
        int exportedCount,
        int skippedCount,
        int warningCount,
        List<Issue> issues,
        List<Group> groups) {
    public DdlReport(
            String status,
            int objectCount,
            int exportedCount,
            int skippedCount,
            int warningCount,
            List<Issue> issues) {
        this(status, objectCount, exportedCount, skippedCount, warningCount, issues, List.of());
    }

    public record Group(
            String code,
            String severity,
            String message,
            String sourceFamily,
            String targetFamily,
            List<Issue> issues) {}

    public record Issue(
            String object,
            String member,
            String code,
            String severity,
            String message,
            String sourceType,
            String targetType) {
        public Issue(String object, String member, String code, String severity, String message) {
            this(object, member, code, severity, message, null, null);
        }
    }
}
