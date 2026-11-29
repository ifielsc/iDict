// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.spi.query;

import java.util.List;

public record QueryTable(
        String resourceKey,
        String catalog,
        String schema,
        String name,
        String targetCatalog,
        String targetSchema,
        String targetName,
        List<Column> columns) {
    public record Column(String name, String normalizedType, String policy) {}
}
