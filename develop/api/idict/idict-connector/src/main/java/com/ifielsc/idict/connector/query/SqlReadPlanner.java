// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.connector.query;

import com.ifielsc.idict.connector.IdentifierQuoter;
import com.ifielsc.idict.spi.CollectionException;
import com.ifielsc.idict.spi.DatabaseType;
import com.ifielsc.idict.spi.query.QueryPlan;
import com.ifielsc.idict.spi.query.QueryTable;
import com.ifielsc.idict.spi.query.ReadQueryPlanner;

import net.sf.jsqlparser.expression.Alias;
import net.sf.jsqlparser.expression.BinaryExpression;
import net.sf.jsqlparser.expression.CastExpression;
import net.sf.jsqlparser.expression.DoubleValue;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.Function;
import net.sf.jsqlparser.expression.JdbcParameter;
import net.sf.jsqlparser.expression.LongValue;
import net.sf.jsqlparser.expression.NotExpression;
import net.sf.jsqlparser.expression.NullValue;
import net.sf.jsqlparser.expression.SignedExpression;
import net.sf.jsqlparser.expression.StringValue;
import net.sf.jsqlparser.expression.operators.relational.Between;
import net.sf.jsqlparser.expression.operators.relational.ExistsExpression;
import net.sf.jsqlparser.expression.operators.relational.ExpressionList;
import net.sf.jsqlparser.expression.operators.relational.InExpression;
import net.sf.jsqlparser.expression.operators.relational.IsNullExpression;
import net.sf.jsqlparser.expression.operators.relational.ParenthesedExpressionList;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.schema.Column;
import net.sf.jsqlparser.schema.Table;
import net.sf.jsqlparser.statement.select.AllColumns;
import net.sf.jsqlparser.statement.select.AllTableColumns;
import net.sf.jsqlparser.statement.select.FromItem;
import net.sf.jsqlparser.statement.select.ParenthesedSelect;
import net.sf.jsqlparser.statement.select.PlainSelect;
import net.sf.jsqlparser.statement.select.Select;
import net.sf.jsqlparser.statement.select.SetOperationList;

import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/** Fail-closed AST compiler. No user SQL fragment is executed or copied as an identifier. */
public final class SqlReadPlanner implements ReadQueryPlanner, AutoCloseable {
    private final ThreadPoolExecutor parsers =
            new ThreadPoolExecutor(
                    2,
                    2,
                    0,
                    TimeUnit.SECONDS,
                    new ArrayBlockingQueue<>(8),
                    Thread.ofPlatform().daemon().name("idict-sql-parse-", 0).factory(),
                    new ThreadPoolExecutor.AbortPolicy());
    private static final Map<String, String> OPERATORS =
            Map.ofEntries(
                    Map.entry("EqualsTo", "="),
                    Map.entry("NotEqualsTo", "<>"),
                    Map.entry("GreaterThan", ">"),
                    Map.entry("GreaterThanEquals", ">="),
                    Map.entry("MinorThan", "<"),
                    Map.entry("MinorThanEquals", "<="),
                    Map.entry("AndExpression", "AND"),
                    Map.entry("OrExpression", "OR"),
                    Map.entry("Addition", "+"),
                    Map.entry("Subtraction", "-"),
                    Map.entry("Multiplication", "*"),
                    Map.entry("Division", "/"));
    private static final Set<String> FUNCTIONS =
            Set.of(
                    "COUNT",
                    "SUM",
                    "AVG",
                    "MIN",
                    "MAX",
                    "ABS",
                    "UPPER",
                    "LOWER",
                    "COALESCE",
                    "ROUND");
    private static final Pattern SLOT = Pattern.compile("\u0001([0-9]+)\u0001");

    private static CollectionException rejected() {
        return new CollectionException("QUERY_REJECTED");
    }

    @Override
    public String quote(DatabaseType type, String name) {
        if (name == null
                || name.isBlank()
                || name.length() > 128
                || name.chars().anyMatch(c -> c < 32)
                || name.indexOf('@') >= 0) throw rejected();
        return IdentifierQuoter.quote(type, name);
    }

    @Override
    public QueryPlan plan(
            String sql,
            List<QueryPlan.Parameter> parameters,
            DatabaseType logicalType,
            DatabaseType targetType,
            List<QueryTable> tables) {
        return plan(
                sql,
                parameters,
                logicalType,
                targetType,
                tables,
                false,
                java.util.function.Function.identity());
    }

    @Override
    public QueryPlan planDdl(
            String sql,
            List<QueryPlan.Parameter> parameters,
            DatabaseType logicalType,
            DatabaseType targetType,
            List<QueryTable> tables) {
        return plan(
                sql,
                parameters,
                logicalType,
                targetType,
                tables,
                true,
                java.util.function.Function.identity());
    }

    @Override
    public QueryPlan planLazy(
            String sql,
            List<QueryPlan.Parameter> parameters,
            DatabaseType logicalType,
            DatabaseType targetType,
            List<QueryTable> identities,
            java.util.function.Function<QueryTable, QueryTable> materialize) {
        return plan(sql, parameters, logicalType, targetType, identities, false, materialize);
    }

    private QueryPlan plan(
            String sql,
            List<QueryPlan.Parameter> parameters,
            DatabaseType logicalType,
            DatabaseType targetType,
            List<QueryTable> tables,
            boolean ddl,
            java.util.function.Function<QueryTable, QueryTable> materialize) {
        if (sql == null
                || sql.isBlank()
                || sql.length() > 16384
                || sql.chars().anyMatch(c -> c < 32 && c != '\n' && c != '\r' && c != '\t')
                || parameters == null
                || parameters.size() > 100) throw rejected();
        // This subset intentionally rejects comments, statement separators and link/session syntax.
        if (sql.contains(";")
                || sql.contains("--")
                || sql.contains("/*")
                || sql.contains("*/")
                || sql.contains("@")
                || sql.contains("\\")) throw rejected();
        try {
            var statement =
                    CCJSqlParserUtil.parse(
                            normalizeIdentifierQuotes(sql, logicalType),
                            parsers,
                            p ->
                                    p.withTimeOut(1000)
                                            .withSquareBracketQuotation(
                                                    logicalType == DatabaseType.SQLSERVER)
                                            .withAllowComplexParsing(false));
            if (!(statement instanceof Select select)) throw rejected();
            var compiler =
                    new Compiler(logicalType, targetType, tables, parameters, ddl, materialize);
            var compiled = compiler.select(select, new LinkedHashMap<>(), 0);
            if (compiler.used.isEmpty() || compiler.inputUsed.size() != parameters.size())
                throw rejected();
            List<QueryPlan.Parameter> ordered = new ArrayList<>();
            var slots = SLOT.matcher(compiled.sql());
            StringBuffer prepared = new StringBuffer();
            while (slots.find()) {
                ordered.add(compiler.values.get(Integer.parseInt(slots.group(1))));
                slots.appendReplacement(prepared, "?");
            }
            slots.appendTail(prepared);
            return new QueryPlan(
                    prepared.toString(),
                    List.copyOf(ordered),
                    Set.copyOf(compiler.used.keySet()),
                    List.copyOf(compiler.used.values()),
                    compiled.origins());
        } catch (CollectionException e) {
            throw e;
        } catch (Exception | StackOverflowError e) {
            throw rejected();
        }
    }

    // The parser does not handle doubled backticks/brackets consistently. Normalize only
    // dialect identifier tokens, preserving SQL literals verbatim; the same AST allowlist
    // and exact metadata resolution still validate the resulting statement.
    private String normalizeIdentifierQuotes(String sql, DatabaseType type) {
        if (type != DatabaseType.MYSQL && type != DatabaseType.SQLSERVER) return sql;
        char opening = type == DatabaseType.MYSQL ? '`' : '[';
        char closing = type == DatabaseType.MYSQL ? '`' : ']';
        StringBuilder normalized = new StringBuilder();
        for (int i = 0; i < sql.length(); ) {
            char ch = sql.charAt(i++);
            if (ch == '\'' || ch == '"') {
                normalized.append(ch);
                boolean ended = false;
                while (i < sql.length()) {
                    char next = sql.charAt(i++);
                    normalized.append(next);
                    if (next == ch) {
                        if (i < sql.length() && sql.charAt(i) == ch)
                            normalized.append(sql.charAt(i++));
                        else {
                            ended = true;
                            break;
                        }
                    }
                }
                if (!ended) throw rejected();
            } else if (ch == opening) {
                StringBuilder identifier = new StringBuilder();
                boolean ended = false;
                while (i < sql.length()) {
                    char next = sql.charAt(i++);
                    if (next == closing) {
                        if (i < sql.length() && sql.charAt(i) == closing) {
                            identifier.append(closing);
                            i++;
                        } else {
                            ended = true;
                            break;
                        }
                    } else identifier.append(next);
                }
                if (!ended) throw rejected();
                normalized
                        .append('"')
                        .append(identifier.toString().replace("\"", "\"\""))
                        .append('"');
            } else normalized.append(ch);
        }
        return normalized.toString();
    }

    /**
     * Every unhandled AST property must retain its constructor default, including future library
     * fields.
     */
    private static void only(Object node, String... allowed) {
        Set<String> fields = Set.of(allowed);
        try {
            // AllTableColumns has no zero-argument constructor in JSqlParser 5.3.
            Object blank =
                    node.getClass() == AllTableColumns.class
                            ? new AllTableColumns(new Table(), null, null, null)
                            : node.getClass().getDeclaredConstructor().newInstance();
            for (Class<?> type = node.getClass();
                    type != null
                            && !type.getSimpleName().equals("ASTNodeAccessImpl")
                            && type != Object.class;
                    type = type.getSuperclass()) {
                for (var f : type.getDeclaredFields()) {
                    if (Modifier.isStatic(f.getModifiers())
                            || f.isSynthetic()
                            || fields.contains(f.getName())) continue;
                    f.setAccessible(true);
                    if (!Objects.deepEquals(f.get(node), f.get(blank))) throw rejected();
                }
            }
        } catch (CollectionException e) {
            throw e;
        } catch (Exception e) {
            throw rejected();
        }
    }

    private static final QueryPlan.ColumnOrigin UNKNOWN_ORIGIN =
            new QueryPlan.ColumnOrigin(null, null);

    private record Compiled(
            String sql, List<String> columns, List<QueryPlan.ColumnOrigin> origins) {}

    private record Binding(
            String alias,
            List<QueryTable.Column> columns,
            Map<String, QueryPlan.ColumnOrigin> origins) {}

    private record Resolved(Binding table, QueryTable.Column column) {}

    private final class Compiler {
        final DatabaseType logical, target;
        final boolean ddl;
        final List<QueryTable> tables;
        final java.util.function.Function<QueryTable, QueryTable> materialize;
        final List<QueryPlan.Parameter> input;
        final List<QueryPlan.Parameter> values = new ArrayList<>();
        final Set<Integer> inputUsed = new HashSet<>();
        final Map<String, QueryTable> used = new LinkedHashMap<>();
        int nodes;

        Compiler(
                DatabaseType logical,
                DatabaseType target,
                List<QueryTable> tables,
                List<QueryPlan.Parameter> input,
                boolean ddl,
                java.util.function.Function<QueryTable, QueryTable> materialize) {
            this.materialize = materialize;
            this.ddl = ddl;
            this.logical = logical;
            this.target = target;
            this.tables = tables;
            this.input = input;
        }

        void bound(int depth) {
            if (depth > 16 || ++nodes > 1200) throw rejected();
        }

        String q(String value) {
            return quote(target, value);
        }

        String identifier(String raw) {
            if (raw == null) throw rejected();
            if (raw.startsWith("\"") && raw.endsWith("\""))
                return raw.substring(1, raw.length() - 1).replace("\"\"", "\"");
            if (raw.startsWith("`") && raw.endsWith("`"))
                return raw.substring(1, raw.length() - 1).replace("``", "`");
            if (raw.startsWith("[") && raw.endsWith("]"))
                return raw.substring(1, raw.length() - 1).replace("]]", "]");
            return switch (logical) {
                case POSTGRESQL -> raw.toLowerCase(Locale.ROOT);
                case ORACLE -> raw.toUpperCase(Locale.ROOT);
                default -> raw;
            };
        }

        boolean same(String raw, String stored) {
            return stored != null
                    && (logical == DatabaseType.SQLSERVER
                            ? identifier(raw).equalsIgnoreCase(stored)
                            : identifier(raw).equals(stored));
        }

        String alias(Alias a, String fallback) {
            if (a == null) return fallback;
            if (a.getAliasColumns() != null && !a.getAliasColumns().isEmpty()) throw rejected();
            String name = identifier(a.getName());
            q(name);
            return name;
        }

        String parameter(QueryPlan.Parameter p) {
            if (p == null
                    || p.type() == null
                    || !Set.of(
                                    "NULL",
                                    "STRING",
                                    "INTEGER",
                                    "DECIMAL",
                                    "BOOLEAN",
                                    "DATE",
                                    "TIME",
                                    "TIMESTAMP",
                                    "TIMESTAMP_TZ")
                            .contains(p.type())
                    || p.value() != null && p.value().length() > 4096) throw rejected();
            if (p.type().equals("NULL") ? p.value() != null : p.value() == null) throw rejected();
            values.add(p);
            return "\u0001" + (values.size() - 1) + "\u0001";
        }

        Compiled select(Select s, Map<String, Compiled> inherited, int depth) {
            bound(depth);
            var ctes = new LinkedHashMap<>(inherited);
            List<String> with = new ArrayList<>();
            if (s.getWithItemsList() != null) {
                if (s.getWithItemsList().size() > 16) throw rejected();
                for (var item : s.getWithItemsList()) {
                    only(item, "statement", "alias");
                    if (!(item.getParenthesedStatement() instanceof ParenthesedSelect child))
                        throw rejected();
                    String name = alias(item.getAlias(), null);
                    if (name == null || ctes.containsKey(name)) throw rejected();
                    Compiled value = select(child, ctes, depth + 1);
                    ctes.put(name, value);
                    with.add(q(name) + " AS (" + value.sql() + ")");
                }
            }
            Compiled result;
            if (s instanceof ParenthesedSelect p) {
                only(p, "select", "alias", "withItemsList");
                result = select(p.getSelect(), ctes, depth + 1);
            } else if (s instanceof SetOperationList set) {
                only(set, "selects", "operations", "withItemsList");
                if (set.getSelects().size() > 8
                        || set.getOperations().size() != set.getSelects().size() - 1)
                    throw rejected();
                List<String> sql = new ArrayList<>();
                List<String> columns = null;
                List<QueryPlan.ColumnOrigin> origins = null;
                for (int i = 0; i < set.getSelects().size(); i++) {
                    Compiled child = select(set.getSelects().get(i), ctes, depth + 1);
                    if (columns == null) {
                        columns = child.columns();
                        origins = new ArrayList<>(child.origins());
                    } else {
                        if (columns.size() != child.columns().size()) throw rejected();
                        for (int column = 0; column < origins.size(); column++)
                            if (!origins.get(column).equals(child.origins().get(column)))
                                origins.set(column, UNKNOWN_ORIGIN);
                    }
                    if (i > 0) {
                        String op = set.getOperations().get(i - 1).toString();
                        if (!Set.of("UNION", "UNION ALL", "INTERSECT", "EXCEPT").contains(op))
                            throw rejected();
                        if (target == DatabaseType.ORACLE && op.equals("EXCEPT")) op = "MINUS";
                        sql.add(op);
                    }
                    sql.add(child.sql());
                }
                result = new Compiled(String.join(" ", sql), columns, List.copyOf(origins));
            } else if (s instanceof PlainSelect p) {
                only(
                        p,
                        "distinct",
                        "selectItems",
                        "fromItem",
                        "joins",
                        "where",
                        "groupBy",
                        "having",
                        "orderByElements",
                        "withItemsList");
                if (p.getSelectItems() == null
                        || p.getSelectItems().isEmpty()
                        || p.getSelectItems().size() > 100
                        || p.getFromItem() == null) throw rejected();
                var scope = new LinkedHashMap<String, Binding>();
                String from = from(p.getFromItem(), ctes, scope, depth + 1);
                if (p.getJoins() != null) {
                    if (p.getJoins().size() > 12) throw rejected();
                    for (var j : p.getJoins()) {
                        only(
                                j,
                                "onExpressions",
                                "outer",
                                "left",
                                "right",
                                "full",
                                "inner",
                                "simple",
                                "cross",
                                "fromItem");
                        String joined = from(j.getRightItem(), ctes, scope, depth + 1);
                        boolean cross = j.isCross() || j.isSimple();
                        String kind =
                                cross
                                        ? "CROSS"
                                        : j.isLeft()
                                                ? "LEFT"
                                                : j.isRight()
                                                        ? "RIGHT"
                                                        : j.isFull() ? "FULL" : "INNER";
                        if (cross && !j.getOnExpressions().isEmpty()
                                || !cross && j.getOnExpressions().isEmpty()) throw rejected();
                        from += " " + kind + " JOIN " + joined;
                        if (!cross) {
                            List<String> on = new ArrayList<>();
                            for (var e : j.getOnExpressions())
                                on.add(expression(e, scope, ctes, false, depth + 1));
                            from += " ON " + String.join(" AND ", on);
                        }
                    }
                }
                List<String> projection = new ArrayList<>(), names = new ArrayList<>();
                List<QueryPlan.ColumnOrigin> origins = new ArrayList<>();
                for (var item : p.getSelectItems()) {
                    only(item, "expression", "alias");
                    Expression e = item.getExpression();
                    if (e instanceof AllColumns all) {
                        if (item.getAlias() != null) throw rejected();
                        if (all instanceof AllTableColumns at) {
                            only(at, "table");
                            only(at.getTable(), "partItems", "partDelimiters");
                            if (at.getTable().getNameParts().size() != 1) throw rejected();
                            expand(
                                    binding(at.getTable().getName(), scope),
                                    projection,
                                    names,
                                    origins);
                        } else {
                            only(all);
                            for (var b : scope.values()) expand(b, projection, names, origins);
                        }
                    } else {
                        String name =
                                alias(
                                        item.getAlias(),
                                        e instanceof Column col
                                                ? resolve(col, scope).column().name()
                                                : "c" + (names.size() + 1));
                        add(projection, names, expression(e, scope, ctes, true, depth + 1), name);
                        origins.add(origin(e, scope));
                    }
                }
                if (projection.isEmpty() || projection.size() > 200) throw rejected();
                String sql = "SELECT ";
                if (p.getDistinct() != null) {
                    only(p.getDistinct());
                    sql += "DISTINCT ";
                }
                sql += String.join(", ", projection) + " FROM " + from;
                if (p.getWhere() != null)
                    sql += " WHERE " + expression(p.getWhere(), scope, ctes, false, depth + 1);
                if (p.getGroupBy() != null) {
                    only(p.getGroupBy(), "groupByExpressions");
                    sql +=
                            " GROUP BY "
                                    + expressions(
                                            p.getGroupBy().getGroupByExpressionList(),
                                            scope,
                                            ctes,
                                            depth + 1);
                }
                if (p.getHaving() != null)
                    sql += " HAVING " + expression(p.getHaving(), scope, ctes, false, depth + 1);
                if (p.getOrderByElements() != null) {
                    List<String> order = new ArrayList<>();
                    for (var o : p.getOrderByElements()) {
                        only(o, "expression", "asc", "ascDescPresent");
                        // Ordering by a projected alias is allowed only after validating its
                        // expression.
                        String value;
                        if (o.getExpression() instanceof Column c
                                && (c.getTable() == null || c.getTable().getName() == null)
                                && names.contains(identifier(c.getColumnName()))) {
                            // Masked aliases cannot serve as a route around field policy.
                            if (scope.values().stream()
                                    .flatMap(b -> b.columns().stream())
                                    .anyMatch(
                                            x ->
                                                    same(c.getColumnName(), x.name())
                                                            && !"NONE".equals(x.policy())))
                                throw rejected();
                            value = q(identifier(c.getColumnName()));
                        } else value = expression(o.getExpression(), scope, ctes, false, depth + 1);
                        order.add(value + (o.isAscDescPresent() && !o.isAsc() ? " DESC" : " ASC"));
                    }
                    sql += " ORDER BY " + String.join(", ", order);
                }
                result = new Compiled(sql, List.copyOf(names), List.copyOf(origins));
            } else throw rejected();
            return with.isEmpty()
                    ? result
                    : new Compiled(
                            "WITH " + String.join(", ", with) + " " + result.sql(),
                            result.columns(),
                            result.origins());
        }

        QueryPlan.ColumnOrigin origin(Expression e, Map<String, Binding> scope) {
            while (e instanceof ParenthesedExpressionList<?> list && list.size() == 1)
                e = (Expression) list.getFirst();
            if (!(e instanceof Column column)) return UNKNOWN_ORIGIN;
            var resolved = resolve(column, scope);
            return resolved.table().origins().get(resolved.column().name());
        }

        Map<String, QueryPlan.ColumnOrigin> origins(Compiled compiled) {
            Map<String, QueryPlan.ColumnOrigin> result = new LinkedHashMap<>();
            for (int i = 0; i < compiled.columns().size(); i++)
                result.put(compiled.columns().get(i), compiled.origins().get(i));
            return result;
        }

        void add(List<String> projection, List<String> names, String expression, String name) {
            if (names.contains(name)) throw rejected();
            q(name);
            names.add(name);
            projection.add(expression + " AS " + q(name));
        }

        void expand(
                Binding b,
                List<String> projection,
                List<String> names,
                List<QueryPlan.ColumnOrigin> origins) {
            for (var c : b.columns())
                if (!c.policy().equals("DENY")) {
                    add(
                            projection,
                            names,
                            c.policy().equals("REDACT")
                                    ? "'***'"
                                    : q(b.alias()) + "." + q(c.name()),
                            c.name());
                    origins.add(b.origins().get(c.name()));
                }
        }

        Binding binding(String raw, Map<String, Binding> scope) {
            var matches = scope.values().stream().filter(b -> same(raw, b.alias())).toList();
            if (matches.size() != 1) throw rejected();
            return matches.getFirst();
        }

        String from(
                FromItem item, Map<String, Compiled> ctes, Map<String, Binding> scope, int depth) {
            bound(depth);
            String sql, name;
            List<QueryTable.Column> columns;
            Map<String, QueryPlan.ColumnOrigin> origins;
            if (item instanceof Table table) {
                only(table, "partItems", "partDelimiters", "alias");
                if (table.getName().contains("@") || table.getNameParts().size() > 3)
                    throw rejected();
                String tableName = identifier(table.getName());
                var cte =
                        table.getSchemaName() == null && table.getDatabaseName() == null
                                ? ctes.get(tableName)
                                : null;
                if (cte != null) {
                    sql = q(tableName);
                    origins = origins(cte);
                    columns =
                            cte.columns().stream()
                                    .map(c -> new QueryTable.Column(c, "DERIVED", "NONE"))
                                    .toList();
                } else {
                    var candidates =
                            tables.stream()
                                    .filter(
                                            t ->
                                                    same(table.getName(), t.name())
                                                            && (table.getSchemaName() == null
                                                                    || same(
                                                                            table.getSchemaName(),
                                                                            t.schema()))
                                                            && (table.getDatabaseName() == null
                                                                    || same(
                                                                            table.getDatabaseName(),
                                                                            t.catalog())))
                                    .toList();
                    if (candidates.size() != 1) throw rejected();
                    QueryTable identity = candidates.getFirst();
                    QueryTable t =
                            used.computeIfAbsent(
                                    identity.resourceKey(), key -> materialize.apply(identity));
                    if (t == null || !identity.resourceKey().equals(t.resourceKey()))
                        throw rejected();
                    sql =
                            (target == DatabaseType.SQLSERVER && t.targetCatalog() != null
                                            ? q(t.targetCatalog()) + "."
                                            : "")
                                    + (ddl
                                                    && (t.targetSchema() == null
                                                            || t.targetSchema().isBlank())
                                            ? ""
                                            : q(t.targetSchema()) + ".")
                                    + q(t.targetName());
                    columns = t.columns();
                    origins = new LinkedHashMap<>();
                    for (var column : columns)
                        origins.put(
                                column.name(),
                                new QueryPlan.ColumnOrigin(t.resourceKey(), column.name()));
                }
                name = alias(table.getAlias(), tableName);
            } else if (item instanceof ParenthesedSelect p) {
                Compiled inner = select(p, ctes, depth + 1);
                name = alias(p.getAlias(), null);
                if (name == null) throw rejected();
                sql = "(" + inner.sql() + ")";
                origins = origins(inner);
                columns =
                        inner.columns().stream()
                                .map(c -> new QueryTable.Column(c, "DERIVED", "NONE"))
                                .toList();
            } else throw rejected();
            if (scope.putIfAbsent(name, new Binding(name, columns, origins)) != null)
                throw rejected();
            return sql + " " + q(name);
        }

        Resolved resolve(Column c, Map<String, Binding> scope) {
            only(c, "table", "columnName", "tableDelimiter");
            List<Binding> candidates;
            if (c.getTable() != null && c.getTable().getName() != null) {
                only(c.getTable(), "partItems", "partDelimiters");
                if (c.getTable().getNameParts().size() != 1) throw rejected();
                candidates = List.of(binding(c.getTable().getName(), scope));
            } else candidates = List.copyOf(scope.values());
            List<Resolved> matches = new ArrayList<>();
            for (var b : candidates)
                for (var col : b.columns())
                    if (same(c.getColumnName(), col.name())) matches.add(new Resolved(b, col));
            if (matches.size() != 1) throw rejected();
            return matches.getFirst();
        }

        String expressions(
                ExpressionList<?> list,
                Map<String, Binding> scope,
                Map<String, Compiled> ctes,
                int depth) {
            if (list == null || list.isEmpty() || list.size() > 100) throw rejected();
            List<String> values = new ArrayList<>();
            for (Object e : list) {
                if (!(e instanceof Expression x)) throw rejected();
                values.add(expression(x, scope, ctes, false, depth + 1));
            }
            return String.join(", ", values);
        }

        String expression(
                Expression e,
                Map<String, Binding> scope,
                Map<String, Compiled> ctes,
                boolean projection,
                int depth) {
            bound(depth);
            if (e instanceof Column c) {
                var resolved = resolve(c, scope);
                var col = resolved.column();
                if (col.policy().equals("DENY") || !projection && !col.policy().equals("NONE"))
                    throw rejected();
                return col.policy().equals("REDACT")
                        ? "'***'"
                        : q(resolved.table().alias()) + "." + q(col.name());
            }
            if (e instanceof JdbcParameter p) {
                if (p.getIndex() == null
                        || p.getIndex() < 1
                        || p.getIndex() > input.size()
                        || p.isUseFixedIndex()) throw rejected();
                inputUsed.add(p.getIndex());
                return parameter(input.get(p.getIndex() - 1));
            }
            if (e instanceof StringValue v)
                return parameter(
                        new QueryPlan.Parameter("STRING", v.getValue().replace("''", "'")));
            if (e instanceof LongValue v)
                return parameter(new QueryPlan.Parameter("INTEGER", v.getStringValue()));
            if (e instanceof DoubleValue v)
                return parameter(new QueryPlan.Parameter("DECIMAL", v.toString()));
            if (e instanceof NullValue) return "NULL";
            if (e instanceof CastExpression cast) {
                // PostgreSQL stores explicit numeric casts on constants in view definitions.
                // Only exact decimal constants are portable; arbitrary casts remain rejected.
                only(cast, "keyword", "leftExpression", "colDataType", "isImplicitCast");
                var type = cast.getColDataType();
                if (type == null) throw rejected();
                only(type, "dataType");
                if (!Set.of("NUMERIC", "DECIMAL")
                        .contains(type.getDataType().toUpperCase(Locale.ROOT))) throw rejected();
                Expression value = cast.getLeftExpression();
                while (value instanceof ParenthesedExpressionList<?> list && list.size() == 1)
                    value = (Expression) list.getFirst();
                String literal =
                        value instanceof LongValue number
                                ? number.getStringValue()
                                : value instanceof DoubleValue number ? number.toString() : null;
                if (literal == null) throw rejected();
                var decimal = new java.math.BigDecimal(literal);
                int scale = Math.max(0, decimal.scale()),
                        precision =
                                Math.max(scale, decimal.precision() - Math.min(0, decimal.scale()));
                if (precision < 1 || precision > 38 || scale > 38) throw rejected();
                return "CAST("
                        + parameter(new QueryPlan.Parameter("DECIMAL", decimal.toPlainString()))
                        + " AS "
                        + (target == DatabaseType.ORACLE ? "NUMBER" : "DECIMAL")
                        + "("
                        + precision
                        + ","
                        + scale
                        + "))";
            }
            if (e instanceof BinaryExpression b) {
                String op = OPERATORS.get(e.getClass().getSimpleName());
                if (op == null) throw rejected();
                only(b, "leftExpression", "rightExpression");
                return "("
                        + expression(b.getLeftExpression(), scope, ctes, false, depth + 1)
                        + " "
                        + op
                        + " "
                        + expression(b.getRightExpression(), scope, ctes, false, depth + 1)
                        + ")";
            }
            if (e instanceof ParenthesedExpressionList<?> list)
                return "(" + expressions(list, scope, ctes, depth + 1) + ")";
            if (e instanceof Function f) {
                only(f, "nameparts", "parameters", "allColumns", "distinct");
                String name = f.getName().toUpperCase(Locale.ROOT);
                if (!FUNCTIONS.contains(name) || f.getMultipartName().size() != 1) throw rejected();
                String args;
                if (f.isAllColumns()
                        || f.getParameters() != null
                                && f.getParameters().size() == 1
                                && f.getParameters().getFirst() instanceof AllColumns) {
                    if (!name.equals("COUNT") || f.isDistinct()) throw rejected();
                    args = "*";
                } else args = expressions(f.getParameters(), scope, ctes, depth + 1);
                return (target == DatabaseType.POSTGRESQL && !name.equals("COALESCE")
                                ? "pg_catalog."
                                : "")
                        + name
                        + "("
                        + (f.isDistinct() ? "DISTINCT " : "")
                        + args
                        + ")";
            }
            if (e instanceof IsNullExpression n) {
                only(n, "leftExpression", "not");
                return "("
                        + expression(n.getLeftExpression(), scope, ctes, false, depth + 1)
                        + (n.isNot() ? " IS NOT NULL)" : " IS NULL)");
            }
            if (e instanceof InExpression i) {
                only(i, "leftExpression", "rightExpression", "not");
                return "("
                        + expression(i.getLeftExpression(), scope, ctes, false, depth + 1)
                        + (i.isNot() ? " NOT IN " : " IN ")
                        + expression(i.getRightExpression(), scope, ctes, false, depth + 1)
                        + ")";
            }
            if (e instanceof Between b) {
                only(b, "leftExpression", "betweenExpressionStart", "betweenExpressionEnd", "not");
                return "("
                        + expression(b.getLeftExpression(), scope, ctes, false, depth + 1)
                        + (b.isNot() ? " NOT BETWEEN " : " BETWEEN ")
                        + expression(b.getBetweenExpressionStart(), scope, ctes, false, depth + 1)
                        + " AND "
                        + expression(b.getBetweenExpressionEnd(), scope, ctes, false, depth + 1)
                        + ")";
            }
            if (e instanceof NotExpression n) {
                only(n, "expression");
                return "(NOT " + expression(n.getExpression(), scope, ctes, false, depth + 1) + ")";
            }
            if (e instanceof SignedExpression s) {
                if (s.getSign() != '+' && s.getSign() != '-') throw rejected();
                return "("
                        + s.getSign()
                        + expression(s.getExpression(), scope, ctes, false, depth + 1)
                        + ")";
            }
            if (e instanceof ParenthesedSelect s)
                return "(" + select(s, ctes, depth + 1).sql() + ")";
            if (e instanceof ExistsExpression x) {
                only(x, "rightExpression", "not");
                if (!(x.getRightExpression() instanceof ParenthesedSelect)) throw rejected();
                return (x.isNot() ? "NOT EXISTS " : "EXISTS ")
                        + expression(x.getRightExpression(), scope, ctes, false, depth + 1);
            }
            throw rejected();
        }
    }

    @Override
    public void close() {
        parsers.shutdownNow();
    }
}
