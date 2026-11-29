// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.contract.user;

public record UserProfileDTO(
        String id,
        String loginName,
        String displayName,
        String department,
        String phone,
        String email,
        String locale,
        String revision) {}
