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
        List<Issue> issues) {
    public record Issue(
            String object, String member, String code, String severity, String message) {}
}
