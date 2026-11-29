// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.connector.catalog;

import com.ifielsc.idict.spi.CollectionException;
import com.ifielsc.idict.spi.ReadScope;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Only fixed catalog SELECT/SHOW statements reach this helper. All caller values are bound. */
public final class CatalogSql {
    public static final class Row {
        private final Map<String, String> values;

        Row(Map<String, String> values) {
            this.values = values;
        }

        public String s(String key) {
            return values.get(key.toLowerCase(Locale.ROOT));
        }

        public int n(String key) {
            String value = s(key);
            return value == null ? 0 : Integer.parseInt(value);
        }

        public Long number(String key) {
            String value = s(key);
            return value == null ? null : Long.valueOf(value);
        }

        public Integer integer(String key) {
            Long value = number(key);
            return value == null ? null : Math.toIntExact(value);
        }

        public boolean yes(String key) {
            return List.of("1", "t", "true", "YES", "Y").contains(s(key) == null ? "" : s(key));
        }

        public Map<String, String> properties() {
            Map<String, String> result = new LinkedHashMap<>();
            values.forEach(
                    (k, v) -> {
                        if (v != null) result.put(k, v);
                    });
            return result;
        }
    }

    private final Connection connection;
    private final ReadScope scope;
    private final long deadline;
    private long bytes;
    private int rows;

    public CatalogSql(Connection connection, ReadScope scope) {
        this.connection = connection;
        this.scope = scope;
        deadline = System.nanoTime() + scope.collectionTimeout().toNanos();
    }

    public List<Row> query(String sql, Object... parameters) throws SQLException {
        String start = sql.stripLeading().toUpperCase(Locale.ROOT);
        if (!(start.startsWith("SELECT ") || start.startsWith("SHOW ")))
            throw new IllegalArgumentException("Catalog query must be read-only");
        if (System.nanoTime() > deadline || Thread.currentThread().isInterrupted())
            throw new CollectionException("SOURCE_CONNECTION_FAILED");
        List<Row> result = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setQueryTimeout(
                    Math.min(
                            scope.timeoutSeconds(),
                            (int)
                                    Math.max(
                                            1,
                                            (deadline - System.nanoTime() + 999999999L)
                                                    / 1000000000L)));
            statement.setFetchSize(100);
            statement.setMaxRows(scope.maxRows() + 1);
            for (int i = 0; i < parameters.length; i++) {
                if (parameters[i] == null) statement.setNull(i + 1, java.sql.Types.VARCHAR);
                else statement.setObject(i + 1, parameters[i]);
            }
            try (ResultSet rs = statement.executeQuery()) {
                int columns = rs.getMetaData().getColumnCount();
                while (rs.next()) {
                    if (++rows > scope.maxRows() || System.nanoTime() > deadline)
                        throw new CollectionException("SOURCE_LIMIT_EXCEEDED");
                    Map<String, String> values = new LinkedHashMap<>();
                    for (int i = 1; i <= columns; i++) {
                        String key = rs.getMetaData().getColumnLabel(i).toLowerCase(Locale.ROOT);
                        String value = readValue(rs, i);
                        bytes +=
                                key.length() + 32 + (value == null ? 0 : (long) value.length() * 3);
                        if (bytes > scope.maxBytes())
                            throw new CollectionException("SOURCE_LIMIT_EXCEEDED");
                        values.put(key, value);
                    }
                    result.add(new Row(values));
                }
            }
        }
        return result;
    }

    private String readValue(ResultSet rs, int column) throws SQLException {
        int type = rs.getMetaData().getColumnType(column);
        if (type != java.sql.Types.CLOB
                && type != java.sql.Types.NCLOB
                && type != java.sql.Types.LONGVARCHAR
                && type != java.sql.Types.LONGNVARCHAR) return rs.getString(column);
        try (java.io.Reader reader = rs.getCharacterStream(column)) {
            if (reader == null) return null;
            StringBuilder result = new StringBuilder();
            char[] buffer = new char[4096];
            int count;
            while ((count = reader.read(buffer)) != -1) {
                if (System.nanoTime() > deadline || Thread.currentThread().isInterrupted())
                    throw new CollectionException("SOURCE_LIMIT_EXCEEDED");
                if (bytes + ((long) result.length() + count) * 3 > scope.maxBytes())
                    throw new CollectionException("SOURCE_LIMIT_EXCEEDED");
                result.append(buffer, 0, count);
            }
            return result.toString();
        } catch (java.io.IOException ex) {
            throw new CollectionException("SOURCE_CONNECTION_FAILED");
        }
    }

    public String scalar(String sql, Object... args) throws SQLException {
        var result = query(sql, args);
        if (result.size() != 1) throw new CollectionException("SOURCE_PERMISSION_DENIED");
        return result.getFirst().values.values().iterator().next();
    }

    public void require(boolean condition) {
        if (!condition) throw new CollectionException("SOURCE_PERMISSION_DENIED");
    }
}
