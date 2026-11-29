// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.contract.role;

public record RoleDTO(
        String id,
        String code,
        String name,
        boolean enabled,
        boolean systemAdmin,
        String revision,
        String createdAt,
        String updatedAt) {}
