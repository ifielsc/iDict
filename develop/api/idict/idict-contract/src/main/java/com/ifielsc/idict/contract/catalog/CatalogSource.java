// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.contract.catalog;

import java.util.List;

public record CatalogSource(
        String id,
        String name,
        String databaseType,
        String schemaKey,
        boolean enabled,
        long objectCount,
        List<String> actions) {}
