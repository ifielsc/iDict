// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.contract.export;

import java.util.List;

public record ExportPreview(
        int objectCount, boolean packaged, List<Source> sources, DdlReport ddl) {
    public record Source(String id, String name, int objectCount, int tables, int views) {}
}
