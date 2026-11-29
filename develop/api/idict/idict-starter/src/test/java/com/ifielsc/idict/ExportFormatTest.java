// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ifielsc.idict.contract.catalog.ObjectDetail;
import com.ifielsc.idict.contract.catalog.ObjectSummary;
import com.ifielsc.idict.contract.export.ExportRequest;
import com.ifielsc.idict.contract.knowledge.AssignmentDTO;
import com.ifielsc.idict.contract.knowledge.NoteDTO;
import com.ifielsc.idict.core.catalog.MetadataCodec;
import com.ifielsc.idict.core.export.ExportDocument;
import com.ifielsc.idict.core.export.ExportRenderer;
import com.ifielsc.idict.spi.DatabaseType;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import javax.imageio.ImageIO;

class ExportFormatTest {
    @ParameterizedTest
    @ValueSource(strings = {"zh-CN", "en"})
    void bilingualFormatsContainLongTablesImagesContentsAndSafeText(String locale)
            throws Exception {
        var columns = new ArrayList<ObjectDetail.Column>();
        for (int i = 1; i <= 48; i++)
            columns.add(
                    new ObjectDetail.Column(
                            "field_" + i,
                            i,
                            "decimal(38,9)",
                            "DECIMAL",
                            null,
                            38,
                            9,
                            i != 1,
                            null,
                            null,
                            "字段说明 Field description "
                                    + i
                                    + (i == 12 ? " Long detail 中文内容".repeat(80) : ""),
                            Map.of()));
        var note =
                new NoteDTO(
                        null,
                        "OVERRIDE",
                        "=HYPERLINK(\"https://invalid.example\")",
                        "=HYPERLINK(\"https://invalid.example\")",
                        "订单说明 Business description\n" + "人工维护的原文。 Maintained content. ".repeat(6),
                        "Daily 每日",
                        "2026-11-06 10:20:30",
                        "1",
                        "2026-11-06 10:20:30");
        var fieldNotes = new java.util.LinkedHashMap<String, NoteDTO>();
        for (var c : columns) {
            String label =
                    c.ordinal() == 1
                            ? "币种"
                            : c.ordinal() == 13
                                    ? "长字段中文名 English business label ".repeat(6)
                                    : "字段中文名 " + c.ordinal();
            String remark = c.ordinal() == 1 ? "USD;CNY;CAD" : c.comment();
            fieldNotes.put(
                    c.name(),
                    new NoteDTO(
                            c.name(),
                            "OVERRIDE",
                            "legacy",
                            "legacy",
                            "",
                            null,
                            null,
                            "1",
                            "2026-11-06 10:20:30",
                            label,
                            remark,
                            c.comment(),
                            "MANUAL",
                            c.comment(),
                            "",
                            null));
        }
        var detail =
                new ObjectDetail(
                        new ObjectSummary(
                                "1",
                                "1",
                                "key",
                                "fixture",
                                "fixture",
                                "TABLE",
                                "orders 订单",
                                null,
                                "source",
                                "NOT_APPLICABLE",
                                "2026-11-06 10:20:30"),
                        new ObjectDetail.Definition(
                                new ObjectDetail.Locator(
                                        "fixture", "fixture", "TABLE", "orders 订单", null),
                                "source",
                                null,
                                "NOT_APPLICABLE",
                                Map.of(),
                                columns,
                                List.of(),
                                List.of(),
                                List.of(),
                                List.of()),
                        note,
                        fieldNotes,
                        List.of(),
                        new AssignmentDTO("1", "MANUAL", "1"),
                        List.of());
        var image = new BufferedImage(640, 240, BufferedImage.TYPE_INT_RGB);
        var g = image.createGraphics();
        g.setColor(new Color(230, 238, 246));
        g.fillRect(0, 0, 640, 240);
        g.setColor(new Color(36, 76, 116));
        g.fillRoundRect(30, 50, 200, 140, 20, 20);
        g.fillRoundRect(400, 50, 200, 140, 20, 20);
        g.setColor(Color.WHITE);
        g.drawString("orders", 90, 120);
        g.drawString("customers", 460, 120);
        g.setColor(Color.BLACK);
        g.drawLine(230, 120, 400, 120);
        g.dispose();
        var buffer = new ByteArrayOutputStream();
        ImageIO.write(image, "png", buffer);
        var picture =
                new ExportDocument.Picture("relations 关系.png", "image/png", buffer.toByteArray());
        var document =
                new ExportDocument(
                        locale,
                        "2026-11-06 10:20:30",
                        List.of(
                                new ExportDocument.Entry(
                                        "key",
                                        "Synthetic source",
                                        DatabaseType.MYSQL,
                                        List.of("业务 Business", "订单 Orders"),
                                        detail,
                                        null,
                                        List.of(picture),
                                        null),
                                new ExportDocument.Entry(
                                        "key2",
                                        "Synthetic source",
                                        DatabaseType.MYSQL,
                                        List.of(),
                                        new ObjectDetail(
                                                detail.summary(),
                                                new ObjectDetail.Definition(
                                                        detail.structure().identity(),
                                                        null,
                                                        null,
                                                        "NOT_APPLICABLE",
                                                        Map.of(),
                                                        columns.subList(0, 2),
                                                        List.of(),
                                                        List.of(),
                                                        List.of(),
                                                        List.of()),
                                                note,
                                                fieldNotes,
                                                List.of(),
                                                new AssignmentDTO(null, "RULE", null),
                                                List.of()),
                                        null,
                                        List.of(),
                                        null)));
        var renderer =
                new ExportRenderer(
                        (a, b, c, d) -> List.of(), new MetadataCodec(new ObjectMapper()));
        Path output = Path.of(System.getProperty("idict.reportRoot"), "export-artifacts");
        Files.createDirectories(output);
        for (String format : List.of("XLSX", "DOCX", "PDF")) {
            var request =
                    new ExportRequest(List.of("1"), null, format, locale, false, null, null, null);
            byte[] bytes = renderer.render(document, request).bytes();
            Files.write(
                    output.resolve(
                            "dictionary-"
                                    + locale
                                    + "."
                                    + format.toLowerCase(java.util.Locale.ROOT)),
                    bytes);
            if (format.equals("XLSX"))
                try (var book = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
                    assertThat(book.getNumberOfSheets()).isEqualTo(3);
                    assertThat(book.getAllPictures()).hasSize(1);
                    var cells = new ArrayList<String>();
                    for (var row : book.getSheetAt(1))
                        for (var cell : row) cells.add(cell.getStringCellValue());
                    assertThat(cells)
                            .contains(
                                    "币种",
                                    "USD;CNY;CAD",
                                    locale.equals("en") ? "Chinese name" : "中文名");
                    assertThat(cells).doesNotContain("legacy");
                    int formulas = 0;
                    for (var sheet : book)
                        for (var row : sheet)
                            for (var cell : row)
                                if (cell.getCellType()
                                        == org.apache.poi.ss.usermodel.CellType.FORMULA) formulas++;
                    assertThat(formulas).isZero();
                    assertThat(book.getSheetAt(0).getHyperlinkList()).hasSize(2);
                    assertThat(book.getSheetAt(1).getSheetName()).isEqualTo("orders 订单");
                    assertThat(book.getSheetAt(2).getSheetName()).isEqualTo("orders 订单 (2)");
                    assertThat(book.getSheetAt(1).getRow(0).getCell(5).getHyperlink()).isNotNull();
                    assertThat(book.getSheetAt(1).getPaneInformation()).isNull();
                    assertThat(book.getSheetAt(1).getCTWorksheet().isSetAutoFilter()).isFalse();
                    int fieldHeader = book.getSheetAt(1).getRepeatingRows().getFirstRow();
                    assertThat(book.getSheetAt(1).getRow(fieldHeader).getLastCellNum())
                            .isEqualTo((short) 6);
                    assertThat(book.getSheetAt(1).getRepeatingRows()).isNotNull();
                    assertThat(book.getSheetAt(1).getPrintSetup().getFitWidth())
                            .isEqualTo((short) 1);
                    assertThat(book.getNumCellStyles()).isLessThan(60);
                }
            else if (format.equals("DOCX"))
                try (var doc = new XWPFDocument(new ByteArrayInputStream(bytes))) {
                    assertThat(doc.getAllPictures()).hasSize(1);
                    assertThat(doc.getHeaderList()).hasSize(2);
                    for (var header : doc.getHeaderList()) {
                        assertThat(header.getAllPictures()).hasSize(1);
                        assertThat(header._getHdrFtr().xmlText()).contains("iDict", "drawing");
                        var headerBitmap =
                                ImageIO.read(
                                        new ByteArrayInputStream(
                                                header.getAllPictures().getFirst().getData()));
                        assertThat(headerBitmap.getWidth()).isEqualTo(512);
                        assertThat(headerBitmap.getColorModel().hasAlpha()).isTrue();
                    }
                    assertThat(doc.getTables()).hasSize(4);
                    assertThat(doc.getDocument().xmlText())
                            .contains("contents", "DictionaryObject", "field_48");
                    assertThat(doc.getTables().get(1).getRow(2).getCell(2).getText())
                            .isEqualTo("币种");
                    assertThat(doc.getTables().get(1).getRow(2).getCell(5).getText())
                            .isEqualTo("USD;CNY;CAD");
                    assertThat(doc.getTables().get(1).getRow(1).getTableCells()).hasSize(6);
                    assertThat(doc.getTables().get(1).getRow(0).isRepeatHeader()).isTrue();
                    assertThat(doc.getDocument().xmlText())
                            .contains("object_1", "PAGEREF", "11906");
                    assertThat(doc.getFooterList().getFirst()._getHdrFtr().xmlText())
                            .contains("PAGE")
                            .doesNotContain("NUMPAGES");
                }
            else if (format.equals("PDF"))
                try (var pdf = Loader.loadPDF(bytes)) {
                    assertThat(pdf.getNumberOfPages()).isGreaterThan(3);
                    assertThat(pdf.getPage(0).getMediaBox().getWidth())
                            .isCloseTo(595.28f, org.assertj.core.data.Offset.offset(.1f));
                    assertThat(pdf.getPage(1).getAnnotations()).hasSize(5);
                    assertThat(pdf.getDocumentCatalog().getDocumentOutline().getFirstChild())
                            .isNotNull();
                    String text = new PDFTextStripper().getText(pdf);
                    assertThat(text)
                            .contains(
                                    "field_48",
                                    "币种",
                                    "USD;CNY;CAD",
                                    "中文内容",
                                    locale.equals("en") ? "Other" : "其它");
                    assertThat(text)
                            .doesNotContain(
                                    "Sample data is not included.", "未包含样例数据", "iDict 1.0.0");
                    for (var page : pdf.getPages()) {
                        boolean brand = false;
                        for (var name : page.getResources().getXObjectNames()) {
                            var pdfImage = page.getResources().getXObject(name);
                            if (pdfImage
                                            instanceof
                                            org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject
                                                            bitmap
                                    && bitmap.getWidth() == 512
                                    && bitmap.getHeight() == 512) brand = true;
                        }
                        assertThat(brand).as("Every page includes the bundled brand mark").isTrue();
                    }
                    for (var page : pdf.getPages())
                        for (var name : page.getResources().getFontNames())
                            assertThat(page.getResources().getFont(name).isEmbedded()).isTrue();
                }
        }
    }
}
