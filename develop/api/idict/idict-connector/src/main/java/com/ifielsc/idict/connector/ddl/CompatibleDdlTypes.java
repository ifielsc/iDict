// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.connector.ddl;

import com.ifielsc.idict.connector.catalog.SourceTypeFormatter;
import com.ifielsc.idict.spi.DatabaseType;
import com.ifielsc.idict.spi.DdlExporter;
import com.ifielsc.idict.spi.MetadataSnapshot;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** Cross-dialect scalar mappings. Every relaxation is returned with its source and target type. */
final class CompatibleDdlTypes {
    record Mapping(String sql, List<String> warnings) {}

    private CompatibleDdlTypes() {}

    static String type(
            DdlExporter.Input input,
            DatabaseType target,
            MetadataSnapshot.Column c,
            List<DdlExporter.Issue> issues) {
        if (input.sourceType() == target) return DdlTypes.nativeType(target, c);
        Mapping mapping = map(input.sourceType(), target, c, input.oracleUnicode());
        String source = new SourceTypeFormatter().format(input.sourceType(), c);
        for (String code : mapping.warnings())
            issues.add(new DdlExporter.Issue(input.key(), code, c.name(), source, mapping.sql()));
        return mapping.sql();
    }

    static Mapping map(DatabaseType source, DatabaseType target, MetadataSnapshot.Column c) {
        return map(source, target, c, false);
    }

    static Mapping map(
            DatabaseType source, DatabaseType target, MetadataSnapshot.Column c, boolean unicode) {
        String raw = c.rawType().strip().toLowerCase(Locale.ROOT);
        if (raw.contains("[]")
                || Set.of("true", "1")
                        .contains(c.properties().getOrDefault("is_user_defined", "false")))
            throw rejected("TYPE_UNSUPPORTED", c);
        var warnings = new ArrayList<String>();
        String sql =
                switch (c.normalizedType()) {
                    case "INTEGER" -> integer(source, target, c, raw, warnings);
                    case "DECIMAL" -> decimal(source, target, c, warnings);
                    case "STRING" -> DdlStrings.map(source, target, c, raw, unicode, warnings);
                    case "FLOAT" -> {
                        if (raw.contains(",")
                                || raw.contains("unsigned")
                                || raw.contains("zerofill")) warnings.add("TYPE_RULES_RELAXED");
                        if (source == DatabaseType.ORACLE
                                && raw.matches("float(?:\\([0-9]+\\))?")) {
                            if (target == DatabaseType.POSTGRESQL) {
                                warnings.add("TYPE_RULES_RELAXED");
                                yield "NUMERIC";
                            }
                            warnings.add("TYPE_APPROXIMATE");
                            yield approximate(target);
                        }
                        yield DdlTypes.convertFloat(source, target, c);
                    }
                    case "DATE", "DATETIME" -> temporal(source, target, c, raw, false, warnings);
                    case "TIME" -> temporal(source, target, c, raw, true, warnings);
                    case "BOOLEAN" -> {
                        if (raw.matches("bit\\(([2-9]|[0-9]{2,})\\)"))
                            throw rejected("TYPE_UNSUPPORTED", c);
                        yield switch (target) {
                            case POSTGRESQL -> "BOOLEAN";
                            case MYSQL -> "TINYINT(1)";
                            case ORACLE -> "NUMBER(1,0)";
                            case SQLSERVER -> "BIT";
                        };
                    }
                    case "BINARY" -> binary(target, c, raw, warnings);
                    case "UUID" -> {
                        if (target == DatabaseType.MYSQL || target == DatabaseType.ORACLE)
                            warnings.add("TYPE_STORAGE_CHANGED");
                        yield switch (target) {
                            case POSTGRESQL -> "UUID";
                            case SQLSERVER -> "UNIQUEIDENTIFIER";
                            default -> "CHAR(36)";
                        };
                    }
                    case "JSON" -> {
                        warnings.add("TYPE_STORAGE_CHANGED");
                        yield switch (target) {
                            case MYSQL -> "JSON";
                            case POSTGRESQL -> "JSON";
                            case SQLSERVER -> "NVARCHAR(MAX)";
                            case ORACLE -> unicode ? "NCLOB" : "CLOB";
                        };
                    }
                    default -> throw rejected("TYPE_UNSUPPORTED", c);
                };
        return new Mapping(sql, List.copyOf(warnings));
    }

    private static String integer(
            DatabaseType source,
            DatabaseType target,
            MetadataSnapshot.Column c,
            String raw,
            List<String> warnings) {
        if (source == DatabaseType.ORACLE && raw.matches("number(?:\\(.*\\))?"))
            return decimal(source, target, c, warnings);
        if (source == DatabaseType.MYSQL && raw.matches("year(?:\\([0-9]+\\))?")) {
            warnings.add("TYPE_RULES_RELAXED");
            return target == DatabaseType.ORACLE ? "NUMBER(4,0)" : "SMALLINT";
        }
        boolean unsigned =
                raw.contains("unsigned")
                        || source == DatabaseType.SQLSERVER && raw.equals("tinyint");
        String base =
                raw.replaceAll("\\(.*?\\)", "")
                        .replace(" unsigned", "")
                        .replace(" zerofill", "")
                        .strip();
        int digits =
                switch (base) {
                    case "tinyint" -> 3;
                    case "smallint", "int2", "smallserial" -> 5;
                    case "mediumint" -> 8;
                    case "int", "integer", "int4", "serial" -> 10;
                    case "bigint", "int8", "bigserial" -> unsigned ? 20 : 19;
                    default -> throw rejected("TYPE_UNSUPPORTED", c);
                };
        if (base.equals("tinyint") && unsigned && target == DatabaseType.MYSQL)
            return "TINYINT UNSIGNED";
        if (base.equals("tinyint") && unsigned && target == DatabaseType.SQLSERVER)
            return "TINYINT";
        if (unsigned) warnings.add("TYPE_RULES_RELAXED");
        if (target == DatabaseType.ORACLE) return "NUMBER(" + digits + ",0)";
        if (digits == 20) return "DECIMAL(20,0)";
        if (digits <= 3 || digits == 5 && !unsigned) return "SMALLINT";
        if (digits < 10 || digits == 10 && !unsigned) return "INTEGER";
        return "BIGINT";
    }

    private static String decimal(
            DatabaseType source,
            DatabaseType target,
            MetadataSnapshot.Column c,
            List<String> warnings) {
        Integer p = c.precision(), s = c.scale();
        if (c.rawType().toLowerCase(Locale.ROOT).contains("unsigned"))
            warnings.add("TYPE_RULES_RELAXED");
        if (source == DatabaseType.POSTGRESQL && c.rawType().equalsIgnoreCase("money")) {
            String scale = c.properties().get("money_scale");
            if (scale == null || !scale.matches("[0-9]|1[0-8]")) throw rejected("TYPE_LOSSY", c);
            p = 19;
            s = Integer.valueOf(scale);
        }
        if (p == null) {
            if (source != DatabaseType.ORACLE || !c.rawType().equalsIgnoreCase("number"))
                throw rejected("TYPE_LOSSY", c);
            if (target == DatabaseType.POSTGRESQL) return "NUMERIC";
            warnings.add("TYPE_APPROXIMATE");
            return approximate(target);
        }
        if (p < 1 || p > 1000 || s == null || s < -1000 || s > 1000)
            throw rejected("TYPE_LOSSY", c);
        if (target == DatabaseType.ORACLE && p <= 38 && s >= -84 && s <= 127 && p - s <= 126)
            return "NUMBER(" + p + "," + s + ")";
        int integer = Math.max(p - s, 0), fraction = Math.max(s, 0);
        if (s < 0 || s > p) warnings.add("TYPE_RULES_RELAXED");
        int maxP =
                target == DatabaseType.MYSQL ? 65 : target == DatabaseType.POSTGRESQL ? 1000 : 38;
        int maxS = target == DatabaseType.MYSQL ? 30 : maxP;
        if (integer > maxP) {
            int maxInteger = target == DatabaseType.ORACLE ? 126 : 308;
            int maxFraction = target == DatabaseType.ORACLE ? 130 : 307;
            if (integer > maxInteger || fraction > maxFraction) throw rejected("TYPE_LOSSY", c);
            warnings.add("TYPE_APPROXIMATE");
            return target == DatabaseType.ORACLE ? "NUMBER" : approximate(target);
        }
        int scale = Math.min(fraction, Math.min(maxS, maxP - integer));
        if (scale < fraction) {
            if (integer == maxP) {
                // Rounding the largest source value can add an integer digit. A fixed
                // target declaration at its precision ceiling cannot hold that carry.
                warnings.add("TYPE_APPROXIMATE");
                return target == DatabaseType.ORACLE ? "NUMBER" : approximate(target);
            }
            warnings.add("TYPE_SCALE_REDUCED");
            // Reserve room for a carry when the last retained fractional digit rounds upward.
            if (integer < maxP) {
                integer++;
                scale = Math.min(scale, maxP - integer);
            }
        }
        int precision = Math.max(1, integer + scale);
        return (target == DatabaseType.ORACLE
                        ? "NUMBER"
                        : target == DatabaseType.POSTGRESQL ? "NUMERIC" : "DECIMAL")
                + "("
                + precision
                + ","
                + scale
                + ")";
    }

    private static String binary(
            DatabaseType target, MetadataSnapshot.Column c, String raw, List<String> warnings) {
        boolean fixed = raw.matches("binary(?:\\(.*\\))?");
        if (fixed
                && c.length() != null
                && c.length() > 0
                && (target == DatabaseType.MYSQL && c.length() <= 255
                        || target == DatabaseType.SQLSERVER && c.length() <= 8000))
            return "BINARY(" + c.length() + ")";
        if (raw.equals("rowversion") || raw.equals("timestamp") || fixed)
            warnings.add("TYPE_STORAGE_CHANGED");
        Long n = c.length();
        if (n == null || n < 0 || raw.matches(".*blob|bytea|image|long raw")) {
            warnings.add("TYPE_CAPACITY_REVIEW");
            return switch (target) {
                case MYSQL -> "LONGBLOB";
                case POSTGRESQL -> "BYTEA";
                case SQLSERVER -> "VARBINARY(MAX)";
                case ORACLE -> "BLOB";
            };
        }
        if (n < 1) throw rejected("TYPE_LOSSY", c);
        return switch (target) {
            case POSTGRESQL -> "BYTEA";
            case MYSQL -> n <= 4000 ? "VARBINARY(" + n + ")" : "LONGBLOB";
            case SQLSERVER -> n <= 8000 ? "VARBINARY(" + n + ")" : "VARBINARY(MAX)";
            case ORACLE -> n <= 2000 ? "RAW(" + n + ")" : "BLOB";
        };
    }

    private static String temporal(
            DatabaseType source,
            DatabaseType target,
            MetadataSnapshot.Column c,
            String raw,
            boolean timeOnly,
            List<String> warnings) {
        boolean timezone =
                raw.contains("with time zone")
                        || raw.contains("local time zone")
                        || raw.startsWith("datetimeoffset");
        boolean oracleDate = source == DatabaseType.ORACLE && raw.equals("date");
        if (timeOnly && (target == DatabaseType.ORACLE || source == DatabaseType.MYSQL))
            throw rejected("TYPE_LOSSY", c);
        if (timezone
                && (target == DatabaseType.MYSQL || timeOnly && target == DatabaseType.SQLSERVER))
            throw rejected("TYPE_LOSSY", c);
        if (timezone || source == DatabaseType.MYSQL && raw.startsWith("timestamp"))
            warnings.add("TYPE_TIMEZONE_REVIEW");
        if (source == DatabaseType.POSTGRESQL && timeOnly && target == DatabaseType.SQLSERVER)
            warnings.add("TYPE_TIME_RANGE_REDUCED");
        if (source == DatabaseType.SQLSERVER && Set.of("datetime", "smalldatetime").contains(raw))
            warnings.add("TYPE_RULES_RELAXED");
        if (!timeOnly && !timezone) warnings.add("TYPE_DATE_RANGE_REVIEW");
        if (c.normalizedType().equals("DATE") && !oracleDate) return "DATE";
        int precision =
                source == DatabaseType.MYSQL || oracleDate
                        ? 0
                        : source == DatabaseType.SQLSERVER ? 7 : 6;
        var args =
                Pattern.compile(
                                "^(?:timestamp|datetime2|datetimeoffset|datetime|time)\\(([0-9]+)\\).*")
                        .matcher(raw);
        if (args.matches()) precision = Integer.parseInt(args.group(1));
        else if (c.scale() != null && !oracleDate) precision = c.scale();
        String property = c.properties().get("datetime_precision");
        if (property != null && property.matches("[0-9]")) precision = Integer.parseInt(property);
        if (precision < 0 || precision > 9) throw rejected("TYPE_LOSSY", c);
        int max = target == DatabaseType.ORACLE ? 9 : target == DatabaseType.SQLSERVER ? 7 : 6;
        if (precision > max) warnings.add("TYPE_SCALE_REDUCED");
        String p = "(" + Math.min(precision, max) + ")";
        if (timeOnly) return "TIME" + p + (timezone ? " WITH TIME ZONE" : "");
        return switch (target) {
            case MYSQL -> "DATETIME" + p;
            case SQLSERVER -> (timezone ? "DATETIMEOFFSET" : "DATETIME2") + p;
            case ORACLE, POSTGRESQL -> "TIMESTAMP" + p + (timezone ? " WITH TIME ZONE" : "");
        };
    }

    private static String approximate(DatabaseType target) {
        return switch (target) {
            case MYSQL -> "DOUBLE";
            case POSTGRESQL -> "DOUBLE PRECISION";
            case SQLSERVER -> "FLOAT(53)";
            case ORACLE -> "BINARY_DOUBLE";
        };
    }

    private static StandardDdlExporter.Rejected rejected(String code, MetadataSnapshot.Column c) {
        return new StandardDdlExporter.Rejected(code, c.name());
    }
}
