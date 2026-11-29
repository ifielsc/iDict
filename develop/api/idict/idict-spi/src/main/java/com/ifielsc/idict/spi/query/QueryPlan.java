// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.spi.query;

import java.util.List;
import java.util.Set;

public record QueryPlan(
        String sql,
        List<Parameter> parameters,
        Set<String> resourceKeys,
        List<QueryTable> tables,
        List<ColumnOrigin> columnOrigins) {
    public QueryPlan(
            String sql,
            List<Parameter> parameters,
            Set<String> resourceKeys,
            List<QueryTable> tables) {
        this(sql, parameters, resourceKeys, tables, List.of());
    }

    /** Ordinal-aligned source field; null members mean a computed or mixed-origin result. */
    public record ColumnOrigin(String resourceKey, String columnName) {}

    public record Parameter(String type, String value) {}
}
