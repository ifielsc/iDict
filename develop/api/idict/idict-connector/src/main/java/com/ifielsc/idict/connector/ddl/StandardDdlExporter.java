// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.connector.ddl;

import com.ifielsc.idict.spi.DatabaseType;
import com.ifielsc.idict.spi.DdlExporter;
import com.ifielsc.idict.spi.MetadataSnapshot;
import com.ifielsc.idict.spi.query.QueryPlan;
import com.ifielsc.idict.spi.query.QueryTable;
import com.ifielsc.idict.spi.query.ReadQueryPlanner;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Structural compiler: validate whole objects, order views, and defer foreign keys until all tables
 * exist.
 */
public final class StandardDdlExporter implements DdlExporter {
    private final ReadQueryPlanner planner;

    public StandardDdlExporter(ReadQueryPlanner planner) {
        this.planner = planner;
    }

    private record ViewSql(String sql, Set<String> dependencies) {}

    private record TableSql(String sql, String foreignKeys, Set<String> dependencies) {}

    @Override
    public List<Output> export(
            List<Input> inputs, DatabaseType target, String schema, boolean nativeMode) {
        if (!nativeMode) inputs = DdlNames.converted(inputs, target);
        var ordered =
                inputs.stream()
                        .sorted(
                                Comparator.comparing(
                                                (Input i) ->
                                                        !i.object()
                                                                .identity()
                                                                .objectType()
                                                                .equals("TABLE"))
                                        .thenComparing(
                                                i ->
                                                        i.object().identity().schema() == null
                                                                ? ""
                                                                : i.object().identity().schema())
                                        .thenComparing(i -> i.object().identity().objectName())
                                        .thenComparing(Input::key))
                        .toList();
        var outputs = new LinkedHashMap<String, Output>();
        var dependencies = new LinkedHashMap<String, Set<String>>();
        var identities = new LinkedHashMap<String, String>();
        for (var input : ordered) {
            var issues = new ArrayList<Issue>();
            DatabaseType type = nativeMode ? input.sourceType() : target;
            String destination = schema(input, type, schema);
            String sql = null, foreignKeys = "";
            try {
                for (String name : namespaces(input, type, destination)) {
                    String key =
                            type == DatabaseType.MYSQL || type == DatabaseType.SQLSERVER
                                    ? name.toLowerCase(Locale.ROOT)
                                    : name;
                    String previous = identities.putIfAbsent(key, input.key());
                    if (previous != null) {
                        outputs.put(previous, failed(previous, "NAME_COLLISION", name));
                        throw new Rejected("NAME_COLLISION", name);
                    }
                }
                switch (input.object().identity().objectType()) {
                    case "TABLE" -> {
                        var table = table(input, type, destination, schema, inputs, issues);
                        sql = table.sql();
                        foreignKeys = table.foreignKeys();
                        dependencies.put(input.key(), table.dependencies());
                    }
                    case "VIEW" -> {
                        var view = view(input, type, destination, inputs, schema, nativeMode);
                        sql = view.sql();
                        dependencies.put(input.key(), view.dependencies());
                        String comments = comments(input, type, destination, issues);
                        if (!comments.isBlank())
                            sql += (type == DatabaseType.SQLSERVER ? "GO\n" : "") + comments;
                    }
                    default -> throw new Rejected("OBJECT_UNSUPPORTED", "");
                }
                if (input.sourceType() != type)
                    issues.add(new Issue(input.key(), "COLLATION_REVIEW", ""));
            } catch (Rejected e) {
                sql = null;
                foreignKeys = "";
                issues.clear();
                issues.add(new Issue(input.key(), e.code, e.member));
            } catch (RuntimeException e) {
                sql = null;
                foreignKeys = "";
                issues.clear();
                issues.add(new Issue(input.key(), "DEFINITION_UNSUPPORTED", ""));
            }
            outputs.put(
                    input.key(), new Output(input.key(), sql, List.copyOf(issues), foreignKeys));
        }
        // Failed dependencies propagate without re-running the compiler or emitting fragments.
        boolean changed;
        do {
            changed = false;
            for (var input : ordered) {
                if (outputs.get(input.key()).sql() == null) continue;
                for (String dependency : dependencies.getOrDefault(input.key(), Set.of())) {
                    if (!outputs.containsKey(dependency) || outputs.get(dependency).sql() == null) {
                        outputs.put(
                                input.key(),
                                failed(
                                        input.key(),
                                        "DEPENDENCY_FAILED",
                                        objectName(inputs, dependency)));
                        changed = true;
                        break;
                    }
                }
            }
        } while (changed);
        var result = new ArrayList<Output>();
        var ready = new HashSet<String>();
        for (var input : ordered)
            if (input.object().identity().objectType().equals("TABLE")) {
                result.add(outputs.get(input.key()));
                if (outputs.get(input.key()).sql() != null) ready.add(input.key());
            }
        var pending =
                new ArrayList<>(
                        ordered.stream()
                                .filter(i -> !i.object().identity().objectType().equals("TABLE"))
                                .toList());
        while (!pending.isEmpty()) {
            var next =
                    pending.stream()
                            .filter(
                                    i ->
                                            outputs.get(i.key()).sql() == null
                                                    || ready.containsAll(
                                                            dependencies.getOrDefault(
                                                                    i.key(), Set.of())))
                            .toList();
            if (next.isEmpty()) {
                pending.forEach(i -> result.add(failed(i.key(), "CYCLIC_VIEW_DEPENDENCY", "")));
                break;
            }
            for (var input : next) {
                result.add(outputs.get(input.key()));
                if (outputs.get(input.key()).sql() != null) ready.add(input.key());
            }
            pending.removeAll(next);
        }
        return List.copyOf(result);
    }

    private Output failed(String key, String code, String member) {
        return new Output(key, null, List.of(new Issue(key, code, member)));
    }

    private List<String> namespaces(Input input, DatabaseType target, String schema) {
        var names = new ArrayList<String>();
        var object = input.object();
        String table = qualified(target, schema, object.identity().objectName());
        names.add("object:" + table);
        for (var constraint : object.constraints()) {
            if (constraint.name() == null || constraint.name().isBlank()) continue;
            String name = qualified(target, schema, constraint.name());
            boolean key = Set.of("PRIMARY_KEY", "UNIQUE").contains(constraint.kind());
            if (target == DatabaseType.POSTGRESQL && key) names.add("object:" + name);
            else if (target == DatabaseType.SQLSERVER
                    || target == DatabaseType.ORACLE
                    || target == DatabaseType.MYSQL && !key) names.add("constraint:" + name);
        }
        for (var index : object.indexes()) {
            if (constraintIndex(object, index)) continue;
            String name = qualified(target, schema, index.name());
            names.add(
                    target == DatabaseType.POSTGRESQL
                            ? "object:" + name
                            : target == DatabaseType.ORACLE
                                    ? "index:" + name
                                    : "index:" + table + "." + q(target, index.name()));
        }
        return names;
    }

    private String objectName(List<Input> inputs, String key) {
        return inputs.stream()
                .filter(i -> i.key().equals(key))
                .map(i -> i.object().identity().objectName())
                .findFirst()
                .orElse(key);
    }

    private String schema(Input input, DatabaseType target, String requested) {
        return requested == null ? "" : requested.strip();
    }

    private TableSql table(
            Input input,
            DatabaseType target,
            String destination,
            String requestedSchema,
            List<Input> all,
            List<Issue> issues) {
        var object = input.object();
        if (object.columns().isEmpty()) throw new Rejected("DEFINITION_UNAVAILABLE", "");
        if (input.sourceType() != target) validateConvertedTable(input, target, all);
        var lines = new ArrayList<String>();
        var foreignKeys = new StringBuilder();
        var dependencies = new LinkedHashSet<String>();
        String name = qualified(target, destination, object.identity().objectName());
        var columnNames =
                object.columns().stream()
                        .map(MetadataSnapshot.Column::name)
                        .collect(java.util.stream.Collectors.toSet());
        var identityColumns = new HashSet<String>();
        for (var c : object.columns()) {
            String column = column(input, target, destination, c, issues, identityColumns);
            if (target == DatabaseType.MYSQL && c.comment() != null && !c.comment().isBlank()) {
                if (c.comment().codePointCount(0, c.comment().length()) > 1024)
                    issues.add(new Issue(input.key(), "COMMENT_TOO_LONG", c.name()));
                else column += " COMMENT " + DdlTypes.string(target, c.comment());
            }
            lines.add(column);
        }
        for (var constraint : object.constraints()) {
            var columns =
                    constraint.columns().stream()
                            .map(MetadataSnapshot.ConstraintColumn::columnName)
                            .toList();
            if (!columnNames.containsAll(columns))
                throw new Rejected("CONSTRAINT_UNSUPPORTED", constraint.name());
            String body;
            if (notNullConstraint(input.sourceType(), constraint)) {
                // PostgreSQL 18 catalogs named NOT NULL constraints separately from attnotnull.
                if (columns.size() != 1
                        || object.columns().stream()
                                .noneMatch(
                                        c ->
                                                c.name().equals(columns.getFirst())
                                                        && Boolean.FALSE.equals(c.nullable())))
                    throw new Rejected("CONSTRAINT_UNSUPPORTED", constraint.name());
                if (constraint.name() != null && !constraint.name().isBlank())
                    issues.add(new Issue(input.key(), "NOT_NULL_NAME_OMITTED", constraint.name()));
                continue;
            } else if (constraint.kind().equals("CHECK")) {
                String expr = constraint.expression();
                if (expr == null || expr.isBlank())
                    throw new Rejected("CONSTRAINT_UNSUPPORTED", constraint.name());
                expr = expr.replaceFirst("(?i)^CHECK\\s*", "");
                body = "CHECK (" + expression(expr, input, target, destination) + ")";
            } else {
                if (columns.isEmpty())
                    throw new Rejected("CONSTRAINT_UNSUPPORTED", constraint.name());
                String names = String.join(", ", columns.stream().map(c -> q(target, c)).toList());
                body =
                        switch (constraint.kind()) {
                            case "PRIMARY_KEY", "UNIQUE" ->
                                    (constraint.kind().equals("PRIMARY_KEY")
                                                    ? "PRIMARY KEY"
                                                    : "UNIQUE")
                                            + clustered(input, target, constraint)
                                            + " ("
                                            + names
                                            + ")";
                            case "FOREIGN_KEY" -> {
                                var referenced =
                                        all.stream()
                                                .filter(
                                                        i ->
                                                                i.sourceType() == input.sourceType()
                                                                        && i.object()
                                                                                .identity()
                                                                                .equals(
                                                                                        constraint
                                                                                                .reference()))
                                                .findFirst()
                                                .orElseThrow(
                                                        () ->
                                                                new Rejected(
                                                                        "DEPENDENCY_MISSING",
                                                                        constraint.name()
                                                                                + " → "
                                                                                + (constraint
                                                                                                        .reference()
                                                                                                == null
                                                                                        ? ""
                                                                                        : constraint
                                                                                                .reference()
                                                                                                .objectName())));
                                if (!referenced.object().identity().objectType().equals("TABLE"))
                                    throw new Rejected("CONSTRAINT_UNSUPPORTED", constraint.name());
                                var referenceColumns =
                                        referenced.object().columns().stream()
                                                .map(MetadataSnapshot.Column::name)
                                                .collect(java.util.stream.Collectors.toSet());
                                if (constraint.columns().stream()
                                        .anyMatch(
                                                c ->
                                                        !referenceColumns.contains(
                                                                c.referencedColumnName())))
                                    throw new Rejected("CONSTRAINT_UNSUPPORTED", constraint.name());
                                dependencies.add(referenced.key());
                                yield "FOREIGN KEY ("
                                        + names
                                        + ") REFERENCES "
                                        + qualified(
                                                target,
                                                schema(referenced, target, requestedSchema),
                                                referenced.object().identity().objectName())
                                        + " ("
                                        + String.join(
                                                ", ",
                                                constraint.columns().stream()
                                                        .map(
                                                                c ->
                                                                        q(
                                                                                target,
                                                                                c
                                                                                        .referencedColumnName()))
                                                        .toList())
                                        + ")"
                                        + action(
                                                constraint.updateRule(),
                                                target,
                                                true,
                                                constraint.name())
                                        + action(
                                                constraint.deleteRule(),
                                                target,
                                                false,
                                                constraint.name());
                            }
                            default ->
                                    throw new Rejected("CONSTRAINT_UNSUPPORTED", constraint.name());
                        };
            }
            String named =
                    constraint.name() == null || constraint.name().isBlank()
                            ? body
                            : "CONSTRAINT " + q(target, constraint.name()) + " " + body;
            if (constraint.kind().equals("FOREIGN_KEY"))
                foreignKeys
                        .append("ALTER TABLE ")
                        .append(name)
                        .append(" ADD ")
                        .append(named)
                        .append(";\n");
            else lines.add(named);
        }
        // MySQL requires an auto-increment key to exist in the CREATE TABLE itself.
        for (var c : object.columns())
            if (target == DatabaseType.MYSQL && identityColumns.contains(c.name())) {
                boolean keyed =
                        object.constraints().stream()
                                .anyMatch(
                                        k ->
                                                Set.of("PRIMARY_KEY", "UNIQUE").contains(k.kind())
                                                        && !k.columns().isEmpty()
                                                        && k.columns()
                                                                .getFirst()
                                                                .columnName()
                                                                .equals(c.name()));
                if (!keyed) {
                    var index =
                            object.indexes().stream()
                                    .filter(
                                            i ->
                                                    !i.columns().isEmpty()
                                                            && c.name()
                                                                    .equals(
                                                                            i.columns()
                                                                                    .getFirst()
                                                                                    .columnName()))
                                    .findFirst()
                                    .orElseThrow(
                                            () -> new Rejected("IDENTITY_UNSUPPORTED", c.name()));
                    lines.add(indexClause(input, target, index, destination, true));
                }
            }
        String sql = "CREATE TABLE " + name + " (\n  " + String.join(",\n  ", lines) + "\n)";
        if (target == DatabaseType.MYSQL) {
            if (input.sourceType() == target) {
                String engine = object.properties().get("engine"),
                        coll = object.properties().get("collation");
                if (engine != null && engine.matches("[A-Za-z][A-Za-z0-9_]*"))
                    sql += " ENGINE=" + engine;
                if (coll != null && coll.matches("[A-Za-z][A-Za-z0-9_]*"))
                    sql += " COLLATE=" + coll;
                else sql += " CHARACTER SET utf8mb4";
            } else sql += " CHARACTER SET utf8mb4";
            if (object.comment() != null && !object.comment().isBlank()) {
                if (object.comment().codePointCount(0, object.comment().length()) > 2048)
                    issues.add(new Issue(input.key(), "COMMENT_TOO_LONG", ""));
                else sql += " COMMENT=" + DdlTypes.string(target, object.comment());
            }
        }
        sql += ";\n";
        for (var index : object.indexes()) {
            if (constraintIndex(object, index)) continue;
            if (target == DatabaseType.MYSQL
                    && object.columns().stream()
                            .anyMatch(
                                    c ->
                                            identityColumns.contains(c.name())
                                                    && !index.columns().isEmpty()
                                                    && c.name()
                                                            .equals(
                                                                    index.columns()
                                                                            .getFirst()
                                                                            .columnName()))
                    && lines.stream()
                            .anyMatch(
                                    l ->
                                            l.startsWith("KEY " + q(target, index.name()))
                                                    || l.startsWith(
                                                            "UNIQUE KEY "
                                                                    + q(target, index.name()))))
                continue;
            try {
                sql += indexClause(input, target, index, destination, false) + ";\n";
            } catch (Rejected e) {
                if (Boolean.TRUE.equals(index.uniqueFlag())) throw e;
                issues.add(new Issue(input.key(), e.code, index.name()));
            }
        }
        if (target != DatabaseType.MYSQL) sql += comments(input, target, destination, issues);
        return new TableSql(sql, foreignKeys.toString(), dependencies);
    }

    private String column(
            Input input,
            DatabaseType target,
            String destination,
            MetadataSnapshot.Column c,
            List<Issue> issues,
            Set<String> identities) {
        // Base type and name must be reliable even when optional behavior is omitted.
        String mappedType = CompatibleDdlTypes.type(input, target, c, issues);
        String base = q(target, c.name()) + " " + mappedType;
        String generation = null;
        boolean generated = false;
        try {
            generation = generation(input.sourceType(), c);
            generated = generation != null;
            if (generated) {
                if (input.sourceType() != target)
                    throw new Rejected("GENERATED_UNSUPPORTED", c.name());
                String expr = expression(generation, input, target, destination);
                return target == DatabaseType.SQLSERVER
                        ? q(target, c.name()) + " AS (" + expr + ")"
                        : base
                                + " GENERATED ALWAYS AS ("
                                + expr
                                + ")"
                                + (target == DatabaseType.ORACLE
                                        ? " VIRTUAL"
                                        : "v".equals(c.properties().get("generated"))
                                                        || c.identityExpr() != null
                                                                && c.identityExpr()
                                                                        .toUpperCase(Locale.ROOT)
                                                                        .contains("VIRTUAL")
                                                ? " VIRTUAL"
                                                : " STORED");
            }
        } catch (Rejected e) {
            generated = true;
            issues.add(new Issue(input.key(), "GENERATED_OMITTED", c.name()));
        }
        String sql =
                base
                        + optional(
                                input,
                                c,
                                "COLLATION_OMITTED",
                                issues,
                                () -> collation(input.sourceType(), target, c));
        if (!generated) {
            String identity =
                    optional(
                            input,
                            c,
                            "IDENTITY_OMITTED",
                            issues,
                            () -> {
                                String value = DdlTypes.identitySql(input.sourceType(), target, c);
                                if (!value.isEmpty()
                                        && target == DatabaseType.MYSQL
                                        && !hasIdentityKey(input.object(), c.name()))
                                    throw new Rejected("IDENTITY_UNSUPPORTED", c.name());
                                return value;
                            });
            if (!identity.isEmpty()) identities.add(c.name());
            sql += identity;
            String def =
                    optional(
                            input,
                            c,
                            "DEFAULT_OMITTED",
                            issues,
                            () -> {
                                String value = DdlTypes.defaultSql(input.sourceType(), target, c);
                                if (input.sourceType() != target
                                        && target == DatabaseType.MYSQL
                                        && (mappedType.contains("TEXT")
                                                || mappedType.contains("BLOB")
                                                || mappedType.equals("JSON"))
                                        && !value.isEmpty()
                                        && !value.equals("NULL"))
                                    throw new Rejected("DEFAULT_UNSUPPORTED", c.name());
                                return value;
                            });
            if (!def.isEmpty()) {
                sql += " DEFAULT " + def;
                if (DdlTypes.convertedTimeDefault(input.sourceType(), target, c) != null)
                    issues.add(new Issue(input.key(), "DEFAULT_TIME_REVIEW", c.name()));
            }
        }
        if (Boolean.FALSE.equals(c.nullable())) sql += " NOT NULL";
        if (input.sourceType() == DatabaseType.MYSQL
                && c.identityExpr() != null
                && java.util.regex.Pattern.compile("(?i)\\bon\\s+update\\b")
                        .matcher(c.identityExpr())
                        .find()) {
            var update =
                    java.util.regex.Pattern.compile(
                                    "(?i)\\bon\\s+update\\s+(CURRENT_TIMESTAMP(?:\\([0-6]?\\))?)\\s*$")
                            .matcher(c.identityExpr());
            if (target == DatabaseType.MYSQL && update.find())
                sql += " ON UPDATE " + update.group(1).toUpperCase(Locale.ROOT);
            else issues.add(new Issue(input.key(), "ON_UPDATE_OMITTED", c.name()));
        }
        if (input.sourceType() != target
                && c.normalizedType().equals("BOOLEAN")
                && Set.of(DatabaseType.MYSQL, DatabaseType.ORACLE).contains(target))
            sql += " CHECK (" + q(target, c.name()) + " IN (0,1))";
        return sql;
    }

    private void validateConvertedTable(Input input, DatabaseType target, List<Input> all) {
        int maxColumns =
                switch (target) {
                    case MYSQL -> 1017;
                    case POSTGRESQL -> 1600;
                    case ORACLE -> 1000;
                    case SQLSERVER -> 1024;
                };
        if (input.object().columns().size() > maxColumns)
            throw new Rejected("ROW_SHAPE_UNSUPPORTED", "");
        var types = new LinkedHashMap<String, String>();
        for (var c : input.object().columns())
            types.put(
                    c.name(),
                    CompatibleDdlTypes.map(input.sourceType(), target, c, input.oracleUnicode())
                            .sql());
        if (target == DatabaseType.MYSQL
                && types.values().stream().mapToLong(t -> inlineBytes(t, target)).sum()
                                + (types.size() + 7) / 8
                        > 65535) throw new Rejected("ROW_SHAPE_UNSUPPORTED", "");
        for (var constraint : input.object().constraints()) {
            if (Set.of("PRIMARY_KEY", "UNIQUE", "FOREIGN_KEY").contains(constraint.kind())) {
                var keys =
                        constraint.columns().stream()
                                .map(MetadataSnapshot.ConstraintColumn::columnName)
                                .toList();
                validateKeyTypes(types, keys, target, "CONSTRAINT_UNSUPPORTED", constraint.name());
            }
            if (constraint.kind().equals("FOREIGN_KEY")) {
                var parent =
                        all.stream()
                                .filter(
                                        v ->
                                                v.sourceType() == input.sourceType()
                                                        && v.object()
                                                                .identity()
                                                                .equals(constraint.reference()))
                                .findFirst();
                if (parent.isEmpty())
                    continue; // Existing dependency reporting supplies the locator.
                for (var pair : constraint.columns()) {
                    var parentColumn =
                            parent.get().object().columns().stream()
                                    .filter(c -> c.name().equals(pair.referencedColumnName()))
                                    .findFirst();
                    if (parentColumn.isEmpty()) continue;
                    String parentType =
                            CompatibleDdlTypes.map(
                                            parent.get().sourceType(),
                                            target,
                                            parentColumn.get(),
                                            parent.get().oracleUnicode())
                                    .sql();
                    if (!parentType.equals(types.get(pair.columnName())))
                        throw new Rejected("CONSTRAINT_UNSUPPORTED", constraint.name());
                }
            }
        }
    }

    private static long inlineBytes(String type, DatabaseType target) {
        var length =
                java.util.regex.Pattern.compile(
                                "(?:N?VARCHAR2?|N?CHAR|VARBINARY|BINARY|RAW)\\(([0-9]+)(?: CHAR|"
                                        + " BYTE)?\\)")
                        .matcher(type);
        if (length.matches()) {
            long n = Long.parseLong(length.group(1));
            return n * (type.contains("CHAR") ? target == DatabaseType.SQLSERVER ? 2 : 4 : 1) + 2;
        }
        return 32;
    }

    private void validateKeyTypes(
            java.util.Map<String, String> types,
            List<String> names,
            DatabaseType target,
            String code,
            String member) {
        long bytes = 0;
        for (String name : names) {
            String type = types.get(name);
            if (type == null
                    || type.contains("MAX")
                    || type.contains("CLOB")
                    || type.contains("BLOB")
                    || type.equals("JSON")
                    || type.equals("XML")
                    || target != DatabaseType.POSTGRESQL && type.equals("TEXT")
                    || type.endsWith("TEXT") && target == DatabaseType.MYSQL)
                throw new Rejected(code, member);
            bytes += inlineBytes(type, target);
        }
        int max =
                target == DatabaseType.MYSQL
                        ? 3072
                        : target == DatabaseType.SQLSERVER ? 900 : Integer.MAX_VALUE;
        if (bytes > max) throw new Rejected(code, member);
    }

    private boolean hasIdentityKey(MetadataSnapshot.DbObject object, String name) {
        return object.constraints().stream()
                        .anyMatch(
                                k ->
                                        Set.of("PRIMARY_KEY", "UNIQUE").contains(k.kind())
                                                && !k.columns().isEmpty()
                                                && k.columns().getFirst().columnName().equals(name))
                || object.indexes().stream()
                        .anyMatch(
                                i ->
                                        !i.columns().isEmpty()
                                                && name.equals(
                                                        i.columns().getFirst().columnName()));
    }

    private boolean notNullConstraint(DatabaseType source, MetadataSnapshot.Constraint constraint) {
        if (constraint.kind().equals("NOT_NULL")) return true;
        // Older PostgreSQL snapshots predate contype='n' classification. Recognize
        // only an exact single-column NOT NULL declaration; other OTHER constraints
        // remain unsupported. The caller also verifies the column's nullable flag.
        if (source != DatabaseType.POSTGRESQL
                || !constraint.kind().equals("OTHER")
                || constraint.columns().size() != 1
                || constraint.expression() == null) return false;
        String expression = constraint.expression().strip();
        var match =
                java.util.regex.Pattern.compile("(?is)^NOT\\s+NULL\\s+(.+)$").matcher(expression);
        if (!match.matches()) return false;
        String name = constraint.columns().getFirst().columnName();
        return match.group(1).equals(name) || match.group(1).equals(q(source, name));
    }

    private String optional(
            Input input,
            MetadataSnapshot.Column column,
            String code,
            List<Issue> issues,
            java.util.function.Supplier<String> render) {
        try {
            return render.get();
        } catch (Rejected e) {
            issues.add(new Issue(input.key(), code, column.name()));
            return "";
        }
    }

    private boolean constraintIndex(
            MetadataSnapshot.DbObject object, MetadataSnapshot.Index index) {
        return "true".equals(index.properties().get("constraintOwned"))
                || object.constraints().stream()
                        .anyMatch(
                                c ->
                                        Set.of("PRIMARY_KEY", "UNIQUE").contains(c.kind())
                                                && (index.name().equals(c.name())
                                                        || index.name().equals("PRIMARY")
                                                                && c.kind().equals("PRIMARY_KEY")));
    }

    private String clustered(
            Input input, DatabaseType target, MetadataSnapshot.Constraint constraint) {
        if (target != DatabaseType.SQLSERVER || input.sourceType() != target) return "";
        return input.object().indexes().stream()
                .filter(
                        i ->
                                i.name().equals(constraint.name())
                                        && Set.of("CLUSTERED", "NONCLUSTERED").contains(i.method()))
                .map(i -> " " + i.method())
                .findFirst()
                .orElse("");
    }

    private String generation(DatabaseType source, MetadataSnapshot.Column c) {
        String expr = c.properties().get("generation_expression");
        if (expr != null && !expr.isBlank()) return expr;
        expr = c.properties().get("computed_expr");
        if (expr != null && !expr.isBlank()) return expr;
        if (!c.properties().getOrDefault("generated", "").isBlank()
                        && !Set.of("NEVER", "NO", "N", "0", "false")
                                .contains(c.properties().get("generated"))
                || "YES".equals(c.properties().get("virtual_column"))) {
            if (c.defaultExpr() == null || c.defaultExpr().isBlank())
                throw new Rejected("GENERATED_UNSUPPORTED", c.name());
            return c.defaultExpr();
        }
        if (source == DatabaseType.MYSQL
                && c.identityExpr() != null
                && c.identityExpr().matches("(?i).*\\b(?:STORED|VIRTUAL) GENERATED\\b.*"))
            throw new Rejected("GENERATED_UNSUPPORTED", c.name());
        return null;
    }

    private String collation(DatabaseType source, DatabaseType target, MetadataSnapshot.Column c) {
        if (source != target) return "";
        String prefix = "";
        String charset = c.properties().get("character_set_name");
        if (target == DatabaseType.MYSQL && charset != null && !charset.isBlank()) {
            if (!charset.matches("[A-Za-z_][A-Za-z0-9_]*"))
                throw new Rejected("COLLATION_UNSUPPORTED", c.name());
            prefix = " CHARACTER SET " + q(target, charset);
        }
        String value =
                c.properties().getOrDefault("collation", c.properties().get("collation_name"));
        if (value == null || value.isBlank()) return prefix;
        if (!value.matches(
                "(?:[A-Za-z_][A-Za-z0-9_]*|\"(?:[^\"]|\"\")+\")(?:\\.(?:[A-Za-z_][A-Za-z0-9_]*|\"(?:[^\"]|\"\")+\"))?"))
            throw new Rejected("COLLATION_UNSUPPORTED", c.name());
        if (target == DatabaseType.POSTGRESQL) return " COLLATE " + value;
        if (value.matches("[A-Za-z_][A-Za-z0-9_]*")) return prefix + " COLLATE " + q(target, value);
        throw new Rejected("COLLATION_UNSUPPORTED", c.name());
    }

    private String action(String value, DatabaseType target, boolean update, String member) {
        String action =
                value == null ? "NO ACTION" : value.replace('_', ' ').toUpperCase(Locale.ROOT);
        if (Set.of("NO ACTION", "RESTRICT").contains(action)) return "";
        if (target == DatabaseType.ORACLE && update
                || !Set.of("CASCADE", "SET NULL", "SET DEFAULT").contains(action)
                || action.equals("SET DEFAULT")
                        && (target == DatabaseType.MYSQL || target == DatabaseType.ORACLE))
            throw new Rejected("CONSTRAINT_UNSUPPORTED", member);
        return " ON " + (update ? "UPDATE " : "DELETE ") + action;
    }

    private String expression(String value, Input owner, DatabaseType target, String destination) {
        try {
            var id = owner.object().identity();
            var table =
                    new QueryTable(
                            owner.key(),
                            id.catalog(),
                            id.schema(),
                            id.objectName(),
                            target == DatabaseType.MYSQL ? destination : null,
                            destination,
                            id.objectName(),
                            owner.object().columns().stream()
                                    .map(
                                            c ->
                                                    new QueryTable.Column(
                                                            c.name(), c.normalizedType(), "NONE"))
                                    .toList());
            String from = q(owner.sourceType(), id.objectName());
            var plan =
                    planner.planDdl(
                            "SELECT ("
                                    + value
                                    + ") AS "
                                    + q(owner.sourceType(), "__idict_expression")
                                    + " FROM "
                                    + from,
                            List.of(),
                            owner.sourceType(),
                            target,
                            List.of(table));
            if (plan.columnOrigins().size() != 1
                    || !plan.resourceKeys().equals(Set.of(owner.key())))
                throw new Rejected("EXPRESSION_UNSUPPORTED", "");
            String sql = plan.sql(), marker = " AS " + q(target, "__idict_expression");
            int end = sql.lastIndexOf(marker);
            if (!sql.startsWith("SELECT ") || end < 7)
                throw new Rejected("EXPRESSION_UNSUPPORTED", "");
            String scalar = scalarProjection(sql.substring(7, end), q(target, id.objectName()));
            return bind(plan, target, scalar);
        } catch (RuntimeException e) {
            throw new Rejected("EXPRESSION_UNSUPPORTED", "");
        }
    }

    /**
     * The query compiler emits only quoted identifiers and parameter slots. Remove only the known
     * row qualifier; reject subqueries and aggregates, which are not row expressions.
     */
    private String scalarProjection(String sql, String owner) {
        var out = new StringBuilder();
        var keywords = new StringBuilder();
        for (int i = 0; i < sql.length(); ) {
            char ch = sql.charAt(i);
            if (ch == '"' || ch == '`' || ch == '[') {
                char close = ch == '[' ? ']' : ch;
                int start = i++;
                while (i < sql.length()) {
                    if (sql.charAt(i++) == close) {
                        if (i < sql.length() && sql.charAt(i) == close) i++;
                        else break;
                    }
                }
                String token = sql.substring(start, i);
                if (token.equals(owner) && i < sql.length() && sql.charAt(i) == '.') i++;
                else out.append(token);
                keywords.append(' ');
            } else {
                out.append(ch);
                keywords.append(ch);
                i++;
            }
        }
        if (java.util.regex.Pattern.compile("(?i)\\b(?:SELECT|COUNT|SUM|AVG|MIN|MAX)\\b")
                .matcher(keywords)
                .find()) throw new Rejected("EXPRESSION_UNSUPPORTED", "");
        return out.toString();
    }

    private String indexClause(
            Input input,
            DatabaseType target,
            MetadataSnapshot.Index index,
            String destination,
            boolean inline) {
        if (input.sourceType() != target) {
            var types = new LinkedHashMap<String, String>();
            for (var c : input.object().columns())
                types.put(
                        c.name(),
                        CompatibleDdlTypes.map(input.sourceType(), target, c, input.oracleUnicode())
                                .sql());
            validateKeyTypes(
                    types,
                    index.columns().stream()
                            .filter(c -> !Boolean.TRUE.equals(c.includedFlag()))
                            .map(MetadataSnapshot.IndexColumn::columnName)
                            .toList(),
                    target,
                    "INDEX_UNSUPPORTED",
                    index.name());
        }
        String method = index.method() == null ? "" : index.method().toUpperCase(Locale.ROOT);
        boolean same = input.sourceType() == target;
        boolean ordinary =
                Set.of("", "BTREE", "NORMAL", "NONCLUSTERED", "CLUSTERED").contains(method);
        if (Set.of("1", "true").contains(index.properties().getOrDefault("disabled", "0"))
                || Set.of("f", "false", "0")
                        .contains(index.properties().getOrDefault("valid", "true")))
            throw new Rejected("INDEX_UNSUPPORTED", index.name());
        if (!ordinary || index.columns().isEmpty())
            throw new Rejected("INDEX_UNSUPPORTED", index.name());
        if (java.util.regex.Pattern.compile("(?i)\\b(?:NULLS|COLLATE|TABLESPACE|WITH)\\b")
                .matcher(index.properties().getOrDefault("definition", ""))
                .find()) throw new Rejected("INDEX_UNSUPPORTED", index.name());
        var keys = new ArrayList<String>();
        var include = new ArrayList<String>();
        Set<String> columns =
                input.object().columns().stream()
                        .map(MetadataSnapshot.Column::name)
                        .collect(java.util.stream.Collectors.toSet());
        for (var c : index.columns()) {
            if (Boolean.TRUE.equals(c.includedFlag())) {
                if (!Set.of(DatabaseType.POSTGRESQL, DatabaseType.SQLSERVER).contains(target)
                        || !columns.contains(c.columnName()))
                    throw new Rejected("INDEX_UNSUPPORTED", index.name());
                include.add(q(target, c.columnName()));
                continue;
            }
            String key;
            if (c.columnName() != null && columns.contains(c.columnName()))
                key = q(target, c.columnName());
            else if (same
                    && target != DatabaseType.SQLSERVER
                    && c.expression() != null
                    && !c.expression().isBlank())
                key = "(" + expression(c.expression(), input, target, destination) + ")";
            else throw new Rejected("INDEX_UNSUPPORTED", index.name());
            String prefix = index.properties().get("prefixLength." + c.ordinal());
            if (prefix != null) {
                if (target != DatabaseType.MYSQL || !prefix.matches("[1-9][0-9]*"))
                    throw new Rejected("INDEX_UNSUPPORTED", index.name());
                key += "(" + prefix + ")";
            }
            if (c.direction() != null && !Set.of("ASC", "DESC").contains(c.direction()))
                throw new Rejected("INDEX_UNSUPPORTED", index.name());
            keys.add(key + ("DESC".equals(c.direction()) ? " DESC" : ""));
        }
        if (keys.isEmpty()) throw new Rejected("INDEX_UNSUPPORTED", index.name());
        String sql =
                (Boolean.TRUE.equals(index.uniqueFlag()) ? "UNIQUE " : "")
                        + (inline
                                ? "KEY "
                                : same && target == DatabaseType.SQLSERVER && !method.isBlank()
                                        ? method + " INDEX "
                                        : "INDEX ")
                        + (target == DatabaseType.ORACLE
                                ? qualified(target, destination, index.name())
                                : q(target, index.name()));
        if (!inline)
            sql =
                    "CREATE "
                            + sql
                            + " ON "
                            + qualified(
                                    target, destination, input.object().identity().objectName());
        sql += " (" + String.join(", ", keys) + ")";
        if (!include.isEmpty()) sql += " INCLUDE (" + String.join(", ", include) + ")";
        if (index.predicate() != null && !index.predicate().isBlank()) {
            if (!same || !Set.of(DatabaseType.POSTGRESQL, DatabaseType.SQLSERVER).contains(target))
                throw new Rejected("INDEX_UNSUPPORTED", index.name());
            sql += " WHERE " + expression(index.predicate(), input, target, destination);
        }
        if (same && target == DatabaseType.MYSQL && "NO".equals(index.properties().get("visible")))
            sql += " INVISIBLE";
        return sql;
    }

    private String comments(
            Input input, DatabaseType target, String destination, List<Issue> issues) {
        if (target == DatabaseType.MYSQL) return "";
        var sql = new StringBuilder();
        var values = new LinkedHashMap<String, String>();
        if (input.object().comment() != null) values.put("", input.object().comment());
        input.object()
                .columns()
                .forEach(
                        c -> {
                            if (c.comment() != null) values.put(c.name(), c.comment());
                        });
        for (var entry : values.entrySet()) {
            String text = entry.getValue();
            if (text.isBlank()) continue;
            if (target == DatabaseType.ORACLE && text.getBytes(StandardCharsets.UTF_8).length > 4000
                    || target == DatabaseType.SQLSERVER && text.length() * 2 > 7500) {
                issues.add(new Issue(input.key(), "COMMENT_TOO_LONG", entry.getKey()));
                continue;
            }
            if (target == DatabaseType.SQLSERVER) {
                if ((destination == null || destination.isBlank()) && sql.isEmpty()) {
                    sql.append("DECLARE @idict_schema sysname = OBJECT_SCHEMA_NAME(OBJECT_ID(")
                            .append(
                                    DdlTypes.string(
                                            target,
                                            q(target, input.object().identity().objectName())))
                            .append("));\n");
                }
                sql.append("EXEC sys.sp_addextendedproperty @name=N'MS_Description', @value=")
                        .append(DdlTypes.string(target, text))
                        .append(", @level0type=N'SCHEMA', @level0name=")
                        .append(
                                destination == null || destination.isBlank()
                                        ? "@idict_schema"
                                        : DdlTypes.string(target, destination))
                        .append(", @level1type=")
                        .append(DdlTypes.string(target, input.object().identity().objectType()))
                        .append(", @level1name=")
                        .append(DdlTypes.string(target, input.object().identity().objectName()));
                if (!entry.getKey().isEmpty())
                    sql.append(", @level2type=N'COLUMN', @level2name=")
                            .append(DdlTypes.string(target, entry.getKey()));
            } else
                sql.append("COMMENT ON ")
                        .append(
                                entry.getKey().isEmpty()
                                        ? (input.object().identity().objectType().equals("VIEW")
                                                        && target == DatabaseType.POSTGRESQL
                                                ? "VIEW "
                                                : "TABLE ")
                                        : "COLUMN ")
                        .append(
                                qualified(
                                        target,
                                        destination,
                                        input.object().identity().objectName()))
                        .append(entry.getKey().isEmpty() ? "" : "." + q(target, entry.getKey()))
                        .append(" IS ")
                        .append(DdlTypes.string(target, text));
            sql.append(";\n");
        }
        return sql.toString();
    }

    private ViewSql view(
            Input input,
            DatabaseType target,
            String schema,
            List<Input> all,
            String requestedSchema,
            boolean nativeMode) {
        String definition = input.object().definition();
        if (definition == null || !"AVAILABLE".equals(input.object().definitionStatus()))
            throw new Rejected("DEFINITION_UNAVAILABLE", "");
        definition = definition.trim().replaceFirst(";\\s*$", "");
        if (definition.toUpperCase(Locale.ROOT).startsWith("CREATE")) {
            var m =
                    java.util.regex.Pattern.compile(
                                    "(?is)^CREATE\\s+(?:OR\\s+(?:REPLACE|ALTER)\\s+)?VIEW\\s+[^;]+?\\s+AS\\s+((?:SELECT|WITH)\\b.*)$")
                            .matcher(definition);
            if (!m.matches()) throw new Rejected("DEFINITION_UNSUPPORTED", "");
            String prefix = definition.substring(0, m.start(1));
            if (java.util.regex.Pattern.compile("(?i)\\bWITH\\b").matcher(prefix).find())
                throw new Rejected("DEFINITION_UNSUPPORTED", "");
            definition = m.group(1);
        }
        var tables =
                all.stream()
                        .filter(
                                i ->
                                        i != input
                                                && i.sourceType() == input.sourceType()
                                                && i.object()
                                                        .identity()
                                                        .objectType()
                                                        .matches("TABLE|VIEW"))
                        .map(
                                i -> {
                                    var id = i.object().identity();
                                    String s = schema(i, target, requestedSchema);
                                    return new QueryTable(
                                            i.key(),
                                            id.catalog(),
                                            id.schema(),
                                            id.objectName(),
                                            target == DatabaseType.MYSQL ? s : null,
                                            s,
                                            id.objectName(),
                                            i.object().columns().stream()
                                                    .map(
                                                            c ->
                                                                    new QueryTable.Column(
                                                                            c.name(),
                                                                            c.normalizedType(),
                                                                            "NONE"))
                                                    .toList());
                                })
                        .toList();
        if (tables.isEmpty()) throw new Rejected("DEPENDENCY_MISSING", "");
        QueryPlan plan;
        try {
            plan = planner.planDdl(definition, List.of(), input.sourceType(), target, tables);
        } catch (RuntimeException e) {
            throw new Rejected("VIEW_UNSUPPORTED_OR_DEPENDENCY_MISSING", "");
        }
        if (plan.columnOrigins().size() != input.object().columns().size())
            throw new Rejected("DEFINITION_UNSUPPORTED", "");
        return new ViewSql(
                "CREATE VIEW "
                        + qualified(target, schema, input.object().identity().objectName())
                        + " ("
                        + String.join(
                                ", ",
                                input.object().columns().stream()
                                        .map(c -> q(target, c.name()))
                                        .toList())
                        + ")"
                        + " AS\n"
                        + bind(plan, target)
                        + ";\n",
                plan.resourceKeys());
    }

    private String bind(QueryPlan plan, DatabaseType target) {
        return bind(plan, target, plan.sql());
    }

    private String bind(QueryPlan plan, DatabaseType target, String template) {
        var sql = new StringBuilder();
        int index = 0;
        char quoted = 0;
        for (int i = 0; i < template.length(); i++) {
            char ch = template.charAt(i);
            if (quoted != 0) {
                sql.append(ch);
                if (ch == quoted) {
                    if (i + 1 < template.length() && template.charAt(i + 1) == quoted)
                        sql.append(template.charAt(++i));
                    else quoted = 0;
                }
            } else if (ch == '"' || ch == '`' || ch == '[') {
                quoted = ch == '[' ? ']' : ch;
                sql.append(ch);
            } else if (ch == '?') {
                var value = plan.parameters().get(index++);
                sql.append(
                        switch (value.type()) {
                            case "NULL" -> "NULL";
                            case "STRING" -> DdlTypes.string(target, value.value());
                            case "INTEGER", "DECIMAL" ->
                                    new java.math.BigDecimal(value.value()).toPlainString();
                            default -> throw new Rejected("EXPRESSION_UNSUPPORTED", "");
                        });
            } else sql.append(ch);
        }
        if (index != plan.parameters().size()) throw new Rejected("EXPRESSION_UNSUPPORTED", "");
        return sql.toString();
    }

    private String qualified(DatabaseType type, String schema, String name) {
        return schema == null || schema.isBlank()
                ? q(type, name)
                : q(type, schema) + "." + q(type, name);
    }

    private String q(DatabaseType type, String name) {
        if (name == null
                || name.isBlank()
                || (type == DatabaseType.ORACLE || type == DatabaseType.POSTGRESQL
                                ? name.getBytes(StandardCharsets.UTF_8).length
                                : name.codePointCount(0, name.length()))
                        > (type == DatabaseType.ORACLE
                                ? 30
                                : type == DatabaseType.POSTGRESQL
                                        ? 63
                                        : type == DatabaseType.MYSQL ? 64 : 128)
                || name.chars().anyMatch(c -> c < 32))
            throw new Rejected("IDENTIFIER_UNSUPPORTED", "");
        return planner.quote(type, name);
    }

    static final class Rejected extends RuntimeException {
        final String code;
        final String member;

        Rejected(String code, String member) {
            this.code = code;
            this.member = member;
        }
    }
}
