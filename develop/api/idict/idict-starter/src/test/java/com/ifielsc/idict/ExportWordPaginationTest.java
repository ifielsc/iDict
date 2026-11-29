// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.ifielsc.idict.common.BusinessException;
import com.ifielsc.idict.core.export.WordPagination;

import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

class ExportWordPaginationTest {
    private Path runtime() throws Exception {
        Path root = Path.of(System.getProperty("idict.testRoot"));
        Files.createDirectories(root);
        // LibreOffice's Windows extension registry creates deeply nested profile paths.
        return Files.createTempDirectory(root, "w-");
    }

    private byte[] document(String locale, boolean contents) throws Exception {
        try (var doc = new XWPFDocument();
                var bytes = new ByteArrayOutputStream()) {
            var footer =
                    doc.createFooter(org.apache.poi.wp.usermodel.HeaderFooterType.DEFAULT)
                            .createParagraph();
            var page = footer.getCTP().addNewFldSimple();
            page.setInstr(" PAGE ");
            new XWPFRun(page.addNewR(), footer).setText("1");
            doc.createParagraph().createRun().setText("iDict");
            if (contents) {
                var title = doc.createParagraph();
                title.setPageBreak(true);
                title.createRun().setText(locale.equals("en") ? "Contents" : "目录");
                for (int i : List.of(1, 2)) {
                    var p = doc.createParagraph();
                    p.createRun().setText("table_" + i + " ");
                    var field = p.getCTP().addNewFldSimple();
                    field.setInstr(" PAGEREF object_" + i + " \\h ");
                    field.setDirty(true);
                    new XWPFRun(field.addNewR(), p).setText("");
                }
                for (int i : List.of(1, 2)) {
                    var p = doc.createParagraph();
                    p.setPageBreak(true);
                    p.createRun().setText("table_" + i);
                    var mark = p.getCTP().addNewBookmarkStart();
                    mark.setName("object_" + i);
                    mark.setId(BigInteger.valueOf(i));
                    p.getCTP().addNewBookmarkEnd().setId(BigInteger.valueOf(i));
                }
            }
            doc.enforceUpdateFields();
            doc.write(bytes);
            return bytes.toByteArray();
        }
    }

    @Test
    void noContentsNeedsNoPaginationDependency() throws Exception {
        var root = runtime();
        var input = document("en", false);
        var pagination =
                new WordPagination(root.toString(), "", OperationalSettingsTest.defaults());
        assertThat(pagination.finish(input)).isSameAs(input);
        assertThat(root.resolve("word-pagination")).doesNotExist();
    }

    @Test
    void missingEngineCannotPublishPlaceholderPages() throws Exception {
        var pagination =
                new WordPagination(runtime().toString(), "", OperationalSettingsTest.defaults());
        var input = document("en", true);
        assertThatThrownBy(() -> pagination.finish(input)).isInstanceOf(BusinessException.class);
    }

    @Test
    void failedProcessCleansTemporaryDocumentsAndReleasesSlot() throws Exception {
        Path root = runtime();
        String java =
                Path.of(
                                System.getProperty("java.home"),
                                "bin",
                                System.getProperty("os.name").startsWith("Windows")
                                        ? "java.exe"
                                        : "java")
                        .toString();
        var pagination =
                new WordPagination(root.toString(), java, OperationalSettingsTest.defaults());
        var input = document("en", true);
        for (int i = 0; i < 2; i++)
            assertThatThrownBy(() -> pagination.finish(input))
                    .isInstanceOf(BusinessException.class);
        try (var jobs = Files.list(root.resolve("word-pagination"))) {
            assertThat(jobs.toList()).isEmpty();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"zh-CN", "en"})
    void realEnginePersistsCorrectPageResultsWithoutOpenTimeRefresh(String locale)
            throws Exception {
        String engine = System.getProperty("idict.test.word-engine", "");
        assumeTrue(!engine.isBlank(), "Requires an environment-owned LibreOffice engine");
        Path root = runtime();
        var pagination =
                new WordPagination(root.toString(), engine, OperationalSettingsTest.defaults());
        byte[] result = pagination.finish(document(locale, true));
        try (var doc = new XWPFDocument(new ByteArrayInputStream(result))) {
            var refs =
                    doc.getParagraphs().stream()
                            .filter(p -> p.getCTP().xmlText().contains("PAGEREF"))
                            .map(p -> p.getText().strip())
                            .toList();
            assertThat(refs).containsExactly("table_1 3", "table_2 4");
            assertThat(doc.getSettings().getCTSettings().isSetUpdateFields()).isFalse();
        }
        try (var jobs = Files.list(root.resolve("word-pagination"))) {
            assertThat(jobs.toList()).isEmpty();
        }
        pagination.close();
    }
}
