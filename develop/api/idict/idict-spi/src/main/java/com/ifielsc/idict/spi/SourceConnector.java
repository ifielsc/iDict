// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.spi;

public interface SourceConnector {
    DatabaseType type();

    MetadataSnapshot read(SourceConnection connection, ReadScope scope);

    void test(SourceConnection connection, ReadScope scope);
}
