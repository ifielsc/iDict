// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.spi;

import java.util.List;
import java.util.Map;

public record MetadataSnapshot(List<DbObject> objects) {
    public record DbObject(
            ObjectIdentity identity,
            String comment,
            String definition,
            String definitionStatus,
            Map<String, String> properties,
            List<Column> columns,
            List<Constraint> constraints,
            List<Index> indexes,
            List<Parameter> parameters,
            List<Dependency> dependencies) {}

    public record Column(
            String name,
            Integer ordinal,
            String rawType,
            String normalizedType,
            Long length,
            Integer precision,
            Integer scale,
            Boolean nullable,
            String defaultExpr,
            String identityExpr,
            String comment,
            Map<String, String> properties) {}

    public record Constraint(
            String name,
            String kind,
            String expression,
            ObjectIdentity reference,
            String updateRule,
            String deleteRule,
            List<ConstraintColumn> columns) {}

    public record ConstraintColumn(
            Integer ordinal, String columnName, String referencedColumnName) {}

    public record Index(
            String name,
            Boolean uniqueFlag,
            String method,
            String predicate,
            Map<String, String> properties,
            List<IndexColumn> columns) {}

    public record IndexColumn(
            Integer ordinal,
            String columnName,
            String expression,
            String direction,
            Boolean includedFlag) {}

    public record Parameter(
            Integer ordinal, String name, String mode, String rawType, String defaultExpr) {}

    public record Dependency(String referencedLocator, String kind) {}
}
