// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.infra.entity;

public record ColumnRow(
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
        String propertiesJson) {}
