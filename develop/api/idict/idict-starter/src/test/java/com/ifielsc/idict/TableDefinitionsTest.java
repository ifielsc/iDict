// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict;

import static org.assertj.core.api.Assertions.assertThat;

import com.ifielsc.idict.connector.catalog.TableDefinitions;

import org.junit.jupiter.api.Test;

class TableDefinitionsTest {
    @Test
    void mysqlCounterIsRuntimeStateWhileColumnAndQuotedTextRemainExact() {
        String before =
                "CREATE TABLE `t` (\n"
                        + "  `id` bigint NOT NULL AUTO_INCREMENT,\n"
                        + "  `memo` varchar(90) DEFAULT ' AUTO_INCREMENT=88',\n"
                        + "  PRIMARY KEY (`id`)\n"
                        + ") ENGINE=InnoDB AUTO_INCREMENT=101 DEFAULT CHARSET=utf8mb4 COMMENT='"
                        + " AUTO_INCREMENT=99'";
        String stable = TableDefinitions.stableMysqlDefinition(before);
        assertThat(stable)
                .contains(
                        "NOT NULL AUTO_INCREMENT",
                        "DEFAULT ' AUTO_INCREMENT=88'",
                        "COMMENT=' AUTO_INCREMENT=99'")
                .doesNotContain("AUTO_INCREMENT=101");
        assertThat(
                        TableDefinitions.stableMysqlDefinition(
                                before.replace("AUTO_INCREMENT=101", "AUTO_INCREMENT=102")))
                .isEqualTo(stable);
    }

    @Test
    void counterLikeTextInsideEscapedCommentsDoesNotChangeTheDefinition() {
        String text =
                "CREATE TABLE `t` (`id` int) ENGINE=InnoDB COMMENT='it''s ( AUTO_INCREMENT=44 ) and"
                        + " \\\' AUTO_INCREMENT=55'";
        assertThat(TableDefinitions.stableMysqlDefinition(text)).isEqualTo(text);
    }
}
