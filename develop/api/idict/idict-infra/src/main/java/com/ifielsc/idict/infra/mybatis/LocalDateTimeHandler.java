// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.infra.mybatis;

import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;
import org.apache.ibatis.type.MappedTypes;

import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

@MappedTypes(LocalDateTime.class)
public class LocalDateTimeHandler extends BaseTypeHandler<LocalDateTime> {
    private static final DateTimeFormatter FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Override
    public void setNonNullParameter(PreparedStatement ps, int i, LocalDateTime value, JdbcType type)
            throws SQLException {
        if (ps.getConnection().getMetaData().getDatabaseProductName().equals("SQLite"))
            ps.setString(i, FORMAT.format(value));
        else ps.setTimestamp(i, Timestamp.valueOf(value));
    }

    private LocalDateTime read(ResultSet rs, String column) throws SQLException {
        if (rs.getStatement()
                .getConnection()
                .getMetaData()
                .getDatabaseProductName()
                .equals("SQLite")) {
            String text = rs.getString(column);
            return text == null ? null : LocalDateTime.parse(text, FORMAT);
        }
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toLocalDateTime();
    }

    @Override
    public LocalDateTime getNullableResult(ResultSet rs, String column) throws SQLException {
        return read(rs, column);
    }

    @Override
    public LocalDateTime getNullableResult(ResultSet rs, int index) throws SQLException {
        return read(rs, rs.getMetaData().getColumnLabel(index));
    }

    @Override
    public LocalDateTime getNullableResult(CallableStatement cs, int index) throws SQLException {
        Timestamp value = cs.getTimestamp(index);
        return value == null ? null : value.toLocalDateTime();
    }
}
