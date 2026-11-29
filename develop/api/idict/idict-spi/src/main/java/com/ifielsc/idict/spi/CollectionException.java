// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.spi;

public final class CollectionException extends RuntimeException {
    private final String code;

    public CollectionException(String code) {
        super(code);
        this.code = code;
    }

    public String code() {
        return code;
    }

    public CollectionException(String code, java.sql.SQLException cause) {
        // Keep only machine diagnostics; the original driver message may contain source data.
        super(
                code,
                new java.sql.SQLException(
                        "Source operation failed",
                        cause.getSQLState() != null
                                        && cause.getSQLState().matches("[A-Za-z0-9]{2,5}")
                                ? cause.getSQLState()
                                : null,
                        cause.getErrorCode()));
        this.code = code;
    }
}
