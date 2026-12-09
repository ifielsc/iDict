// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict;

import static org.assertj.core.api.Assertions.assertThat;

import com.ifielsc.idict.connector.catalog.SourceTypeFormatter;
import com.ifielsc.idict.spi.DatabaseType;
import com.ifielsc.idict.spi.MetadataSnapshot;

import org.junit.jupiter.api.Test;

import java.util.Map;

class SourceTypeFormatterTest {
    String format(
            DatabaseType type,
            String raw,
            Long length,
            Integer precision,
            Integer scale,
            Map<String, String> properties) {
        return new SourceTypeFormatter()
                .format(
                        type,
                        new MetadataSnapshot.Column(
                                "field",
                                1,
                                raw,
                                "UNKNOWN",
                                length,
                                precision,
                                scale,
                                true,
                                null,
                                null,
                                null,
                                properties));
    }

    @Test
    void sourceSemanticsArePreservedInsteadOfGuessingFromByteLength() {
        assertThat(format(DatabaseType.ORACLE, "NUMBER", 22L, 19, 8, Map.of()))
                .isEqualTo("NUMBER(19,8)");
        assertThat(format(DatabaseType.ORACLE, "NUMBER", 22L, 6, -2, Map.of()))
                .isEqualTo("NUMBER(6,-2)");
        assertThat(format(DatabaseType.ORACLE, "NUMBER", 22L, null, null, Map.of()))
                .isEqualTo("NUMBER");
        assertThat(format(DatabaseType.ORACLE, "NUMBER", 22L, null, 0, Map.of()))
                .isEqualTo("NUMBER(*,0)");
        assertThat(format(DatabaseType.ORACLE, "FLOAT", 22L, 126, null, Map.of()))
                .isEqualTo("FLOAT(126)");
        assertThat(
                        format(
                                DatabaseType.ORACLE,
                                "VARCHAR2",
                                40L,
                                null,
                                null,
                                Map.of("char_used", "C", "char_length", "10")))
                .isEqualTo("VARCHAR2(10 CHAR)");
        assertThat(
                        format(
                                DatabaseType.ORACLE,
                                "CHAR",
                                10L,
                                null,
                                null,
                                Map.of("char_used", "B", "char_length", "10")))
                .isEqualTo("CHAR(10 BYTE)");
        assertThat(
                        format(
                                DatabaseType.ORACLE,
                                "NCHAR",
                                20L,
                                null,
                                null,
                                Map.of("char_length", "10")))
                .isEqualTo("NCHAR(10)");
        assertThat(format(DatabaseType.SQLSERVER, "nvarchar", -1L, null, null, Map.of()))
                .isEqualTo("nvarchar(MAX)");
        assertThat(format(DatabaseType.SQLSERVER, "datetime2", 8L, 27, 7, Map.of()))
                .isEqualTo("datetime2(7)");
        assertThat(format(DatabaseType.ORACLE, "TIMESTAMP WITH TIME ZONE", null, null, 9, Map.of()))
                .isEqualTo("TIMESTAMP(9) WITH TIME ZONE");
        assertThat(format(DatabaseType.POSTGRESQL, "numeric(19,8)", null, 19, 8, Map.of()))
                .isEqualTo("numeric(19,8)");
        assertThat(
                        format(
                                DatabaseType.MYSQL,
                                "datetime",
                                null,
                                null,
                                null,
                                Map.of("datetime_precision", "3")))
                .isEqualTo("datetime(3)");
        assertThat(
                        format(
                                DatabaseType.SQLSERVER,
                                "campus_type",
                                12L,
                                10,
                                4,
                                Map.of("is_user_defined", "true")))
                .isEqualTo("campus_type");
    }
}
