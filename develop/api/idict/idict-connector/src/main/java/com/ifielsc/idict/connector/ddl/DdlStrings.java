// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.connector.ddl;

import com.ifielsc.idict.spi.DatabaseType;
import com.ifielsc.idict.spi.MetadataSnapshot;

import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Character capacity is measured in source units before selecting a target declaration. */
final class DdlStrings {
    private DdlStrings() {}

    static String map(
            DatabaseType source,
            DatabaseType target,
            MetadataSnapshot.Column c,
            String raw,
            boolean unicode,
            List<String> warnings) {
        String grammar =
                switch (source) {
                    case MYSQL -> "(?:char|varchar)(?:\\([0-9]+\\))?|(?:tiny|medium|long)?text";
                    case POSTGRESQL ->
                            "(?:character varying|varchar|character|char)(?:\\([0-9]+\\))?|text";
                    case ORACLE ->
                            "(?:n?char|n?varchar2?)(?:\\([0-9]+(?: char| byte)?\\))?|n?clob|long";
                    case SQLSERVER -> "(?:n?char|n?varchar)(?:\\((?:[0-9]+|max)\\))?|n?text";
                };
        if (!raw.matches(grammar))
            throw new StandardDdlExporter.Rejected("TYPE_UNSUPPORTED", c.name());
        boolean fixed = raw.matches("(?:n?char|character)(?:\\(.*\\))?");
        boolean national =
                (source == DatabaseType.SQLSERVER || source == DatabaseType.ORACLE)
                        && raw.matches("n(?:char|varchar2?|text|clob)(?:\\(.*\\))?");
        boolean large = raw.matches("(?:tiny|medium|long)?text|ntext|n?clob|long");
        Long n = c.length();
        if (source == DatabaseType.ORACLE && !large) {
            String chars = c.properties().get("char_length");
            if (chars != null && chars.matches("[1-9][0-9]{0,8}")) n = Long.valueOf(chars);
        }
        if (!large && (n == null || n == -1)) {
            large =
                    source == DatabaseType.POSTGRESQL && raw.matches("varchar|character varying")
                            || source == DatabaseType.SQLSERVER && Long.valueOf(-1).equals(n);
            if (!large) throw new StandardDdlExporter.Rejected("TYPE_LOSSY", c.name());
        }
        boolean useNational = target == DatabaseType.ORACLE && (unicode || national);
        if (target != DatabaseType.MYSQL)
            warnings.add(useNational ? "TYPE_NATIONAL_CHARSET" : "TYPE_CHARACTERSET_REVIEW");
        if (large) {
            capacity(source, target, raw, warnings);
            return text(target, useNational);
        }
        if (n == null || n < 1 || n > Integer.MAX_VALUE)
            throw new StandardDdlExporter.Rejected("TYPE_LOSSY", c.name());
        long units = n;
        if (target == DatabaseType.SQLSERVER || useNational) {
            // UTF-16 and Oracle's national encodings may use two units for a code point.
            // Existing national declarations already count those units. Byte-limited
            // source strings cannot require more UTF-16 units than their byte budget.
            boolean byteBudget =
                    source == DatabaseType.SQLSERVER && !national
                            || source == DatabaseType.ORACLE
                                    && "B".equals(c.properties().get("char_used"));
            String charset =
                    c.properties().getOrDefault("character_set_name", "").toLowerCase(Locale.ROOT);
            boolean bmp =
                    source == DatabaseType.MYSQL
                            && Set.of("ascii", "latin1", "utf8", "utf8mb3", "ucs2", "gbk", "gb2312")
                                    .contains(charset);
            if (!national && !byteBudget && !bmp) units *= 2;
            if (fixed && units != n) warnings.add("TYPE_STORAGE_CHANGED");
            if (units != n || source != target) warnings.add("TYPE_LENGTH_SEMANTICS");
        } else if (national
                || source == DatabaseType.ORACLE && "B".equals(c.properties().get("char_used"))) {
            warnings.add("TYPE_LENGTH_SEMANTICS");
        }
        long fixedLimit =
                switch (target) {
                    case MYSQL -> 255;
                    case POSTGRESQL -> 10485760;
                    case ORACLE -> useNational ? 666 : 500;
                    case SQLSERVER -> 4000;
                };
        long variableLimit =
                switch (target) {
                    case MYSQL -> 16383;
                    case POSTGRESQL -> 10485760;
                    case ORACLE -> useNational ? 1333 : 1000;
                    case SQLSERVER -> 4000;
                };
        String sql;
        if (fixed && units <= fixedLimit) {
            sql =
                    (target == DatabaseType.SQLSERVER || useNational ? "NCHAR" : "CHAR")
                            + "("
                            + units
                            + (target == DatabaseType.ORACLE && !useNational ? " CHAR" : "")
                            + ")";
        } else if (units <= variableLimit) {
            if (fixed) warnings.add("TYPE_STORAGE_CHANGED");
            sql =
                    (target == DatabaseType.ORACLE
                                    ? useNational ? "NVARCHAR2" : "VARCHAR2"
                                    : target == DatabaseType.SQLSERVER ? "NVARCHAR" : "VARCHAR")
                            + "("
                            + units
                            + (target == DatabaseType.ORACLE && !useNational ? " CHAR" : "")
                            + ")";
        } else {
            warnings.add("TYPE_STORAGE_CHANGED");
            sql = target == DatabaseType.MYSQL ? mysqlText(n * 4) : text(target, useNational);
            if (target == DatabaseType.MYSQL && n * 4 > 4294967295L
                    || target == DatabaseType.POSTGRESQL && n * 4 > 1073741823L
                    || target == DatabaseType.SQLSERVER && units * 2 > 2147483647L)
                warnings.add("TYPE_CAPACITY_REVIEW");
        }
        if (target == DatabaseType.ORACLE && !sql.contains("CLOB"))
            warnings.add("TYPE_EMPTY_STRING_NULL");
        return sql;
    }

    private static void capacity(
            DatabaseType source, DatabaseType target, String raw, List<String> warnings) {
        // Known small source text capacities fit all targets. Oracle LOBs and LONGTEXT
        // can exceed PostgreSQL/SQL Server limits; keep that material warning.
        if (target == DatabaseType.ORACLE) return;
        if (target == DatabaseType.MYSQL && source != DatabaseType.ORACLE) {
            if (source == DatabaseType.SQLSERVER
                    && (raw.equals("text") || raw.startsWith("varchar")))
                warnings.add("TYPE_CAPACITY_REVIEW");
            return;
        }
        if (source == DatabaseType.MYSQL && Set.of("tinytext", "text", "mediumtext").contains(raw))
            return;
        if (source == DatabaseType.POSTGRESQL && target == DatabaseType.SQLSERVER) return;
        warnings.add("TYPE_CAPACITY_REVIEW");
    }

    private static String mysqlText(long bytes) {
        if (bytes <= 65535) return "TEXT";
        if (bytes <= 16777215) return "MEDIUMTEXT";
        return "LONGTEXT";
    }

    private static String text(DatabaseType target, boolean national) {
        return switch (target) {
            case MYSQL -> "LONGTEXT";
            case POSTGRESQL -> "TEXT";
            case ORACLE -> national ? "NCLOB" : "CLOB";
            case SQLSERVER -> "NVARCHAR(MAX)";
        };
    }
}
