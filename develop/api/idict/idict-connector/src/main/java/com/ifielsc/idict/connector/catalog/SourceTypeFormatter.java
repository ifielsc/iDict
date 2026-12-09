// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.connector.catalog;

import com.ifielsc.idict.spi.ColumnTypeFormatter;
import com.ifielsc.idict.spi.DatabaseType;
import com.ifielsc.idict.spi.MetadataSnapshot;

import java.util.Locale;

/** Formats source declarations without changing stored metadata or fingerprints. */
public final class SourceTypeFormatter implements ColumnTypeFormatter {
    @Override
    public String format(DatabaseType source, MetadataSnapshot.Column c) {
        String raw = c.rawType() == null ? "" : c.rawType().strip();
        if (raw.contains("(")) return raw;
        String type = raw.toLowerCase(Locale.ROOT);
        if ("true".equals(c.properties().get("is_user_defined"))
                || "1".equals(c.properties().get("is_user_defined"))) return raw;
        if (source == DatabaseType.ORACLE && type.matches("varchar2|nvarchar2|char|nchar")) {
            boolean national = type.startsWith("n");
            String semantics = c.properties().get("char_used");
            String length =
                    national || "C".equals(semantics) ? c.properties().get("char_length") : null;
            if (length == null && c.length() != null && c.length() > 0)
                length = c.length().toString();
            if (length == null || !length.matches("[1-9][0-9]*")) return raw;
            return raw
                    + "("
                    + length
                    + (national
                            ? ""
                            : "C".equals(semantics)
                                    ? " CHAR"
                                    : "B".equals(semantics) ? " BYTE" : "")
                    + ")";
        }
        if (type.matches("n?varchar2?|n?char|character varying|character|varbinary|binary|raw")
                && c.length() != null) {
            if (source == DatabaseType.SQLSERVER
                    && c.length() == -1
                    && type.matches("n?varchar|varbinary")) return raw + "(MAX)";
            if (c.length() > 0) return raw + "(" + c.length() + ")";
        }
        if (type.matches("number|numeric|decimal")) {
            if (c.precision() != null)
                return raw + "(" + c.precision() + (c.scale() == null ? "" : "," + c.scale()) + ")";
            if (source == DatabaseType.ORACLE && type.equals("number") && c.scale() != null)
                return raw + "(*," + c.scale() + ")";
        }
        if (type.equals("float")
                && c.precision() != null
                && (source == DatabaseType.ORACLE || source == DatabaseType.SQLSERVER))
            return raw + "(" + c.precision() + ")";
        var temporal =
                java.util.regex.Pattern.compile(
                                "(?i)^(timestamp|datetime2|datetimeoffset|datetime|time)(.*)$")
                        .matcher(raw);
        if (temporal.matches()) {
            Integer scale = c.scale();
            String precision = c.properties().get("datetime_precision");
            if (precision != null && precision.matches("[0-9]")) scale = Integer.valueOf(precision);
            if (scale != null && !(source == DatabaseType.SQLSERVER && type.equals("datetime")))
                return temporal.group(1) + "(" + scale + ")" + temporal.group(2);
        }
        return raw;
    }
}
