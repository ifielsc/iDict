// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.spi;

public record ReadScope(
        String catalog,
        String schema,
        int maxObjects,
        int maxRows,
        long maxBytes,
        int timeoutSeconds,
        java.time.Duration collectionTimeout) {
    public ReadScope(
            String catalog,
            String schema,
            int maxObjects,
            int maxRows,
            long maxBytes,
            int timeoutSeconds) {
        this(
                catalog,
                schema,
                maxObjects,
                maxRows,
                maxBytes,
                timeoutSeconds,
                java.time.Duration.ofMinutes(3));
    }
}
