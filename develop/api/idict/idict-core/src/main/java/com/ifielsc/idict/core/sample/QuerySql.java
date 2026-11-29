// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.sample;

import com.ifielsc.idict.spi.DatabaseType;

/** Normalizes one interactive query terminator before the unchanged read-only planner. */
public final class QuerySql {
    private QuerySql() {}

    public static String withoutTerminator(String sql, DatabaseType dialect) {
        if (sql == null || sql.length() > 16384) return sql;
        int end = sql.length();
        while (end > 0 && " \t\r\n".indexOf(sql.charAt(end - 1)) >= 0) end--;
        if (end == 0 || sql.charAt(end - 1) != ';') return sql;
        char quote = 0;
        for (int i = 0; i < end - 1; i++) {
            char ch = sql.charAt(i);
            if (quote != 0) {
                if (ch == quote) {
                    if (i + 1 < end - 1 && sql.charAt(i + 1) == quote) i++;
                    else quote = 0;
                }
            } else if (ch == '\'' || ch == '"' || (dialect == DatabaseType.MYSQL && ch == '`'))
                quote = ch;
            else if (dialect == DatabaseType.SQLSERVER && ch == '[') quote = ']';
        }
        return quote == 0 ? sql.substring(0, end - 1) : sql;
    }
}
