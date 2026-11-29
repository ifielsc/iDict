// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ifielsc.idict.contract.catalog.ObjectDetail;
import com.ifielsc.idict.contract.catalog.ObjectSummary;
import com.ifielsc.idict.contract.export.ExportRequest;
import com.ifielsc.idict.contract.knowledge.NoteDTO;
import com.ifielsc.idict.contract.sample.QueryResult;
import com.ifielsc.idict.contract.sample.SampleDTO;
import com.ifielsc.idict.core.catalog.MetadataCodec;
import com.ifielsc.idict.core.export.ExportDocument;
import com.ifielsc.idict.core.export.ExportRenderer;
import com.ifielsc.idict.spi.DatabaseType;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.interactive.action.PDActionGoTo;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageDestination;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

class ExportLayoutEdgeTest {
    private static final String REMARK = "USD;CNY;CAD\n" + "长备注 WIDE_TEXT_中文 ".repeat(160);

    private ExportDocument.Entry entry(int id, String name, boolean samples) {
        return entry(id, name, samples, REMARK);
    }

    private ExportDocument.Entry entry(int id, String name, boolean samples, String remark) {
        var field =
                new NoteDTO(
                        "currency",
                        "OVERRIDE",
                        "",
                        "",
                        "",
                        null,
                        null,
                        "1",
                        null,
                        "币种",
                        remark,
                        "",
                        "MANUAL",
                        "",
                        "",
                        null);
        var note =
                new NoteDTO(
                        null,
                        "OVERRIDE",
                        "订单主表",
                        "订单主表",
                        "保留说明",
                        "每日",
                        "2026-11-14 10:30:00",
                        "1",
                        null);
        var detail =
                new ObjectDetail(
                        new ObjectSummary(
                                "" + id,
                                "1",
                                "key" + id,
                                "commerce",
                                "schema" + id,
                                "TABLE",
                                name,
                                null,
                                "订单主表",
                                "NOT_APPLICABLE",
                                null),
                        new ObjectDetail.Definition(
                                new ObjectDetail.Locator(
                                        "commerce", "schema" + id, "TABLE", name, null),
                                "订单主表",
                                null,
                                "NOT_APPLICABLE",
                                Map.of(),
                                List.of(
                                        new ObjectDetail.Column(
                                                "currency",
                                                1,
                                                "varchar(3)",
                                                "STRING",
                                                3L,
                                                null,
                                                null,
                                                false,
                                                null,
                                                null,
                                                "币种,USD;CNY;CAD",
                                                Map.of())),
                                List.of(
                                        new ObjectDetail.Constraint(
                                                "pk",
                                                "PRIMARY_KEY",
                                                null,
                                                null,
                                                null,
                                                null,
                                                List.of(
                                                        new ObjectDetail.ConstraintColumn(
                                                                1, "currency", null)))),
                                List.of(
                                        new ObjectDetail.Index(
                                                "uk_currency",
                                                true,
                                                null,
                                                null,
                                                Map.of(),
                                                List.of(
                                                        new ObjectDetail.IndexColumn(
                                                                1,
                                                                "currency",
                                                                null,
                                                                null,
                                                                false)))),
                                List.of(),
                                List.of()),
                        note,
                        Map.of("currency", field),
                        List.of(),
                        null,
                        List.of());
        return new ExportDocument.Entry(
                "key" + id,
                "商城业务",
                DatabaseType.MYSQL,
                List.of(),
                detail,
                null,
                List.of(),
                samples
                        ? new SampleDTO(
                                "READY",
                                null,
                                null,
                                new QueryResult(
                                        List.of(new QueryResult.Column("currency", "STRING")),
                                        List.of(
                                                List.of(
                                                        new QueryResult.Cell(
                                                                "STRING", "=SUM(1,2)", false))),
                                        false,
                                        null,
                                        0))
                        : null);
    }

    private byte[] render(List<ExportDocument.Entry> entries, String format) throws Exception {
        return new ExportRenderer((a, b, c, d) -> List.of(), new MetadataCodec(new ObjectMapper()))
                .render(
                        new ExportDocument("zh-CN", "2026-11-14 10:30:00", entries),
                        new ExportRequest(
                                List.of("1"), null, format, "zh-CN", true, null, null, null))
                .bytes();
    }

    @Test
    void workbookLinksSurviveReservedDuplicateAndQuotedNamesAndLongRemarksRemainComplete()
            throws Exception {
        var entries =
                List.of(
                        entry(1, "目录", true),
                        entry(2, "sales'orders/with:invalid?characters-long-name", false),
                        entry(3, "sales'orders/with:invalid?characters-long-name", false));
        try (var book = new XSSFWorkbook(new ByteArrayInputStream(render(entries, "XLSX")))) {
            assertThat(book.getNumberOfSheets()).isEqualTo(4);
            assertThat(book.getSheet("目录 (2)")).isNotNull();
            for (int i = 1; i < book.getNumberOfSheets(); i++) {
                var sheet = book.getSheetAt(i);
                String target = "'" + sheet.getSheetName().replace("'", "''") + "'!A1";
                assertThat(book.getSheetAt(0).getHyperlinkList().stream().map(h -> h.getAddress()))
                        .contains(target);
                for (var directoryLink : book.getSheetAt(0).getHyperlinkList())
                    assertThat(
                                    book.getSheetAt(0)
                                            .getRow(directoryLink.getFirstRow())
                                            .getCell(0)
                                            .getCellStyle()
                                            .getFont()
                                            .getUnderline())
                            .isEqualTo(org.apache.poi.ss.usermodel.Font.U_NONE);
                assertThat(sheet.getCTWorksheet().isSetAutoFilter()).isFalse();
                int fieldHeader = sheet.getRepeatingRows().getFirstRow();
                var preview = sheet.getRow(fieldHeader + 1).getCell(5);
                String location = preview.getHyperlink().getAddress();
                int fullStart = Integer.parseInt(location.substring(location.lastIndexOf('A') + 1));
                assertThat(sheet.getRow(fullStart - 1).getCell(5).getHyperlink().getAddress())
                        .isEqualTo(
                                "'"
                                        + sheet.getSheetName().replace("'", "''")
                                        + "'!F"
                                        + (fieldHeader + 2));
                var remark = new StringBuilder();
                for (int row = fullStart; row <= sheet.getLastRowNum(); row++)
                    remark.append(sheet.getRow(row).getCell(0).getStringCellValue());
                assertThat(remark.toString()).isEqualTo(REMARK);
                for (var row : sheet)
                    for (var cell : row)
                        assertThat(cell.getCellType())
                                .isNotEqualTo(org.apache.poi.ss.usermodel.CellType.FORMULA);
            }
        }
    }

    private ExportDocument.Entry entryWithKeys(int count) {
        var original = entry(1, "composite_keys", false);
        var columns = new ArrayList<ObjectDetail.Column>();
        var keys = new ArrayList<ObjectDetail.ConstraintColumn>();
        var notes = new java.util.LinkedHashMap<String, NoteDTO>();
        for (int i = 1; i <= count; i++) {
            String name = "business_identifier_" + i;
            columns.add(
                    new ObjectDetail.Column(
                            name,
                            i,
                            "VARCHAR(128)",
                            "STRING",
                            128L,
                            null,
                            null,
                            false,
                            null,
                            null,
                            "",
                            Map.of()));
            keys.add(new ObjectDetail.ConstraintColumn(i, name, null));
            if (i == 1 || i == count)
                notes.put(
                        name,
                        new NoteDTO(
                                name,
                                "OVERRIDE",
                                "",
                                "",
                                i == count ? "独立字段资料全文" : "",
                                null,
                                null,
                                "1",
                                null,
                                "业务编号 " + i,
                                REMARK,
                                "",
                                "MANUAL",
                                "",
                                "",
                                null));
        }
        // Deliberately reverse the input so back links must follow displayed ordinal order.
        java.util.Collections.reverse(columns);
        var source = original.detail().structure();
        var definition =
                new ObjectDetail.Definition(
                        source.identity(),
                        source.comment(),
                        source.definition(),
                        source.definitionStatus(),
                        source.properties(),
                        columns,
                        List.of(
                                new ObjectDetail.Constraint(
                                        "pk", "PRIMARY_KEY", null, null, null, null, keys)),
                        List.of(),
                        List.of(),
                        List.of());
        var detail =
                new ObjectDetail(
                        original.detail().summary(),
                        definition,
                        original.detail().note(),
                        notes,
                        List.of(),
                        null,
                        List.of());
        return new ExportDocument.Entry(
                original.key(),
                original.source(),
                original.sourceType(),
                original.category(),
                detail,
                null,
                List.of(),
                null);
    }

    @Test
    void excelKeepsCompositeKeysInlineAndReturnsEachAppendixToItsExactField() throws Exception {
        for (String locale : List.of("zh-CN", "en")) {
            for (int count : List.of(4, 80)) {
                var entry = entryWithKeys(count);
                var bytes =
                        new ExportRenderer(
                                        (a, b, c, d) -> List.of(),
                                        new MetadataCodec(new ObjectMapper()))
                                .render(
                                        new ExportDocument(
                                                locale, "2026-11-24 00:00:00", List.of(entry)),
                                        new ExportRequest(
                                                List.of("1"),
                                                null,
                                                "XLSX",
                                                locale,
                                                false,
                                                null,
                                                null,
                                                null))
                                .bytes();
                try (var book = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
                    var sheet = book.getSheetAt(0);
                    int headerRow = sheet.getRepeatingRows().getFirstRow();
                    var keys = new StringBuilder();
                    int keyRows = 0;
                    for (int row = 0; row < headerRow; row++) {
                        var label = sheet.getRow(row).getCell(0);
                        if (label != null
                                && label.getStringCellValue()
                                        .equals(locale.equals("en") ? "Primary key" : "主键")) {
                            var cell = sheet.getRow(row).getCell(2);
                            keys.append(cell.getStringCellValue());
                            assertThat(cell.getHyperlink()).isNull();
                            assertThat(cell.getCellStyle().getWrapText()).isTrue();
                            assertThat(sheet.getRow(row).getHeightInPoints())
                                    .isGreaterThan(34)
                                    .isLessThanOrEqualTo(409);
                            keyRows++;
                        }
                    }
                    assertThat(keys.toString())
                            .isEqualTo(
                                    entry
                                            .detail()
                                            .structure()
                                            .constraints()
                                            .getFirst()
                                            .columns()
                                            .stream()
                                            .map(ObjectDetail.ConstraintColumn::columnName)
                                            .collect(java.util.stream.Collectors.joining(",")));
                    if (count == 4) assertThat(keyRows).isEqualTo(1);
                    else assertThat(keyRows).isGreaterThan(1);
                    for (int offset : List.of(1, count)) {
                        int origin = headerRow + offset;
                        var preview = sheet.getRow(origin).getCell(5);
                        String address = preview.getHyperlink().getAddress();
                        int fullRow =
                                Integer.parseInt(address.substring(address.lastIndexOf('A') + 1))
                                        - 1;
                        assertThat(sheet.getRow(fullRow).getCell(5).getHyperlink().getAddress())
                                .isEqualTo("'composite_keys'!F" + (origin + 1));
                    }
                    String descriptionTitle =
                            "business_identifier_"
                                    + count
                                    + " · "
                                    + (locale.equals("en") ? "Description" : "说明");
                    var descriptionRow =
                            java.util.stream.StreamSupport.stream(sheet.spliterator(), false)
                                    .filter(
                                            row ->
                                                    row.getCell(0) != null
                                                            && row.getCell(0)
                                                                    .getStringCellValue()
                                                                    .startsWith(descriptionTitle))
                                    .findFirst()
                                    .orElseThrow();
                    assertThat(descriptionRow.getCell(5).getHyperlink().getAddress())
                            .isEqualTo("'composite_keys'!B" + (headerRow + count + 1));
                }
                var report =
                        java.nio.file.Path.of(
                                System.getProperty("idict.reportRoot"), "excel-navigation");
                java.nio.file.Files.createDirectories(report);
                java.nio.file.Files.write(
                        report.resolve("inline-keys-" + count + "-" + locale + ".xlsx"), bytes);
            }
        }
    }

    @Test
    void excelSingleObjectUsesApprovedDimensionsAndNeverContainsSamples() throws Exception {
        try (var book =
                new XSSFWorkbook(
                        new ByteArrayInputStream(
                                render(List.of(entry(1, "tbnd", true)), "XLSX")))) {
            assertThat(book.getNumberOfSheets()).isEqualTo(1);
            var sheet = book.getSheetAt(0);
            assertThat(sheet.getRow(0).getHeightInPoints()).isEqualTo(20);
            assertThat(sheet.getRow(0).getCell(5).getHyperlink()).isNull();
            assertThat(sheet.getRow(5).getPhysicalNumberOfCells()).isZero();
            assertThat(sheet.getRow(6).getHeightInPoints()).isEqualTo(18);
            assertThat(sheet.getRow(7).getCell(1).getCellStyle().getFont().getFontHeightInPoints())
                    .isEqualTo((short) 12);
            assertThat(sheet.getRow(7).getCell(1).getCellStyle().getBorderRight())
                    .isEqualTo(org.apache.poi.ss.usermodel.BorderStyle.THIN);
            assertThat(sheet.getPaneInformation()).isNull();
            assertThat(sheet.getTabColor()).isNull();
            var cells = new ArrayList<String>();
            for (var row : sheet) for (var cell : row) cells.add(cell.getStringCellValue());
            assertThat(cells)
                    .noneMatch(
                            v ->
                                    v.contains("=SUM(1,2)")
                                            || v.contains("未包含样例")
                                            || v.equals("当前样例"));
            assertThat(sheet.getRow(2).getCell(5).getStringCellValue()).isEmpty();
        }
    }

    @Test
    void excelPreservesOversizedUnicodeTextAndSafeNamesWithoutBreakingNavigation()
            throws Exception {
        String longText = "=literal()\n" + "长备注_😀;完整内容\n".repeat(4000);
        var entries =
                List.of(
                        entry(1, "History", true, longText),
                        entry(2, "HISTORY", false),
                        entry(3, "债😀".repeat(20) + "'", false),
                        entry(4, "x".repeat(30) + "'after", false));
        for (String locale : List.of("zh-CN", "en")) {
            byte[] bytes =
                    new ExportRenderer(
                                    (a, b, c, d) -> List.of(),
                                    new MetadataCodec(new ObjectMapper()))
                            .render(
                                    new ExportDocument(locale, "2026-11-23 23:00:00", entries),
                                    new ExportRequest(
                                            List.of("1"),
                                            null,
                                            "XLSX",
                                            locale,
                                            false,
                                            null,
                                            null,
                                            null))
                            .bytes();
            try (var book = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
                var directory = book.getSheetAt(0);
                assertThat(directory.getRow(0).getHeightInPoints()).isEqualTo(15);
                assertThat(directory.getRow(0).getCell(0).getCellStyle().getFont().getBold())
                        .isFalse();
                assertThat(directory.getRow(0).getCell(0).getCellStyle().getFillPattern())
                        .isEqualTo(org.apache.poi.ss.usermodel.FillPatternType.NO_FILL);
                assertThat(directory.getRow(0).getCell(0).getCellStyle().getBorderBottom())
                        .isEqualTo(org.apache.poi.ss.usermodel.BorderStyle.THIN);
                assertThat(book.getSheet("History (2)")).isNotNull();
                assertThat(book.getSheet("HISTORY (3)")).isNotNull();
                var sheet =
                        java.util.stream.IntStream.range(1, book.getNumberOfSheets())
                                .mapToObj(book::getSheetAt)
                                .filter(
                                        s ->
                                                s.getRow(1)
                                                        .getCell(2)
                                                        .getStringCellValue()
                                                        .equals("History"))
                                .findFirst()
                                .orElseThrow();
                var cell = sheet.getRow(7).getCell(5);
                assertThat(cell.getStringCellValue())
                        .startsWith("=literal()")
                        .contains(locale.equals("en") ? "Read full text" : "查看备注全文");
                String location = cell.getHyperlink().getAddress();
                int start = Integer.parseInt(location.substring(location.lastIndexOf('A') + 1));
                var all = new StringBuilder();
                for (int row = start; row <= sheet.getLastRowNum(); row++)
                    all.append(sheet.getRow(row).getCell(0).getStringCellValue());
                assertThat(all.toString()).isEqualTo(longText);
                for (var page : book) {
                    assertThat(page.getSheetName().length()).isLessThanOrEqualTo(31);
                    assertThat(page.getSheetName()).doesNotEndWith("'");
                    assertThat(
                                    Character.isHighSurrogate(
                                            page.getSheetName()
                                                    .charAt(page.getSheetName().length() - 1)))
                            .isFalse();
                    for (var row : page) {
                        assertThat(row.getHeightInPoints()).isLessThanOrEqualTo(409);
                        for (var value : row) {
                            assertThat(value.getStringCellValue().length())
                                    .isLessThanOrEqualTo(32767);
                            assertThat(value.getCellType())
                                    .isNotEqualTo(org.apache.poi.ss.usermodel.CellType.FORMULA);
                        }
                    }
                }
            }
            var path = java.nio.file.Path.of(System.getProperty("idict.reportRoot"), "excel-edge");
            java.nio.file.Files.createDirectories(path);
            java.nio.file.Files.write(path.resolve("oversized-" + locale + ".xlsx"), bytes);
        }
    }

    @Test
    void wordHasSixFieldsMergedDescriptionAndNeverIncludesSamples() throws Exception {
        try (var doc =
                new XWPFDocument(
                        new ByteArrayInputStream(
                                render(List.of(entry(1, "orders", true)), "DOCX")))) {
            assertThat(doc.getTables()).hasSize(2);
            var metadata = doc.getTables().getFirst();
            assertThat(metadata.getRow(1).getCell(1).getText()).isEqualTo("currency");
            assertThat(metadata.getRow(1).getCell(3).getText()).isEmpty();
            assertThat(metadata.getRow(3).getTableCells()).hasSize(2);
            assertThat(metadata.getRow(3).getCell(1).getCTTc().getTcPr().getGridSpan().getVal())
                    .isEqualTo(java.math.BigInteger.valueOf(3));
            assertThat(doc.getTables().get(1).getRow(1).getTableCells()).hasSize(6);
            var fieldRows =
                    doc.getTables()
                            .get(1)
                            .getRows()
                            .subList(2, doc.getTables().get(1).getNumberOfRows());
            assertThat(
                            fieldRows.stream()
                                    .map(row -> row.getCell(5).getText())
                                    .collect(java.util.stream.Collectors.joining()))
                    .isEqualTo(REMARK);
            assertThat(fieldRows)
                    .allSatisfy(
                            row -> {
                                assertThat(row.getCell(0).getText()).isEqualTo("1");
                                assertThat(row.getCell(1).getText()).isEqualTo("currency");
                            });
            assertThat(doc.getTables().get(1).getRow(0).isRepeatHeader()).isTrue();
            assertThat(doc.getTables().get(1).getRow(1).isRepeatHeader()).isTrue();
            assertThat(doc.getDocument().xmlText())
                    .doesNotContain("=SUM(1,2)", "未包含样例数据", "PAGEREF", "iDict 1.0.0");
        }
    }

    @Test
    void multipagePdfContentsLinkToEachObjectsActualBodyPage() throws Exception {
        var entries = new ArrayList<ExportDocument.Entry>();
        for (int i = 1; i <= 24; i++) entries.add(entry(i, "orders_" + i, true));
        try (var doc = Loader.loadPDF(render(entries, "PDF"))) {
            int links = 0;
            for (var page : doc.getPages())
                for (var annotation : page.getAnnotations()) {
                    if (annotation instanceof PDAnnotationLink link
                            && link.getAction() instanceof PDActionGoTo go) {
                        var target = (PDPageDestination) go.getDestination();
                        int pageIndex = doc.getPages().indexOf(target.getPage());
                        if (pageIndex < doc.getPages().indexOf(page)) continue;
                        var strip = new PDFTextStripper();
                        strip.setStartPage(pageIndex + 1);
                        strip.setEndPage(pageIndex + 1);
                        assertThat(strip.getText(doc)).contains("orders_" + (++links), "币种");
                    }
                }
            assertThat(links).isEqualTo(24);
            assertThat(doc.getPage(2).getAnnotations()).isNotEmpty();
            assertThat(new PDFTextStripper().getText(doc))
                    .contains("USD;CNY;CAD")
                    .doesNotContain("=SUM(1,2)");
        }
    }
}
