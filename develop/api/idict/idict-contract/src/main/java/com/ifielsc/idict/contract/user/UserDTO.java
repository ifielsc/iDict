// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.contract.user;

import java.util.List;

public record UserDTO(
        String id,
        String loginName,
        boolean enabled,
        String locale,
        List<String> roleIds,
        String revision,
        String createdAt,
        String updatedAt,
        String displayName,
        String department,
        String phone,
        String email,
        String remark) {}
