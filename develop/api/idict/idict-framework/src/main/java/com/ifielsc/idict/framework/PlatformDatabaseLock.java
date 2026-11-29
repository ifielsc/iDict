// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.framework;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.sql.Connection;
import java.sql.SQLException;

import javax.sql.DataSource;

/** A startup ownership guard, not a lease or a multi-instance coordination protocol. */
final class PlatformDatabaseLock implements AutoCloseable {
    private Connection connection;
    private FileChannel channel;
    private FileLock fileLock;
    private boolean failed;

    boolean acquire(DataSource physical, String vendor, boolean allowUnmigrated) {
        try {
            connection = physical.getConnection();
            if (vendor.equals("sqlite")) {
                String filename = null;
                try (var statement = connection.createStatement();
                        var rows = statement.executeQuery("PRAGMA database_list")) {
                    while (rows.next())
                        if ("main".equals(rows.getString("name")))
                            filename = rows.getString("file");
                }
                if (filename == null || filename.isBlank())
                    throw new IllegalStateException(
                            "The SQLite platform must use a persistent database file");
                Path database = Path.of(filename).toRealPath();
                channel =
                        FileChannel.open(
                                database.resolveSibling(database.getFileName() + ".idict.lock"),
                                StandardOpenOption.CREATE,
                                StandardOpenOption.WRITE);
                fileLock = channel.tryLock();
                if (fileLock == null)
                    throw new IllegalStateException("Another instance owns this platform database");
                connection.close();
                connection = null;
                return true;
            }
            connection.setAutoCommit(false);
            String sql =
                    vendor.equals("sqlserver")
                            ? "SELECT id FROM ifd_instance_guard WITH"
                                    + " (UPDLOCK,HOLDLOCK,ROWLOCK,NOWAIT) WHERE id=1"
                            : "SELECT id FROM ifd_instance_guard WHERE id=1 FOR UPDATE NOWAIT";
            try (var statement = connection.createStatement()) {
                statement.setQueryTimeout(3);
                try (var rows = statement.executeQuery(sql)) {
                    if (!rows.next() || rows.getInt(1) != 1)
                        throw new IllegalStateException("Platform ownership guard is missing");
                }
            }
            return true;
        } catch (SQLException failure) {
            closeQuietly();
            if (allowUnmigrated && missingTable(vendor, failure)) return false;
            throw new IllegalStateException(
                    "Platform database ownership could not be acquired; another instance may be"
                            + " running");
        } catch (IOException | RuntimeException failure) {
            closeQuietly();
            throw new IllegalStateException("Platform database ownership could not be acquired");
        }
    }

    private boolean missingTable(String vendor, SQLException failure) {
        return switch (vendor) {
            case "oracle" -> failure.getErrorCode() == 942;
            case "mysql" -> failure.getErrorCode() == 1146;
            case "postgresql" -> "42P01".equals(failure.getSQLState());
            case "sqlserver" -> failure.getErrorCode() == 208;
            default -> false;
        };
    }

    synchronized void check() {
        try {
            if (failed
                    || (fileLock != null
                            ? !fileLock.isValid()
                            : connection == null || !connection.isValid(2)))
                throw new SQLException();
        } catch (SQLException failure) {
            failed = true;
            throw new IllegalStateException(
                    "Platform database ownership was lost; restart is required");
        }
    }

    private void closeQuietly() {
        try {
            close();
        } catch (Exception ignored) {
            /* Startup fails closed without sensitive driver details. */
        }
    }

    @Override
    public synchronized void close() throws SQLException, IOException {
        try {
            if (connection != null) connection.close();
        } finally {
            connection = null;
            try {
                if (fileLock != null) fileLock.release();
            } finally {
                fileLock = null;
                if (channel != null) channel.close();
                channel = null;
            }
        }
    }
}
