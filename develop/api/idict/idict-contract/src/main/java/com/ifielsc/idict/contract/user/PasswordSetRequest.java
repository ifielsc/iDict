// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.contract.user;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PasswordSetRequest(
        @NotBlank @Size(max = 72) String newPassword,
        @NotBlank @Size(max = 72) String confirmation,
        @NotBlank String revision) {
    @Override
    public String toString() {
        return "PasswordSetRequest[redacted]";
    }
}
