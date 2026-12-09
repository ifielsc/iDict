// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.connector.ddl;

import com.ifielsc.idict.spi.DatabaseType;
import com.ifielsc.idict.spi.MetadataSnapshot;

import java.util.Locale;
import java.util.Set;

/** Explicit built-in type/default/identity grammar; raw metadata is never appended as SQL. */
final class DdlTypes {
    private DdlTypes() {}

    static String nativeType(DatabaseType type, MetadataSnapshot.Column c) {
        String raw =
                new com.ifielsc.idict.connector.catalog.SourceTypeFormatter()
                        .format(type, c)
                        .replaceAll("\\s+", " ");
        String lower = raw.toLowerCase(Locale.ROOT);
        if (Set.of("true", "1").contains(c.properties().getOrDefault("is_user_defined", "false")))
            throw rejected("TYPE_UNSUPPORTED", c);
        if (type == DatabaseType.SQLSERVER) {
            if (lower.matches("n?varchar|n?char|varbinary|binary")) {
                if (c.length() == null || c.length() == 0 || c.length() < -1)
                    throw rejected("TYPE_LOSSY", c);
                raw += "(" + (c.length() == -1 ? "max" : c.length()) + ")";
            } else if (lower.matches("decimal|numeric")) raw += decimalArgs(c);
            else if (lower.matches("datetime2|datetimeoffset|time") && c.scale() != null)
                raw += "(" + c.scale() + ")";
            if (!raw.toLowerCase(Locale.ROOT)
                    .matches(
                            "(?:bigint|int|smallint|tinyint|bit|money|smallmoney|real|float(?:\\([0-9]+\\))?|date|datetime|smalldatetime|uniqueidentifier|xml|text|ntext|image|rowversion|timestamp|(?:decimal|numeric)\\([0-9]+,[0-9]+\\)|(?:n?varchar|n?char|varbinary|binary)\\((?:[0-9]+|max)\\)|(?:datetime2|datetimeoffset|time)(?:\\([0-7]\\))?)"))
                throw rejected("TYPE_UNSUPPORTED", c);
        } else if (type == DatabaseType.ORACLE) {
            if (lower.matches("varchar2|nvarchar2|char|nchar")) {
                String length =
                        c.properties()
                                .getOrDefault(
                                        "char_length",
                                        c.length() == null ? "" : c.length().toString());
                if (!length.matches("[1-9][0-9]*")) throw rejected("TYPE_LOSSY", c);
                raw +=
                        "("
                                + length
                                + (lower.equals("varchar2") || lower.equals("char")
                                        ? "C".equals(c.properties().get("char_used"))
                                                ? " CHAR"
                                                : " BYTE"
                                        : "")
                                + ")";
            } else if (lower.equals("number") && c.precision() != null)
                raw += "(" + c.precision() + "," + (c.scale() == null ? 0 : c.scale()) + ")";
            else if (lower.equals("raw")) raw += "(" + c.length() + ")";
            if (!raw.toLowerCase(Locale.ROOT)
                    .matches(
                            "(?:number(?:\\((?:[0-9]+|\\*)(?:,-?[0-9]+)?\\))?|float(?:\\([0-9]+\\))?|binary_float|binary_double|date|timestamp(?:\\([0-9]\\))?(?:"
                                + " with (?:local )?time zone)?|(?:n?varchar2|n?char)\\([0-9]+(?:"
                                + " (?:char|byte))?\\)|raw\\([0-9]+\\)|clob|nclob|blob|long|long"
                                + " raw|rowid|urowid(?:\\([0-9]+\\))?)"))
                throw rejected("TYPE_UNSUPPORTED", c);
        } else if (type == DatabaseType.POSTGRESQL) {
            if (lower.matches("varchar|character varying|char|character")
                    && c.length() != null
                    && c.length() > 0) raw += "(" + c.length() + ")";
            else if (lower.matches("numeric|decimal") && c.precision() != null)
                raw += decimalArgs(c);
            lower = raw.toLowerCase(Locale.ROOT);
            if (!lower.matches(
                    "(?:smallint|integer|bigint|int2|int4|int8|boolean|bool|real|double"
                        + " precision|float4|float8|money|text|bytea|uuid|json|jsonb|xml|date|inet|cidr|macaddr|macaddr8|(?:character"
                        + " varying|varchar|character|char|bit"
                        + " varying|varbit|bit)(?:\\([0-9]+\\))?|(?:numeric|decimal)(?:\\([0-9]+(?:,-?[0-9]+)?\\))?|(?:timestamp|time)(?:\\([0-6]\\))?(?:"
                        + " (?:with|without) time zone)?)(?:\\[\\])*"))
                throw rejected("TYPE_UNSUPPORTED", c);
        } else {
            if (!lower.matches(
                    "(?:tinyint|smallint|mediumint|int|integer|bigint|decimal|numeric|float|double|double"
                        + " precision|real|bit|bool|boolean|char|varchar|binary|varbinary|date|time|datetime|timestamp|year|tinytext|text|mediumtext|longtext|tinyblob|blob|mediumblob|longblob|json)(?:\\([0-9]+(?:,[0-9]+)?\\))?(?:"
                        + " unsigned)?(?: zerofill)?")) throw rejected("TYPE_UNSUPPORTED", c);
            if (lower.matches("varchar|char|varbinary|binary")) {
                if (c.length() == null || c.length() < 1) throw rejected("TYPE_LOSSY", c);
                raw += "(" + c.length() + ")";
            } else if (lower.matches("decimal|numeric")) raw += decimalArgs(c);
        }
        return raw.toUpperCase(Locale.ROOT);
    }

    private static String decimalArgs(MetadataSnapshot.Column c) {
        if (c.precision() == null
                || c.precision() < 1
                || c.scale() == null
                || c.scale() < 0
                || c.scale() > c.precision()) throw rejected("TYPE_LOSSY", c);
        return "(" + c.precision() + "," + c.scale() + ")";
    }

    static String convertFloat(
            DatabaseType source, DatabaseType target, MetadataSnapshot.Column c) {
        String raw =
                c.rawType()
                        .trim()
                        .toLowerCase(Locale.ROOT)
                        .replace(" unsigned", "")
                        .replace(" zerofill", "");
        boolean single;
        if (source == DatabaseType.MYSQL && raw.matches("float\\([0-9]+,[0-9]+\\)")) single = true;
        else if (source == DatabaseType.MYSQL && raw.matches("float(?:\\([0-9]+\\))?")) {
            int bits =
                    raw.contains("(")
                            ? Integer.parseInt(
                                    raw.substring(raw.indexOf('(') + 1, raw.length() - 1))
                            : 24;
            if (bits < 0 || bits > 53) throw rejected("TYPE_LOSSY", c);
            single = !raw.contains("(") || bits <= 24;
        } else if (Set.of("real", "float4", "binary_float").contains(raw)
                && source != DatabaseType.MYSQL) single = true;
        else if (Set.of("double", "double precision", "float8", "binary_double").contains(raw)
                || source == DatabaseType.MYSQL
                        && raw.matches("double(?: precision)?\\([0-9]+,[0-9]+\\)")) single = false;
        else if (source == DatabaseType.SQLSERVER && raw.matches("float(?:\\([0-9]+\\))?")) {
            int bits =
                    raw.contains("(")
                            ? Integer.parseInt(
                                    raw.substring(raw.indexOf('(') + 1, raw.length() - 1))
                            : c.precision() == null ? 53 : c.precision();
            if (bits < 1 || bits > 53) throw rejected("TYPE_LOSSY", c);
            single = bits <= 24;
        } else throw rejected("TYPE_LOSSY", c);
        return switch (target) {
            case MYSQL -> single ? "FLOAT" : "DOUBLE";
            case POSTGRESQL -> single ? "REAL" : "DOUBLE PRECISION";
            case SQLSERVER -> single ? "REAL" : "FLOAT(53)";
            case ORACLE -> single ? "BINARY_FLOAT" : "BINARY_DOUBLE";
        };
    }

    static boolean identity(DatabaseType source, MetadataSnapshot.Column c) {
        String id = c.identityExpr();
        if (id == null || id.isBlank() || source == DatabaseType.ORACLE && id.equals("NO"))
            return false;
        return source == DatabaseType.MYSQL
                ? id.toLowerCase(Locale.ROOT).contains("auto_increment")
                : true;
    }

    static String identitySql(DatabaseType source, DatabaseType target, MetadataSnapshot.Column c) {
        if (!identity(source, c)) return "";
        // Oracle export targets the 11g baseline; newer identity syntax is an optional attribute.
        if (target == DatabaseType.ORACLE) throw rejected("IDENTITY_UNSUPPORTED", c);
        if (source != target) throw rejected("IDENTITY_UNSUPPORTED", c);
        String id = c.identityExpr().trim();
        if (source == DatabaseType.MYSQL) return " AUTO_INCREMENT";
        if (source == DatabaseType.SQLSERVER) {
            if (!id.matches("-?[0-9]+,-?[0-9]+") || id.endsWith(",0"))
                throw rejected("IDENTITY_UNSUPPORTED", c);
            return " IDENTITY(" + id + ")";
        }
        String mode;
        if (source == DatabaseType.POSTGRESQL)
            mode =
                    switch (id) {
                        case "a" -> "ALWAYS";
                        case "d" -> "BY DEFAULT";
                        default -> throw rejected("IDENTITY_UNSUPPORTED", c);
                    };
        else {
            mode = id.toUpperCase(Locale.ROOT);
            if (!Set.of("ALWAYS", "BY DEFAULT", "BY DEFAULT ON NULL").contains(mode))
                throw rejected("IDENTITY_UNSUPPORTED", c);
        }
        String options = c.properties().getOrDefault("identityOptions", "");
        if (source == DatabaseType.ORACLE) {
            options = c.properties().getOrDefault("identity_options", "");
            if (!options.isBlank())
                options =
                        options.replaceAll("\\s*:\\s*", " ")
                                .replaceAll(",\\s*", " ")
                                .replace("CYCLE_FLAG N", "NOCYCLE")
                                .replace("CYCLE_FLAG Y", "CYCLE")
                                .replace("ORDER_FLAG N", "NOORDER")
                                .replace("ORDER_FLAG Y", "ORDER")
                                .replace("CACHE_SIZE", "CACHE");
        }
        if (!options.isBlank()
                && !options.matches(
                        "(?i)(?:(?:START WITH|INCREMENT BY|MINVALUE|MAXVALUE|CACHE) -?[0-9]+|NO"
                            + " CYCLE|NOCYCLE|CYCLE|NOORDER|ORDER)(?: +(?:(?:START WITH|INCREMENT"
                            + " BY|MINVALUE|MAXVALUE|CACHE) -?[0-9]+|NO"
                            + " CYCLE|NOCYCLE|CYCLE|NOORDER|ORDER))*"))
            throw rejected("IDENTITY_UNSUPPORTED", c);
        return " GENERATED "
                + mode
                + " AS IDENTITY"
                + (options.isBlank() ? "" : " (" + options + ")");
    }

    static String defaultSql(DatabaseType source, DatabaseType target, MetadataSnapshot.Column c) {
        if (c.defaultExpr() == null) return "";
        String time = convertedTimeDefault(source, target, c);
        if (time != null) return time;
        if (identity(source, c)) {
            // Oracle exposes the system-owned identity sequence as DATA_DEFAULT.
            if (source == DatabaseType.ORACLE) return "";
            if (!c.defaultExpr().isBlank()) throw rejected("DEFAULT_UNSUPPORTED", c);
            return "";
        }
        String v = c.defaultExpr().trim();
        String extra = c.identityExpr() == null ? "" : c.identityExpr().toUpperCase(Locale.ROOT);
        // MySQL COLUMN_DEFAULT stores string constants without SQL quotes.
        if (source == DatabaseType.MYSQL
                && c.normalizedType().equals("STRING")
                && !extra.contains("DEFAULT_GENERATED")) return string(target, c.defaultExpr());
        if (source == DatabaseType.MYSQL
                && !extra.contains("DEFAULT_GENERATED")
                && Set.of("DATE", "DATETIME", "TIME").contains(c.normalizedType())
                && v.matches(
                        "(?:[0-9]{4}-[0-9]{2}-[0-9]{2})(?:"
                            + " [0-9]{2}:[0-9]{2}:[0-9]{2}(?:\\.[0-9]{1,6})?)?|[0-9]{2}:[0-9]{2}:[0-9]{2}(?:\\.[0-9]{1,6})?")) {
            if (source != target) throw rejected("DEFAULT_UNSUPPORTED", c);
            return string(target, v);
        }
        if (source == target && target == DatabaseType.MYSQL && v.matches("(?i)b'[01]+'")) return v;
        while (v.startsWith("(") && v.endsWith(")")) v = v.substring(1, v.length() - 1).trim();
        if (source != target
                && c.normalizedType().equals("BOOLEAN")
                && v.matches("(?i)true|false|0|1")) {
            boolean truth = v.equals("1") || v.equalsIgnoreCase("true");
            return target == DatabaseType.POSTGRESQL ? truth ? "TRUE" : "FALSE" : truth ? "1" : "0";
        }
        if (v.matches("[-+]?[0-9]+(?:\\.[0-9]+)?"))
            return new java.math.BigDecimal(v).toPlainString();
        if (v.equalsIgnoreCase("NULL")) return "NULL";
        if (v.matches("(?i)true|false")) {
            if (target == DatabaseType.POSTGRESQL || target == DatabaseType.MYSQL)
                return v.toUpperCase(Locale.ROOT);
            throw rejected("DEFAULT_UNSUPPORTED", c);
        }
        var literal =
                java.util.regex.Pattern.compile(
                                "(?is)^[Nn]?'((?:[^'\\\\]|'')*)'(?:\\s*::\\s*(?:character"
                                    + " varying|varchar|text|character|char|numeric|decimal|date|timestamp"
                                    + " without time zone)(?:\\([0-9]+(?:,[0-9]+)?\\))?)?$")
                        .matcher(v);
        if (literal.matches()) return string(target, literal.group(1).replace("''", "'"));
        if (source == target) {
            String upper = v.toUpperCase(Locale.ROOT);
            boolean allowed =
                    switch (target) {
                        case MYSQL -> upper.matches("CURRENT_TIMESTAMP(?:\\([0-6]?\\))?");
                        case POSTGRESQL ->
                                upper.matches(
                                        "CURRENT_TIMESTAMP(?:\\([0-6]\\))?|CURRENT_DATE|CURRENT_TIME(?:\\([0-6]\\))?|LOCALTIMESTAMP(?:\\([0-6]\\))?|NOW\\(\\)");
                        case SQLSERVER ->
                                upper.matches(
                                        "CURRENT_TIMESTAMP|GETDATE\\(\\)|GETUTCDATE\\(\\)|SYSDATETIME\\(\\)|SYSUTCDATETIME\\(\\)|SYSDATETIMEOFFSET\\(\\)|NEWID\\(\\)|NEWSEQUENTIALID\\(\\)");
                        case ORACLE ->
                                upper.matches(
                                        "SYSDATE|SYSTIMESTAMP|CURRENT_DATE|CURRENT_TIMESTAMP(?:\\([0-9]\\))?|LOCALTIMESTAMP(?:\\([0-9]\\))?|SYS_GUID\\(\\)");
                    };
            if (allowed) return upper;
        }
        throw rejected("DEFAULT_UNSUPPORTED", c);
    }

    static String convertedTimeDefault(
            DatabaseType source, DatabaseType target, MetadataSnapshot.Column c) {
        if (source != DatabaseType.MYSQL
                || source == target
                || c.defaultExpr() == null
                || !"DATETIME".equals(c.normalizedType())) return null;
        var match =
                java.util.regex.Pattern.compile("(?i)CURRENT_TIMESTAMP(?:\\(([0-6]?)\\))?")
                        .matcher(c.defaultExpr().trim());
        if (!match.matches()) return null;
        int precision =
                match.group(1) == null || match.group(1).isEmpty()
                        ? 0
                        : Integer.parseInt(match.group(1));
        return switch (target) {
            case POSTGRESQL -> "CAST(statement_timestamp() AS TIMESTAMP(" + precision + "))";
            case SQLSERVER -> "CAST(SYSDATETIME() AS DATETIME2(" + precision + "))";
            case ORACLE -> "LOCALTIMESTAMP(" + precision + ")";
            default -> null;
        };
    }

    static String string(DatabaseType target, String text) {
        String value = text.replace("'", "''");
        if (target == DatabaseType.MYSQL || target == DatabaseType.POSTGRESQL)
            value = value.replace("\\", "\\\\");
        return (target == DatabaseType.SQLSERVER
                        ? "N"
                        : target == DatabaseType.POSTGRESQL ? "E" : "")
                + "'"
                + value
                + "'";
    }

    private static StandardDdlExporter.Rejected rejected(String code, MetadataSnapshot.Column c) {
        return new StandardDdlExporter.Rejected(code, c.name());
    }
}
