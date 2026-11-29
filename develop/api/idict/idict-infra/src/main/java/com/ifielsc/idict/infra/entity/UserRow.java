// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.infra.entity;

import java.time.LocalDateTime;

public record UserRow(
        Long id,
        String loginName,
        String passwordHash,
        Boolean enabled,
        String locale,
        Long authVersion,
        Long rowRevision,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        String displayName,
        String department,
        String phone,
        String email,
        String remark) {
    @Override
    public String toString() {
        return "UserRow[id=" + id + "]";
    }
}
