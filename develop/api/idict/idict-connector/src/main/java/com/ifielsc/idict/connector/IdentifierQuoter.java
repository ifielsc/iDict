// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.connector;

import com.ifielsc.idict.spi.DatabaseType;

/** Quotes a single identifier, never an SQL expression or a qualified path. */
public final class IdentifierQuoter {
    private IdentifierQuoter() {}

    public static String quote(DatabaseType type, String name) {
        if (name == null || name.isBlank() || name.indexOf(0) >= 0)
            throw new IllegalArgumentException("Invalid identifier");
        return switch (type) {
            case MYSQL -> "`" + name.replace("`", "``") + "`";
            case SQLSERVER -> "[" + name.replace("]", "]]") + "]";
            default -> "\"" + name.replace("\"", "\"\"") + "\"";
        };
    }
}
