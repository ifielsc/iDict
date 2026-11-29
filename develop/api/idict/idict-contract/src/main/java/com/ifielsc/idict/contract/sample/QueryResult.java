// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.contract.sample;

public record QueryResult(
        java.util.List<Column> columns,
        java.util.List<java.util.List<Cell>> rows,
        boolean truncated,
        String truncationReason,
        long elapsedMillis) {
    public record Column(String name, String type, String fieldLabel) {
        public Column(String name, String type) {
            this(name, type, null);
        }
    }

    public record Cell(String type, String value, boolean truncated) {}
}
