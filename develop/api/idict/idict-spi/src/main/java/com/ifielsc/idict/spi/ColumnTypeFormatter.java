// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.spi;

/** Source type presentation only; the result is never executable SQL. */
public interface ColumnTypeFormatter {
    String format(DatabaseType source, MetadataSnapshot.Column column);
}
