// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.export;

import org.apache.poi.util.Units;
import org.apache.poi.wp.usermodel.HeaderFooterType;
import org.apache.poi.xwpf.usermodel.Document;
import org.apache.poi.xwpf.usermodel.LineSpacingRule;
import org.apache.poi.xwpf.usermodel.ParagraphAlignment;
import org.apache.poi.xwpf.usermodel.TableRowAlign;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.apache.poi.xwpf.usermodel.XWPFStyle;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTStyle;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STStyleType;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STTabJc;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STTabTlc;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STTblLayoutType;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STTblWidth;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.imageio.ImageIO;

/** Editable Office representation of the approved dictionary document design. */
final class WordExport {
    private static final int WIDTH = 10066;
    private static final String FONT = "Microsoft YaHei";
    private static final int[] META = {1611, 3422, 1611, 3422};
    private static final int[] FIELDS = {503, 2315, 1711, 1711, 906, 2920};

    private WordExport() {}

    static byte[] render(ExportDocument data, ExportLabels labels) throws Exception {
        var plan = new PdfExportPlan(data);
        boolean zh = data.locale().equals("zh-CN");
        try (var doc = new XWPFDocument();
                var output = new ByteArrayOutputStream()) {
            configure(doc, labels);
            cover(doc, data, labels);
            var anchors = new HashMap<String, String>();
            for (int i = 0; i < plan.items.size(); i++)
                anchors.put(plan.items.get(i).entry().key(), "object_" + (i + 1));
            if (plan.items.size() > 1) contents(doc, plan, labels, anchors);
            int index = 0;
            for (var item : plan.items) {
                var title =
                        paragraph(doc, item.number() + "  " + item.title(), 14, ExportStyle.BLUE);
                title.setStyle("DictionaryObject");
                title.setKeepNext(true);
                title.setSpacingBefore(index == 0 ? 0 : 400);
                title.setSpacingAfter(180);
                title.setPageBreak(index == 0);
                bookmark(title, anchors.get(item.entry().key()), ++index);
                metadata(doc, item.entry(), labels, zh);
                fields(doc, item, labels, zh);
                supplementary(doc, item.entry(), labels);
            }
            if (doc.getBodyElements().getLast() instanceof XWPFParagraph tail
                    && tail.getText().isBlank()) {
                // A trailing spacer must not create an otherwise empty final page.
                tail.setSpacingAfter(0);
                tail.setSpacingBetween(1, LineSpacingRule.EXACT);
                tail.getRuns().forEach(run -> run.setFontSize(1));
            }
            doc.getProperties().getCoreProperties().setTitle(labels.get("title"));
            doc.getProperties().getCoreProperties().setCreator("iDict");
            doc.enforceUpdateFields();
            doc.write(output);
            return output.toByteArray();
        }
    }

    private static void configure(XWPFDocument doc, ExportLabels labels) throws Exception {
        var section = doc.getDocument().getBody().addNewSectPr();
        var size = section.addNewPgSz();
        size.setW(BigInteger.valueOf(11906));
        size.setH(BigInteger.valueOf(16838));
        var margins = section.addNewPgMar();
        margins.setLeft(BigInteger.valueOf(920));
        margins.setRight(BigInteger.valueOf(920));
        margins.setTop(BigInteger.valueOf(1360));
        margins.setBottom(BigInteger.valueOf(960));
        margins.setHeader(BigInteger.valueOf(600));
        margins.setFooter(BigInteger.valueOf(500));
        section.addNewTitlePg();
        var styles = doc.createStyles();
        var normal = CTStyle.Factory.newInstance();
        normal.setStyleId("Normal");
        normal.setDefault(true);
        normal.setType(STStyleType.PARAGRAPH);
        normal.addNewName().setVal("Normal");
        normal.addNewRPr().addNewSz().setVal(BigInteger.valueOf(18));
        styles.addStyle(new XWPFStyle(normal));
        for (String id : List.of("Title", "DictionaryObject")) {
            var style = CTStyle.Factory.newInstance();
            style.setStyleId(id);
            style.setType(STStyleType.PARAGRAPH);
            style.addNewName().setVal(id);
            if (id.equals("DictionaryObject"))
                style.addNewPPr().addNewOutlineLvl().setVal(BigInteger.ZERO);
            styles.addStyle(new XWPFStyle(style));
        }
        var header = doc.createHeader(HeaderFooterType.DEFAULT).createParagraph();
        brand(header, 12);
        run(header.createRun(), "iDict " + labels.get("title"), 8, ExportStyle.MUTED);
        var first = doc.createHeader(HeaderFooterType.FIRST).createParagraph();
        first.setSpacingAfter(0);
        tab(first, WIDTH, false);
        brand(first, 18);
        run(first.createRun(), "iDict", 13, ExportStyle.BLUE);
        first.createRun().addTab();
        run(first.createRun(), "iDict " + labels.get("title"), 8, ExportStyle.MUTED);
        for (var type : List.of(HeaderFooterType.DEFAULT, HeaderFooterType.FIRST)) {
            var footer = doc.createFooter(type).createParagraph();
            footer.setAlignment(ParagraphAlignment.CENTER);
            run(footer.createRun(), "- ", 9, ExportStyle.MUTED);
            pageField(footer, " PAGE ", "1");
            run(footer.createRun(), " -", 9, ExportStyle.MUTED);
        }
    }

    private static void brand(XWPFParagraph paragraph, int points) throws Exception {
        var picture =
                paragraph
                        .createRun()
                        .addPicture(
                                new ByteArrayInputStream(ExportBrand.mark()),
                                Document.PICTURE_TYPE_PNG,
                                "iDict",
                                Units.toEMU(points),
                                Units.toEMU(points));
        picture.getCTPicture().getNvPicPr().getCNvPr().setDescr("iDict");
        // A fixed-width tab gives the mark a 4 pt gap without altering the body margins.
        if (!paragraph.getCTP().isSetPPr()) paragraph.getCTP().addNewPPr();
        var tabs =
                paragraph.getCTP().getPPr().isSetTabs()
                        ? paragraph.getCTP().getPPr().getTabs()
                        : paragraph.getCTP().getPPr().addNewTabs();
        var gap = tabs.insertNewTab(0);
        gap.setVal(STTabJc.LEFT);
        gap.setPos(BigInteger.valueOf((points + 4L) * 20));
        paragraph.createRun().addTab();
    }

    private static void cover(XWPFDocument doc, ExportDocument data, ExportLabels labels) {
        String source = data.entries().isEmpty() ? "" : data.entries().getFirst().source();
        double font = source.codePointCount(0, source.length()) > 32 ? 22 : 28;
        var name = paragraph(doc, source, font, ExportStyle.BLUE);
        name.setStyle("Title");
        name.setAlignment(ParagraphAlignment.CENTER);
        // Optical centre matches the approved PDF, above the sheet's physical centre.
        double measured = source.codePoints().mapToDouble(cp -> cp > 255 ? font : font * .55).sum();
        int nameLines = Math.max(1, (int) Math.ceil(measured / (WIDTH / 20.0)));
        name.setSpacingBefore(Math.max(720, 3580 - (int) ((nameLines - 1) * font * 1.25 * 10)));
        name.setSpacingAfter(0);
        name.setKeepNext(true);
        var title = paragraph(doc, labels.get("title"), 21, ExportStyle.INK);
        title.setAlignment(ParagraphAlignment.CENTER);
        title.setKeepNext(true);
        title.setSpacingAfter(140);
        var date = paragraph(doc, data.generatedAt().substring(0, 10), 12, ExportStyle.MUTED);
        date.setAlignment(ParagraphAlignment.CENTER);
    }

    private static void contents(
            XWPFDocument doc,
            PdfExportPlan plan,
            ExportLabels labels,
            Map<String, String> anchors) {
        var heading = paragraph(doc, labels.get("contents"), 13, ExportStyle.INK);
        heading.setPageBreak(true);
        heading.setAlignment(ParagraphAlignment.CENTER);
        heading.setSpacingBetween(20, LineSpacingRule.EXACT);
        heading.setSpacingAfter(280);
        heading.setKeepNext(true);
        bookmark(heading, "contents", 0);
        for (var item : plan.contents) {
            var p = paragraph(doc, "", item.category() ? 9 : 9.5, ExportStyle.INK);
            // Explicit leading keeps contents pagination consistent across office engines.
            p.setSpacingBetween(18, LineSpacingRule.EXACT);
            p.setSpacingAfter(100);
            int numberWidth = (item.number().length() + 2) * 90;
            p.setIndentationLeft(480 + item.depth() * 250 + numberWidth);
            p.setIndentationHanging(numberWidth);
            p.setIndentationRight(480);
            p.setKeepNext(item.category());
            tab(p, WIDTH - 480, true);
            String anchor = anchors.get(item.objectKey());
            link(
                    p,
                    item.number() + "  " + item.title(),
                    anchor,
                    item.category() ? 9 : 9.5,
                    item.category() ? ExportStyle.BLUE : ExportStyle.INK);
            var dots = p.createRun();
            run(dots, "", 9, "BECBDD");
            dots.addTab();
            // WordPagination persists these results after laying out the complete document.
            pageField(p, " PAGEREF " + anchor + " \\h ", "");
        }
    }

    private static void metadata(
            XWPFDocument doc, ExportDocument.Entry entry, ExportLabels labels, boolean zh) {
        var rows = DocumentExportContent.metadata(entry, labels, zh);
        var table = table(doc, 4, META);
        for (int i = 0; i < rows.size(); i++)
            for (int j = 0; j < 4; j++)
                cell(
                        table.getRow(i).getCell(j),
                        rows.get(i).get(j),
                        9,
                        j % 2 == 0 ? ExportStyle.STRIPE : "FFFFFF",
                        j % 2 == 0 ? ExportStyle.MUTED : ExportStyle.INK,
                        false,
                        true);
        var row = table.getRow(3);
        cell(
                row.getCell(0),
                labels.get("description"),
                9,
                ExportStyle.STRIPE,
                ExportStyle.MUTED,
                false,
                true);
        merge(row, 1, 3, WIDTH - META[0]);
        cell(row.getCell(1), summary(entry), 9, "FFFFFF", ExportStyle.INK, false, true);
        spacer(doc, true);
    }

    private static String summary(ExportDocument.Entry entry) {
        if (entry.detail().note() == null) return "";
        String value =
                ExportRenderer.text(entry.detail().note().description())
                        .replaceAll("(?m)^\\s*#{1,6}\\s+", "")
                        .replaceAll("\\[([^\\]]+)\\]\\([^)]*\\)", "$1")
                        .replaceAll("\\*\\*([^*]+)\\*\\*", "$1")
                        .replaceAll("(?<!\\w)_([^_]+)_(?!\\w)", "$1")
                        .replace("`", "")
                        .replaceAll("\\s+", " ")
                        .strip();
        // Conservative display-width budget, retaining literal identifier underscores.
        int units = 0, end = 0;
        while (end < value.length()) {
            int cp = value.codePointAt(end);
            int next = units + (cp > 255 ? 2 : 1);
            if (next > 150) return value.substring(0, end).stripTrailing() + "…";
            units = next;
            end += Character.charCount(cp);
        }
        return value;
    }

    private static void fields(
            XWPFDocument doc, PdfExportPlan.Item item, ExportLabels labels, boolean zh) {
        var original = DocumentExportContent.fields(item.entry(), labels);
        int[] widths = zh ? FIELDS : new int[] {503, 2315, 1711, 1711, 1057, 2769};
        var values = splitFieldRows(original, widths);
        var table = table(doc, values.size() + 2, widths);
        var identity = table.getRow(0);
        merge(identity, 0, 5, WIDTH);
        cell(
                identity.getCell(0),
                item.number() + "  " + item.title(),
                9,
                "FFFFFF",
                ExportStyle.MUTED,
                false,
                true);
        identity.setRepeatHeader(true);
        var headings = DocumentExportContent.headers(labels, zh);
        table.getRow(1).setRepeatHeader(true);
        for (int j = 0; j < FIELDS.length; j++)
            cell(
                    table.getRow(1).getCell(j),
                    headings.get(j),
                    9,
                    ExportStyle.PALE,
                    ExportStyle.BLUE,
                    j == 0 || j == 4,
                    true);
        for (int i = 0; i < values.size(); i++) {
            var row = table.getRow(i + 2);
            row.setCantSplitRow(true);
            for (int j = 0; j < FIELDS.length; j++)
                cell(
                        row.getCell(j),
                        values.get(i).get(j),
                        9,
                        Integer.parseInt(values.get(i).get(0)) % 2 == 0 ? "F8FAFC" : "FFFFFF",
                        ExportStyle.INK,
                        j == 0 || j == 4,
                        values.size() == original.size() && i < 2);
        }
        spacer(doc, false);
    }

    /** Bound exceptional rows so every continuation segment retains its field identity. */
    private static List<List<String>> splitFieldRows(List<List<String>> rows, int[] widths) {
        var result = new ArrayList<List<String>>();
        for (var row : rows) {
            var columns = new ArrayList<List<String>>();
            int segments = 1;
            for (int c = 0; c < row.size(); c++) {
                int lineUnits = Math.max(4, (widths[c] / 20 - 10) * 2 / 9);
                var parts = new ArrayList<String>();
                String value = row.get(c);
                int begin = 0, position = 0, units = 0;
                while (position < value.length()) {
                    int cp = value.codePointAt(position);
                    int next = cp == '\n' ? lineUnits : cp > 255 ? 2 : 1;
                    if (units + next > lineUnits * 10 && position > begin) {
                        parts.add(value.substring(begin, position));
                        begin = position;
                        units = 0;
                    }
                    units += next;
                    position += Character.charCount(cp);
                }
                parts.add(value.substring(begin));
                columns.add(parts);
                segments = Math.max(segments, parts.size());
            }
            for (int segment = 0; segment < segments; segment++) {
                var cells = new ArrayList<String>();
                for (int c = 0; c < row.size(); c++) {
                    var parts = columns.get(c);
                    cells.add(
                            segment < parts.size() ? parts.get(segment) : c < 2 ? row.get(c) : "");
                }
                result.add(List.copyOf(cells));
            }
        }
        return result;
    }

    private static void supplementary(
            XWPFDocument doc, ExportDocument.Entry entry, ExportLabels labels) throws Exception {
        for (var column : entry.detail().structure().columns()) {
            var note = entry.detail().columnNotes().get(column.name());
            if (note == null || ExportRenderer.text(note.description()).isBlank()) continue;
            var title =
                    paragraph(
                            doc,
                            column.name() + " - " + labels.get("description"),
                            10,
                            ExportStyle.BLUE);
            title.setKeepNext(true);
            paragraph(doc, note.description(), 9, ExportStyle.INK);
        }
        for (var picture : entry.pictures()) {
            var decoded = ImageIO.read(new ByteArrayInputStream(picture.bytes()));
            double scale = Math.min(WIDTH / 20.0 / decoded.getWidth(), 240.0 / decoded.getHeight());
            var p = doc.createParagraph();
            p.setAlignment(ParagraphAlignment.CENTER);
            p.setKeepNext(true);
            p.createRun()
                    .addPicture(
                            new ByteArrayInputStream(picture.bytes()),
                            picture.mime().equals("image/png")
                                    ? Document.PICTURE_TYPE_PNG
                                    : Document.PICTURE_TYPE_JPEG,
                            picture.name(),
                            Units.toEMU(decoded.getWidth() * scale),
                            Units.toEMU(decoded.getHeight() * scale));
            paragraph(doc, picture.name(), 9, ExportStyle.MUTED)
                    .setAlignment(ParagraphAlignment.CENTER);
        }
    }

    private static XWPFTable table(XWPFDocument doc, int rows, int[] widths) {
        var table = doc.createTable(rows, widths.length);
        table.setWidth(WIDTH);
        table.setTableAlignment(TableRowAlign.CENTER);
        table.getCTTbl().getTblPr().addNewTblLayout().setType(STTblLayoutType.FIXED);
        table.setCellMargins(100, 100, 100, 100);
        table.setInsideHBorder(XWPFTable.XWPFBorderType.SINGLE, 4, 0, ExportStyle.BORDER);
        table.setInsideVBorder(XWPFTable.XWPFBorderType.SINGLE, 4, 0, ExportStyle.BORDER);
        table.setTopBorder(XWPFTable.XWPFBorderType.SINGLE, 4, 0, ExportStyle.BORDER);
        table.setBottomBorder(XWPFTable.XWPFBorderType.SINGLE, 4, 0, ExportStyle.BORDER);
        table.setLeftBorder(XWPFTable.XWPFBorderType.SINGLE, 4, 0, ExportStyle.BORDER);
        table.setRightBorder(XWPFTable.XWPFBorderType.SINGLE, 4, 0, ExportStyle.BORDER);
        var grid = table.getCTTbl().getTblGrid();
        if (grid == null) grid = table.getCTTbl().addNewTblGrid();
        while (grid.sizeOfGridColArray() > 0) grid.removeGridCol(0);
        for (int width : widths) grid.addNewGridCol().setW(BigInteger.valueOf(width));
        for (var row : table.getRows()) {
            for (int j = 0; j < widths.length; j++)
                row.getCell(j).setWidth(Integer.toString(widths[j]));
            if (widths.length == 6) {
                var margin = row.getCell(0).getCTTc().getTcPr().addNewTcMar();
                margin.addNewLeft().setW(BigInteger.valueOf(60));
                margin.getLeft().setType(STTblWidth.DXA);
                margin.addNewRight().setW(BigInteger.valueOf(60));
                margin.getRight().setType(STTblWidth.DXA);
            }
        }
        return table;
    }

    private static void merge(XWPFTableRow row, int from, int through, int width) {
        row.getCell(from)
                .getCTTc()
                .getTcPr()
                .addNewGridSpan()
                .setVal(BigInteger.valueOf(through - from + 1));
        row.getCell(from).setWidth(Integer.toString(width));
        for (int i = through; i > from; i--) row.removeCell(i);
    }

    private static void cell(
            XWPFTableCell cell,
            String value,
            double size,
            String fill,
            String color,
            boolean center,
            boolean keep) {
        cell.setColor(fill);
        cell.setVerticalAlignment(XWPFTableCell.XWPFVertAlign.CENTER);
        var p = cell.getParagraphs().getFirst();
        p.setSpacingBefore(0);
        p.setSpacingAfter(0);
        p.setSpacingBetween(12.5, LineSpacingRule.AT_LEAST);
        p.setAlignment(center ? ParagraphAlignment.CENTER : ParagraphAlignment.LEFT);
        p.setKeepNext(keep);
        lines(p, value, size, color);
    }

    private static void spacer(XWPFDocument doc, boolean keep) {
        var p = paragraph(doc, "", 2, ExportStyle.INK);
        p.setSpacingBetween(2, LineSpacingRule.EXACT);
        p.setSpacingAfter(100);
        p.setKeepNext(keep);
    }

    private static XWPFParagraph paragraph(
            XWPFDocument doc, String text, double size, String color) {
        var p = doc.createParagraph();
        p.setSpacingBefore(0);
        p.setSpacingAfter(100);
        p.setSpacingBetween(1.25);
        lines(p, text, size, color);
        return p;
    }

    private static void lines(XWPFParagraph p, String text, double size, String color) {
        var values = ExportRenderer.text(text).split("\n", -1);
        for (int i = 0; i < values.length; i++) {
            if (i > 0) p.createRun().addBreak();
            run(p.createRun(), values[i], size, color);
        }
    }

    private static void run(XWPFRun run, String text, double size, String color) {
        run.setFontFamily(FONT);
        run.setFontFamily(FONT, XWPFRun.FontCharRange.eastAsia);
        run.setFontSize(size);
        run.setColor(color);
        run.setText(text);
    }

    private static void bookmark(XWPFParagraph p, String name, int id) {
        var start = p.getCTP().addNewBookmarkStart();
        start.setName(name);
        start.setId(BigInteger.valueOf(id));
        p.getCTP().addNewBookmarkEnd().setId(BigInteger.valueOf(id));
    }

    private static void link(
            XWPFParagraph p, String text, String anchor, double size, String color) {
        var link = p.getCTP().addNewHyperlink();
        link.setAnchor(anchor);
        run(new XWPFRun(link.addNewR(), p), text, size, color);
    }

    private static void tab(XWPFParagraph p, int position, boolean leader) {
        var properties = p.getCTP().isSetPPr() ? p.getCTP().getPPr() : p.getCTP().addNewPPr();
        var tab = properties.addNewTabs().addNewTab();
        tab.setVal(STTabJc.RIGHT);
        if (leader) tab.setLeader(STTabTlc.DOT);
        tab.setPos(BigInteger.valueOf(position));
    }

    private static void pageField(XWPFParagraph p, String instruction, String cached) {
        var field = p.getCTP().addNewFldSimple();
        field.setInstr(instruction);
        field.setDirty(true);
        run(new XWPFRun(field.addNewR(), p), cached, 9, ExportStyle.MUTED);
    }
}
