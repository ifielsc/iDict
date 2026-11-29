// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.spi;

public record SourceConnection(
        DatabaseType type,
        String host,
        int port,
        String database,
        String username,
        String password,
        boolean tls,
        java.time.Duration connectTimeout,
        java.time.Duration readTimeout) {
    public SourceConnection(
            DatabaseType type,
            String host,
            int port,
            String database,
            String username,
            String password,
            boolean tls) {
        this(
                type,
                host,
                port,
                database,
                username,
                password,
                tls,
                java.time.Duration.ofSeconds(5),
                java.time.Duration.ofSeconds(30));
    }

    @Override
    public String toString() {
        return "SourceConnection[redacted]";
    }
}
