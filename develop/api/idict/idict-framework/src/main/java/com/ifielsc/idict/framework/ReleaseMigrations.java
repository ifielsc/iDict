// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.framework;

import org.flywaydb.core.Flyway;

/** Distinguishes the first release from development migrations sharing version 1. */
public final class ReleaseMigrations {
    private ReleaseMigrations() {}

    public static void migrate(Flyway flyway) {
        for (var migration : flyway.info().applied()) {
            if (migration.getVersion() != null
                    && migration.getVersion().getVersion().equals("1")
                    && !migration.getScript().equals("V1__platform_baseline.sql")) {
                throw new IllegalStateException(
                        "Development database detected. Stop, back up and perform the verified"
                                + " offline V1 conversion; do not clear migration history. /"
                                + " 检测到开发版本数据库，请停机备份后执行已核验的离线 V1 转换；不要清空迁移历史。");
            }
        }
        flyway.migrate();
    }
}
