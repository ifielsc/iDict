// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.contract.sample;

public record SampleConfigRequest(
        String accountMode,
        String storeType,
        String username,
        String credentialAction,
        String password,
        String revision,
        String sourceRevision) {
    public void rejectUnknown(String name, Object value) {
        throw new IllegalArgumentException("Unsupported reading-account field");
    }

    @Override
    public String toString() {
        return "SampleConfigRequest[accountMode=" + accountMode + ", credentials=REDACTED]";
    }
}
