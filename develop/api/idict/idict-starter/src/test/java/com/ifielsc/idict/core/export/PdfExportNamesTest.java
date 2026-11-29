// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.export;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.HashSet;

class PdfExportNamesTest {
    @Test
    void filenamesRetainUnicodeAndSuffixWhileRemovingUnsafeCharactersAndCollisions() {
        var used = new HashSet<String>();
        String name = PdfExportNames.file("金融库/行情:表?\r\n", "数据字典_20260109", ".pdf", used);
        assertThat(name).isEqualTo("金融库_行情_表____数据字典_20260109.pdf");
        assertThat(name).doesNotContain("/", ":", "?", "\r", "\n");
        String longName = PdfExportNames.file("债券业务".repeat(100), "数据字典_20260109", ".pdf", used);
        assertThat(longName.getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(180);
        assertThat(longName).endsWith("_数据字典_20260109.pdf");
        String duplicate = PdfExportNames.file("债券业务".repeat(100), "数据字典_20260109", ".pdf", used);
        assertThat(duplicate).endsWith("_数据字典_20260109 (2).pdf").isNotEqualTo(longName);
        assertThat(PdfExportNames.safe("CON")).isEqualTo("_CON");
        assertThat(PdfExportNames.safe("... ")).isEqualTo("DataSource");
        var labels = new HashSet<String>();
        assertThat(PdfExportNames.label("source/a", labels)).isEqualTo("source/a");
        assertThat(PdfExportNames.label("SOURCE:a", labels)).isEqualTo("SOURCE:a (2)");
    }
}
