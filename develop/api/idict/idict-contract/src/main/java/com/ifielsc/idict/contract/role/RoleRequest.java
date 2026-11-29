// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.contract.role;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RoleRequest(
        @NotBlank @Pattern(regexp = "[A-Z][A-Z0-9_]{2,63}") String code,
        @NotBlank @Size(max = 128) String name,
        @NotNull Boolean enabled,
        String revision) {}
