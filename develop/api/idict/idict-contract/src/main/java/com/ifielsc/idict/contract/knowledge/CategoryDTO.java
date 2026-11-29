// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.contract.knowledge;

public record CategoryDTO(
        String id,
        String parentId,
        String name,
        int sortOrder,
        String revision,
        long objectCount) {}
