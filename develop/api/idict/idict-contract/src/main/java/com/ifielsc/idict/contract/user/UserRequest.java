// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.contract.user;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record UserRequest(
        @NotBlank @Size(max = 64) String loginName,
        @Size(max = 72) String password,
        @NotNull Boolean enabled,
        String locale,
        @NotNull @Size(max = 50) List<String> roleIds,
        String revision,
        @Size(max = 128) String displayName,
        @Size(max = 128) String department,
        @Size(max = 32) String phone,
        @Size(max = 254) String email,
        @Size(max = 1000) String remark) {
    public UserRequest(
            String loginName,
            String password,
            Boolean enabled,
            String locale,
            List<String> roleIds,
            String revision) {
        this(loginName, password, enabled, locale, roleIds, revision, null, null, null, null, null);
    }

    @Override
    public String toString() {
        return "UserRequest[redacted]";
    }
}
