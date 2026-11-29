// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.infra.entity;

public record ReadAccountRow(Long sourceId, String username, String credentialCipher) {
    @Override
    public String toString() {
        return "ReadAccountRow[redacted]";
    }
}
