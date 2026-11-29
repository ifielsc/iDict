// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.contract.source;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record SourceRequest(
        @NotBlank @Size(max = 128) String name,
        @NotNull Boolean enabled,
        @NotBlank String databaseType,
        @NotBlank @Size(max = 253) String host,
        @NotNull Integer port,
        @NotBlank @Size(max = 128) String databaseName,
        @NotBlank @Size(max = 128) String schemaName,
        @NotBlank @Size(max = 128) String username,
        @NotBlank String credentialAction,
        @Size(max = 1024) String password,
        @NotNull Boolean tls,
        String revision) {
    @Override
    public String toString() {
        return "SourceRequest[redacted]";
    }
}
