// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.contract.user;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Self-service fields only; department, notes and access remain administrator-managed. */
public record UserProfileRequest(
        @Size(max = 128) String displayName,
        @Size(max = 32) String phone,
        @Size(max = 254) String email,
        String locale,
        @NotBlank String revision) {
    @Override
    public String toString() {
        return "UserProfileRequest[redacted]";
    }
}
