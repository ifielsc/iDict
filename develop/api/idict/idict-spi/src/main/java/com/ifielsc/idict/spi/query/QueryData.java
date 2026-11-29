// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.spi.query;

import java.util.List;

public record QueryData(
        List<Column> columns,
        List<List<Cell>> rows,
        boolean truncated,
        String reason,
        long elapsedMillis) {
    public record Column(String name, String type) {}

    public record Cell(String type, String value, boolean truncated) {}
}
