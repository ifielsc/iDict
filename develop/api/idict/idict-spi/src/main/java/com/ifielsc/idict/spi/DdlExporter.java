// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.spi;

import java.util.List;

public interface DdlExporter {
    record Input(String key, DatabaseType sourceType, MetadataSnapshot.DbObject object) {}

    record Issue(String key, String code, String member) {}

    record Output(String key, String sql, List<Issue> issues, String deferredSql) {
        public Output(String key, String sql, List<Issue> issues) {
            this(key, sql, issues, "");
        }
    }

    List<Output> export(
            List<Input> objects, DatabaseType target, String schema, boolean nativeMode);
}
