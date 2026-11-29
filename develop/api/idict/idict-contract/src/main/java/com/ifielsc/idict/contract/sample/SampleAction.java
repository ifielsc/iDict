// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.contract.sample;

import java.util.List;
import java.util.Map;

public record SampleAction(
        Integer rowLimit,
        List<String> columns,
        List<Filter> filters,
        List<Order> orderBy,
        String method,
        String customSql,
        List<QueryParameter> parameters,
        Map<String, String> masks) {
    public record Filter(String column, String operator, QueryParameter value) {}

    public record Order(String column, Boolean descending) {}
}
