// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.spi;

import java.sql.Connection;
import java.sql.SQLException;

/** Connection ownership stays with the caller. Implementations only read the source. */
public interface MetadataReader {
    DatabaseType type();

    MetadataSnapshot read(Connection readOnlyConnection, ReadScope scope) throws SQLException;
}
