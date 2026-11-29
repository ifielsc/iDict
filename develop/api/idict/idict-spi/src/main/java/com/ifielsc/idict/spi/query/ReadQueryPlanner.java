// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.spi.query;

import com.ifielsc.idict.spi.DatabaseType;

import java.util.List;
import java.util.function.Function;

public interface ReadQueryPlanner {
    QueryPlan plan(
            String sql,
            List<QueryPlan.Parameter> parameters,
            DatabaseType logicalType,
            DatabaseType targetType,
            List<QueryTable> tables);

    /** Resolve fields only after an authorized identity has been unambiguously matched. */
    default QueryPlan planLazy(
            String sql,
            List<QueryPlan.Parameter> parameters,
            DatabaseType logicalType,
            DatabaseType targetType,
            List<QueryTable> identities,
            Function<QueryTable, QueryTable> materialize) {
        return plan(
                sql,
                parameters,
                logicalType,
                targetType,
                identities.stream().map(materialize).toList());
    }

    /** DDL may intentionally resolve unqualified names when executed in the target session. */
    default QueryPlan planDdl(
            String sql,
            List<QueryPlan.Parameter> parameters,
            DatabaseType logicalType,
            DatabaseType targetType,
            List<QueryTable> tables) {
        return plan(sql, parameters, logicalType, targetType, tables);
    }

    String quote(DatabaseType type, String identifier);
}
