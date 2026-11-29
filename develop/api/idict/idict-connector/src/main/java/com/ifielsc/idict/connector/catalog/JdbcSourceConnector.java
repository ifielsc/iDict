// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.connector.catalog;

import com.ifielsc.idict.spi.CollectionException;
import com.ifielsc.idict.spi.DatabaseType;
import com.ifielsc.idict.spi.MetadataReader;
import com.ifielsc.idict.spi.MetadataSnapshot;
import com.ifielsc.idict.spi.ReadScope;
import com.ifielsc.idict.spi.SourceConnection;
import com.ifielsc.idict.spi.SourceConnector;

import java.sql.Connection;
import java.sql.SQLException;

public final class JdbcSourceConnector implements SourceConnector {
    private final MetadataReader reader;

    public JdbcSourceConnector(MetadataReader reader) {
        this.reader = reader;
    }

    @Override
    public DatabaseType type() {
        return reader.type();
    }

    @Override
    public MetadataSnapshot read(SourceConnection config, ReadScope scope) {
        try (Connection connection = JdbcConnections.open(config);
                var deadline = new CollectionDeadline(connection, scope.collectionTimeout())) {
            MetadataSnapshot first;
            MetadataSnapshot second;
            try {
                first = reader.read(connection, scope);
                deadline.check();
                second = reader.read(connection, scope);
                deadline.check();
            } catch (SQLException ex) {
                deadline.check();
                throw ex;
            }
            if (!first.equals(second)) throw new CollectionException("SOURCE_CHANGED");
            connection.rollback();
            return first;
        } catch (CollectionException ex) {
            throw ex;
        } catch (SQLException ex) {
            throw sqlFailure(ex);
        }
    }

    @Override
    public void test(SourceConnection config, ReadScope scope) {
        read(config, scope);
    }

    private CollectionException sqlFailure(SQLException ex) {
        String state = ex.getSQLState();
        if (state != null && (state.startsWith("28") || state.startsWith("42")))
            return new CollectionException("SOURCE_PERMISSION_DENIED", ex);
        return new CollectionException("SOURCE_CONNECTION_FAILED", ex);
    }
}
