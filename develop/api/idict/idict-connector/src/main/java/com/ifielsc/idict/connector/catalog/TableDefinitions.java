// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.connector.catalog;

import com.ifielsc.idict.connector.IdentifierQuoter;
import com.ifielsc.idict.spi.DatabaseType;
import com.ifielsc.idict.spi.MetadataSnapshot;

import java.util.ArrayList;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/** Reference DDL for the current collected structure, never presented as a full database dump. */
public final class TableDefinitions {
    private TableDefinitions() {}

    /** Runtime counters must not turn ordinary inserts into metadata changes. */
    public static String stableMysqlDefinition(String text) {
        char quote = 0;
        int depth = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quote != 0) {
                if (c == '\\') i++;
                else if (c == quote) {
                    if (i + 1 < text.length() && text.charAt(i + 1) == quote) i++;
                    else quote = 0;
                }
            } else if (c == '\'' || c == '"' || c == '`') quote = c;
            else if (c == '(') depth++;
            else if (c == ')') depth--;
            else if (depth == 0 && text.startsWith(" AUTO_INCREMENT=", i)) {
                int end = i + " AUTO_INCREMENT=".length();
                while (end < text.length() && Character.isDigit(text.charAt(end))) end++;
                if (end > i + " AUTO_INCREMENT=".length())
                    return text.substring(0, i) + text.substring(end);
            }
        }
        return text;
    }

    public static void generate(DatabaseType type, CatalogModels.ObjectBuilder object) {
        if (!object.identity.objectType().equals("TABLE")
                || object.definition != null
                || object.columns.isEmpty()) return;
        String table = qualified(type, object.identity.schema(), object.identity.objectName());
        var lines = new ArrayList<String>();
        for (var column : object.columns) lines.add("  " + column(type, column));
        for (var constraint : object.constraints) {
            String body = constraint(type, constraint);
            if (body != null) lines.add("  CONSTRAINT " + q(type, constraint.name()) + " " + body);
        }
        StringBuilder ddl =
                new StringBuilder("CREATE TABLE ")
                        .append(table)
                        .append(" (\n")
                        .append(String.join(",\n", lines))
                        .append("\n);\n");
        Set<String> constraintNames =
                object.constraints.stream()
                        .filter(
                                c ->
                                        Set.of("PRIMARY_KEY", "UNIQUE", "EXCLUSION")
                                                .contains(c.kind()))
                        .map(MetadataSnapshot.Constraint::name)
                        .collect(Collectors.toSet());
        for (var index : object.indexes) {
            if ("true".equals(index.properties().get("constraintOwned"))
                    || constraintNames.contains(index.name())) continue;
            String nativeDefinition = index.properties().get("definition");
            if (nativeDefinition != null) {
                ddl.append(nativeDefinition).append(";\n");
                continue;
            }
            boolean supported =
                    (type == DatabaseType.ORACLE
                                    && Set.of("NORMAL", "FUNCTION-BASED NORMAL")
                                            .contains(index.method()))
                            || (type == DatabaseType.SQLSERVER
                                    && Set.of("CLUSTERED", "NONCLUSTERED")
                                            .contains(index.method()));
            if (!supported || index.columns().isEmpty()) continue;
            ddl.append("CREATE ").append(index.uniqueFlag() ? "UNIQUE " : "");
            if (type == DatabaseType.SQLSERVER) ddl.append(index.method()).append(" ");
            ddl.append("INDEX ")
                    .append(q(type, index.name()))
                    .append(" ON ")
                    .append(table)
                    .append(" (")
                    .append(
                            index.columns().stream()
                                    .filter(c -> !c.includedFlag())
                                    .map(
                                            c ->
                                                    (c.expression() != null
                                                                            && !c.expression()
                                                                                    .isBlank()
                                                                    ? c.expression()
                                                                    : q(type, c.columnName()))
                                                            + ("DESC".equals(c.direction())
                                                                    ? " DESC"
                                                                    : " ASC"))
                                    .collect(Collectors.joining(", ")))
                    .append(")");
            var included =
                    index.columns().stream()
                            .filter(MetadataSnapshot.IndexColumn::includedFlag)
                            .map(c -> q(type, c.columnName()))
                            .toList();
            if (!included.isEmpty())
                ddl.append(" INCLUDE (").append(String.join(", ", included)).append(")");
            if (index.predicate() != null && !index.predicate().isBlank())
                ddl.append(" WHERE ").append(index.predicate());
            ddl.append(";\n");
        }
        if (type == DatabaseType.POSTGRESQL || type == DatabaseType.ORACLE) {
            if (object.comment != null)
                ddl.append("COMMENT ON TABLE ")
                        .append(table)
                        .append(" IS ")
                        .append(literal(object.comment))
                        .append(";\n");
            for (var column : object.columns)
                if (column.comment() != null)
                    ddl.append("COMMENT ON COLUMN ")
                            .append(table)
                            .append(".")
                            .append(q(type, column.name()))
                            .append(" IS ")
                            .append(literal(column.comment()))
                            .append(";\n");
        }
        object.definition(ddl.toString());
        object.properties.put("definitionOrigin", "GENERATED");
        object.properties.put("definitionCoverage", "COLLECTED_STRUCTURE");
    }

    private static String column(DatabaseType type, MetadataSnapshot.Column c) {
        String name = q(type, c.name()),
                raw = c.rawType(),
                identity = c.identityExpr(),
                expr = c.defaultExpr();
        if (type == DatabaseType.SQLSERVER && c.properties().get("computed_expr") != null)
            return name + " AS " + c.properties().get("computed_expr");
        if (type == DatabaseType.ORACLE && "YES".equals(c.properties().get("virtual_column")))
            return name + " GENERATED ALWAYS AS (" + expr + ") VIRTUAL";
        if (type == DatabaseType.SQLSERVER) {
            if (Set.of("nvarchar", "nchar", "varchar", "char", "binary", "varbinary")
                            .contains(raw.toLowerCase(Locale.ROOT))
                    && c.length() != null) raw += "(" + (c.length() < 0 ? "max" : c.length()) + ")";
            else if (Set.of("decimal", "numeric").contains(raw.toLowerCase(Locale.ROOT))
                    && c.precision() != null) raw += "(" + c.precision() + "," + c.scale() + ")";
            else if (Set.of("datetime2", "datetimeoffset", "time")
                            .contains(raw.toLowerCase(Locale.ROOT))
                    && c.scale() != null) raw += "(" + c.scale() + ")";
            if ("true".equals(c.properties().get("is_user_defined"))
                    || "1".equals(c.properties().get("is_user_defined")))
                raw = qualified(type, c.properties().get("type_schema"), c.rawType());
        } else if (type == DatabaseType.ORACLE) {
            if (Set.of("VARCHAR2", "CHAR", "NVARCHAR2", "NCHAR").contains(raw)) {
                String length = c.properties().get("char_length");
                raw +=
                        "("
                                + (length == null ? c.length() : length)
                                + (Set.of("VARCHAR2", "CHAR").contains(c.rawType())
                                        ? "C".equals(c.properties().get("char_used"))
                                                ? " CHAR"
                                                : " BYTE"
                                        : "")
                                + ")";
            } else if (raw.equals("NUMBER") && c.precision() != null)
                raw += "(" + c.precision() + "," + (c.scale() == null ? 0 : c.scale()) + ")";
            else if (raw.equals("RAW") && c.length() != null) raw += "(" + c.length() + ")";
        }
        String result = name + " " + raw;
        String collation = c.properties().get("collation");
        if (collation != null && !collation.isBlank()) result += " COLLATE " + collation;
        if (type == DatabaseType.POSTGRESQL && identity != null && !identity.isBlank()) {
            result +=
                    " GENERATED "
                            + (identity.equals("a") ? "ALWAYS" : "BY DEFAULT")
                            + " AS IDENTITY";
            String options = c.properties().get("identityOptions");
            if (options != null) result += " (" + options + ")";
        } else if (type == DatabaseType.SQLSERVER && identity != null && !identity.isBlank())
            result += " IDENTITY(" + identity + ")";
        else if (type == DatabaseType.ORACLE
                && identity != null
                && !Set.of("NO", "YES", "").contains(identity))
            result += " GENERATED " + identity + " AS IDENTITY";
        else if (type == DatabaseType.POSTGRESQL
                && !c.properties().getOrDefault("generated", "").isEmpty())
            result +=
                    " GENERATED ALWAYS AS ("
                            + expr
                            + ") "
                            + ("v".equals(c.properties().get("generated")) ? "VIRTUAL" : "STORED");
        else if (expr != null && !expr.isBlank()) result += " DEFAULT " + expr.strip();
        if (!c.nullable()) result += " NOT NULL";
        return result;
    }

    private static String constraint(DatabaseType type, MetadataSnapshot.Constraint c) {
        if (type == DatabaseType.POSTGRESQL) return c.expression();
        String columns =
                c.columns().stream()
                        .map(v -> q(type, v.columnName()))
                        .collect(Collectors.joining(", "));
        return switch (c.kind()) {
            case "PRIMARY_KEY" -> "PRIMARY KEY (" + columns + ")";
            case "UNIQUE" -> "UNIQUE (" + columns + ")";
            case "CHECK" -> c.expression() == null ? null : "CHECK (" + c.expression() + ")";
            case "FOREIGN_KEY" ->
                    c.reference() == null
                            ? null
                            : "FOREIGN KEY ("
                                    + columns
                                    + ") REFERENCES "
                                    + qualified(
                                            type,
                                            c.reference().schema(),
                                            c.reference().objectName())
                                    + " ("
                                    + c.columns().stream()
                                            .map(v -> q(type, v.referencedColumnName()))
                                            .collect(Collectors.joining(", "))
                                    + ")"
                                    + action("DELETE", c.deleteRule())
                                    + (type == DatabaseType.ORACLE
                                            ? ""
                                            : action("UPDATE", c.updateRule()));
            default -> null;
        };
    }

    private static String action(String event, String rule) {
        return rule != null && Set.of("CASCADE", "SET NULL", "SET DEFAULT").contains(rule)
                ? " ON " + event + " " + rule
                : "";
    }

    private static String q(DatabaseType type, String name) {
        return IdentifierQuoter.quote(type, name);
    }

    private static String qualified(DatabaseType type, String schema, String name) {
        return q(type, schema) + "." + q(type, name);
    }

    private static String literal(String text) {
        return "'" + text.replace("'", "''") + "'";
    }
}
