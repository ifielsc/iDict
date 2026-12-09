// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.spi;

import java.util.List;

public interface DdlExporter {
    record Input(
            String key,
            DatabaseType sourceType,
            MetadataSnapshot.DbObject object,
            String oracleCharacterMode) {
        public Input(String key, DatabaseType sourceType, MetadataSnapshot.DbObject object) {
            this(key, sourceType, object, "STANDARD");
        }

        public boolean oracleUnicode() {
            return "UNICODE".equals(oracleCharacterMode);
        }
    }

    record Issue(String key, String code, String member, String sourceType, String targetType) {
        public Issue(String key, String code, String member) {
            this(key, code, member, null, null);
        }
    }

    record Output(String key, String sql, List<Issue> issues, String deferredSql) {
        public Output(String key, String sql, List<Issue> issues) {
            this(key, sql, issues, "");
        }
    }

    List<Output> export(
            List<Input> objects, DatabaseType target, String schema, boolean nativeMode);
}
