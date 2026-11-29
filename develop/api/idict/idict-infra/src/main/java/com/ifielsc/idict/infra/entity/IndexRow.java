// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.infra.entity;

public record IndexRow(
        Long id,
        String name,
        Boolean uniqueFlag,
        String method,
        String predicate,
        String propertiesJson) {}
