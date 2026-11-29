// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.connector.query;

import com.ifielsc.idict.connector.IdentifierQuoter;
import com.ifielsc.idict.connector.catalog.JdbcConnections;
import com.ifielsc.idict.spi.CollectionException;
import com.ifielsc.idict.spi.DatabaseType;
import com.ifielsc.idict.spi.SourceConnection;
import com.ifielsc.idict.spi.query.QueryControl;
import com.ifielsc.idict.spi.query.QueryData;
import com.ifielsc.idict.spi.query.QueryPlan;
import com.ifielsc.idict.spi.query.QueryTable;
import com.ifielsc.idict.spi.query.ReadQueryExecutor;

import java.io.Reader;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.SQLTimeoutException;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/** Bounded, typed results on explicitly supplied source connections; no platform DataSource. */
public final class JdbcReadQueryExecutor implements ReadQueryExecutor, AutoCloseable {
    private final ScheduledExecutorService deadlines =
            Executors.newScheduledThreadPool(
                    2, Thread.ofPlatform().daemon().name("idict-query-deadline-", 0).factory());

    @Override
    public QueryData execute(
            SourceConnection config,
            QueryPlan plan,
            int maxRows,
            int maxBytes,
            int timeoutSeconds,
            QueryControl control) {
        if (maxRows < 1
                || maxRows > 1000
                || maxBytes < 1024
                || maxBytes > 1048576
                || timeoutSeconds < 1
                || timeoutSeconds > 30) throw new CollectionException("QUERY_REJECTED");
        long started = System.nanoTime();
        var deadline =
                deadlines.schedule(
                        () -> control.cancel("QUERY_TIMEOUT"), timeoutSeconds, TimeUnit.SECONDS);
        try (Connection connection = JdbcConnections.open(config)) {
            control.check();
            // Real engine enforcement where supported, in addition to the restricted source
            // account.
            if (config.type() != DatabaseType.SQLSERVER) {
                try (var statement = connection.createStatement()) {
                    statement.setQueryTimeout(timeoutSeconds);
                    statement.execute("SET TRANSACTION READ ONLY");
                    if (config.type() == DatabaseType.POSTGRESQL)
                        statement.execute("SET LOCAL search_path = pg_catalog");
                }
            }
            verifyTables(connection, config, plan.tables(), timeoutSeconds, control);
            try (PreparedStatement statement = connection.prepareStatement(plan.sql())) {
                statement.setQueryTimeout(timeoutSeconds);
                statement.setMaxRows(maxRows + 1);
                statement.setFetchSize(Math.min(maxRows + 1, 100));
                for (int i = 0; i < plan.parameters().size(); i++)
                    bind(statement, i + 1, plan.parameters().get(i));
                register(control, statement, connection);
                control.check();
                try (ResultSet rs = statement.executeQuery()) {
                    var meta = rs.getMetaData();
                    if (meta.getColumnCount() > 200)
                        throw new CollectionException("QUERY_REJECTED");
                    List<QueryData.Column> columns = new ArrayList<>();
                    int bytes = 1024;
                    for (int i = 1; i <= meta.getColumnCount(); i++) {
                        String name = meta.getColumnLabel(i);
                        if (name.length() > 256) throw new CollectionException("QUERY_REJECTED");
                        columns.add(new QueryData.Column(name, type(meta, i)));
                        bytes += name.getBytes(StandardCharsets.UTF_8).length * 6 + 128;
                    }
                    List<List<QueryData.Cell>> rows = new ArrayList<>();
                    String truncated = null;
                    while (rs.next()) {
                        control.check();
                        if (rows.size() >= maxRows) {
                            truncated = "ROWS";
                            break;
                        }
                        List<QueryData.Cell> row = new ArrayList<>();
                        int rowBytes = 16;
                        for (int i = 1; i <= columns.size(); i++) {
                            var cell = cell(rs, i, columns.get(i - 1).type());
                            row.add(cell);
                            rowBytes +=
                                    (cell.value() == null
                                                    ? 0
                                                    : cell.value()
                                                                    .getBytes(
                                                                            StandardCharsets.UTF_8)
                                                                    .length
                                                            * 6)
                                            + 96;
                        }
                        if (bytes + rowBytes > maxBytes) {
                            truncated = "BYTES";
                            break;
                        }
                        bytes += rowBytes;
                        rows.add(List.copyOf(row));
                    }
                    control.check();
                    return new QueryData(
                            List.copyOf(columns),
                            List.copyOf(rows),
                            truncated != null,
                            truncated,
                            (System.nanoTime() - started) / 1000000);
                } finally {
                    control.clear();
                }
            }
        } catch (CollectionException e) {
            throw e;
        } catch (SQLTimeoutException e) {
            throw new CollectionException("QUERY_TIMEOUT", e);
        } catch (SQLException e) {
            control.check();
            String state = e.getSQLState();
            throw new CollectionException(
                    state != null && state.startsWith("08")
                            ? "SOURCE_CONNECTION_FAILED"
                            : state != null && (state.startsWith("28") || state.equals("42501"))
                                    ? "SOURCE_PERMISSION_DENIED"
                                    : "QUERY_FAILED",
                    e);
        } catch (Exception e) {
            control.check();
            throw new CollectionException("QUERY_FAILED");
        } finally {
            deadline.cancel(false);
            control.clear();
        }
    }

    private void register(
            QueryControl control, PreparedStatement statement, Connection connection) {
        control.register(
                () -> {
                    try {
                        statement.cancel();
                    } catch (SQLException ignored) {
                    }
                    try {
                        connection.close();
                    } catch (SQLException ignored) {
                    }
                });
    }

    private void verifyTables(
            Connection connection,
            SourceConnection config,
            List<QueryTable> tables,
            int timeout,
            QueryControl control)
            throws SQLException {
        for (var table : tables) {
            control.check();
            List<QueryTable.Column> readable =
                    table.columns().stream().filter(c -> c.policy().equals("NONE")).toList();
            if (readable.isEmpty()) continue;
            String target =
                    (config.type() == DatabaseType.SQLSERVER && table.targetCatalog() != null
                                    ? IdentifierQuoter.quote(config.type(), table.targetCatalog())
                                            + "."
                                    : "")
                            + IdentifierQuoter.quote(config.type(), table.targetSchema())
                            + "."
                            + IdentifierQuoter.quote(config.type(), table.targetName());
            String projection =
                    String.join(
                            ",",
                            readable.stream()
                                    .map(c -> IdentifierQuoter.quote(config.type(), c.name()))
                                    .toList());
            try (var statement =
                    connection.prepareStatement(
                            "SELECT " + projection + " FROM " + target + " WHERE 1=0")) {
                statement.setQueryTimeout(timeout);
                register(control, statement, connection);
                control.check();
                try (var result = statement.executeQuery()) {
                    var meta = result.getMetaData();
                    if (meta.getColumnCount() != readable.size())
                        throw new CollectionException("SAMPLE_SCHEMA_MISMATCH");
                    for (int i = 1; i <= readable.size(); i++)
                        if (!compatible(readable.get(i - 1).normalizedType(), type(meta, i)))
                            throw new CollectionException("SAMPLE_SCHEMA_MISMATCH");
                } finally {
                    control.clear();
                }
            }
        }
    }

    private boolean compatible(String expected, String actual) {
        if (Set.of("INTEGER", "DECIMAL", "FLOAT").contains(expected))
            return Set.of("INTEGER", "DECIMAL", "FLOAT").contains(actual);
        if (expected.equals("TIME")) return actual.equals("TIME") || actual.equals("TIME_TZ");
        if (expected.equals("DATETIME") || expected.equals("TIMESTAMP"))
            return actual.equals("TIMESTAMP") || actual.equals("TIMESTAMP_TZ");
        if (expected.equals("JSON") || expected.equals("XML") || expected.equals("UUID"))
            return actual.equals("STRING");
        return expected.equals(actual);
    }

    private String type(ResultSetMetaData m, int i) throws SQLException {
        String nativeType = m.getColumnTypeName(i).toLowerCase(Locale.ROOT);
        if (nativeType.contains("timestamp")
                        && (nativeType.contains("tz") || nativeType.contains("time zone"))
                || nativeType.contains("datetimeoffset")) return "TIMESTAMP_TZ";
        return switch (m.getColumnType(i)) {
            case Types.TINYINT, Types.SMALLINT, Types.INTEGER, Types.BIGINT -> "INTEGER";
            case Types.NUMERIC, Types.DECIMAL -> "DECIMAL";
            case Types.FLOAT, Types.REAL, Types.DOUBLE -> "FLOAT";
            case Types.BOOLEAN -> "BOOLEAN";
            case Types.BIT -> m.getPrecision(i) <= 1 ? "BOOLEAN" : "BITSTRING";
            case Types.DATE -> "DATE";
            case Types.TIME -> "TIME";
            case Types.TIME_WITH_TIMEZONE -> "TIME_TZ";
            case Types.TIMESTAMP -> "TIMESTAMP";
            case Types.TIMESTAMP_WITH_TIMEZONE -> "TIMESTAMP_TZ";
            case Types.BINARY, Types.VARBINARY, Types.LONGVARBINARY, Types.BLOB -> "BINARY";
            case Types.CHAR,
                            Types.VARCHAR,
                            Types.LONGVARCHAR,
                            Types.NCHAR,
                            Types.NVARCHAR,
                            Types.LONGNVARCHAR,
                            Types.CLOB,
                            Types.NCLOB,
                            Types.SQLXML ->
                    "STRING";
            case Types.OTHER ->
                    Set.of("uuid", "json", "jsonb").contains(nativeType) ? "STRING" : "UNSUPPORTED";
            default -> "UNSUPPORTED";
        };
    }

    private QueryData.Cell cell(ResultSet rs, int i, String type) throws Exception {
        if (type.equals("UNSUPPORTED")) throw new CollectionException("QUERY_REJECTED");
        if (type.equals("BINARY")) {
            try (var in = rs.getBinaryStream(i)) {
                if (in == null) return new QueryData.Cell("NULL", null, false);
                byte[] data = in.readNBytes(4097);
                boolean truncated = data.length > 4096;
                if (truncated) data = java.util.Arrays.copyOf(data, 4096);
                return new QueryData.Cell(
                        type, Base64.getEncoder().encodeToString(data), truncated);
            }
        }
        if (type.equals("STRING")) {
            try (Reader reader = rs.getCharacterStream(i)) {
                if (reader == null) return new QueryData.Cell("NULL", null, false);
                char[] buffer = new char[4097];
                int count = 0, n;
                while (count < buffer.length
                        && (n = reader.read(buffer, count, buffer.length - count)) > 0) count += n;
                int length = Math.min(count, 4096);
                if (length > 0 && Character.isHighSurrogate(buffer[length - 1])) length--;
                return new QueryData.Cell(type, new String(buffer, 0, length), count > 4096);
            }
        }
        String value =
                type.equals("BOOLEAN") ? Boolean.toString(rs.getBoolean(i)) : rs.getString(i);
        if (rs.wasNull() || value == null) return new QueryData.Cell("NULL", null, false);
        boolean truncated = value.length() > 4096;
        return new QueryData.Cell(type, truncated ? value.substring(0, 4096) : value, truncated);
    }

    private void bind(PreparedStatement s, int index, QueryPlan.Parameter p) throws SQLException {
        try {
            switch (p.type()) {
                case "NULL" -> s.setNull(index, Types.NULL);
                case "STRING" -> s.setString(index, p.value());
                case "INTEGER" -> {
                    BigInteger n = new BigInteger(p.value());
                    if (n.bitLength() > 128) throw new IllegalArgumentException();
                    s.setBigDecimal(index, new BigDecimal(n));
                }
                case "DECIMAL" -> {
                    BigDecimal n = new BigDecimal(p.value());
                    if (n.precision() > 128 || Math.abs((long) n.scale()) > 128)
                        throw new IllegalArgumentException();
                    s.setBigDecimal(index, n);
                }
                case "BOOLEAN" -> {
                    if (!Set.of("true", "false").contains(p.value()))
                        throw new IllegalArgumentException();
                    s.setBoolean(index, Boolean.parseBoolean(p.value()));
                }
                case "DATE" -> s.setObject(index, LocalDate.parse(p.value()));
                case "TIME" -> s.setObject(index, LocalTime.parse(p.value()));
                case "TIMESTAMP" ->
                        s.setObject(index, LocalDateTime.parse(p.value().replace(' ', 'T')));
                case "TIMESTAMP_TZ" -> s.setObject(index, OffsetDateTime.parse(p.value()));
                default -> throw new IllegalArgumentException();
            }
        } catch (IllegalArgumentException e) {
            throw new CollectionException("QUERY_REJECTED");
        }
    }

    @Override
    public void close() {
        deadlines.shutdownNow();
    }
}
