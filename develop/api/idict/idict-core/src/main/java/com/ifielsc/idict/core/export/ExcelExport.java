// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.export;

import org.apache.poi.common.usermodel.HyperlinkType;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.PrintSetup;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.awt.Color;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import javax.imageio.ImageIO;

/** Native, source-scoped workbook; user text is always written as text, never formulas. */
final class ExcelExport {
    private static final int[] WIDTHS = {8, 29, 25, 23, 10, 64};
    private static final int MAX_ROWS = 1_048_576;
    private final XSSFWorkbook book;
    private final ExportLabels labels;
    private final boolean zh;
    private final XSSFCellStyle normal,
            stripe,
            label,
            header,
            title,
            link,
            directory,
            directoryLink;
    private final Map<String, XSSFCellStyle> variants = new HashMap<>();
    private final Set<String> usedNames = new HashSet<>();

    private record FullText(int row, int column, String title, String value, boolean linkSource) {
        FullText(int row, int column, String title, String value) {
            this(row, column, title, value, true);
        }
    }

    private ExcelExport(XSSFWorkbook book, ExportLabels labels, boolean zh) {
        this.book = book;
        this.labels = labels;
        this.zh = zh;
        normal = style(11, false, null, "000000", true);
        stripe = style(11, false, ExportStyle.STRIPE, "000000", true);
        label = style(11, false, ExportStyle.STRIPE, "000000", true);
        header = style(11, true, ExportStyle.PALE, ExportStyle.BLUE, true);
        header.getFont().setFontName("Microsoft YaHei");
        header.setAlignment(HorizontalAlignment.CENTER);
        title = style(15, true, null, ExportStyle.BLUE, false);
        link = style(11, false, null, ExportStyle.BLUE, false);
        directory = style(11, false, null, "000000", false);
        directoryLink = style(12, false, null, ExportStyle.BLUE, false);
        for (var s : List.of(directory, directoryLink)) {
            s.setBorderBottom(BorderStyle.THIN);
            s.setBottomBorderColor(color(ExportStyle.BORDER));
        }
        usedNames.add("history");
        usedNames.add(labels.get("contents").toLowerCase(Locale.ROOT));
    }

    static byte[] render(ExportDocument data, ExportLabels labels) throws Exception {
        try (var book = new XSSFWorkbook();
                var out = new ByteArrayOutputStream()) {
            new ExcelExport(book, labels, "zh-CN".equals(data.locale())).build(data);
            book.write(out);
            return out.toByteArray();
        }
    }

    private void build(ExportDocument data) throws Exception {
        var plan = new PdfExportPlan(data);
        XSSFSheet contents = plan.items.size() > 1 ? sheet(labels.get("contents")) : null;
        var sheets = new HashMap<String, XSSFSheet>();
        for (var item : plan.items)
            sheets.put(
                    item.entry().key(),
                    sheet(sheetName(item.entry().detail().summary().objectName())));
        var locations = new HashMap<String, Integer>();
        if (contents != null) {
            int r = 0;
            for (var item : plan.contents) {
                String text = "    ".repeat(item.depth()) + item.number() + "  " + item.title();
                int first = r;
                for (String part : chunks(text, width(0, 5), 1)) {
                    merged(contents, r, 0, 5, part, item.category() ? directory : directoryLink);
                    contents.getRow(r).setHeightInPoints(15);
                    if (!item.category())
                        hyperlink(contents, r, 0, sheets.get(item.objectKey()), 0, 0, false);
                    r++;
                }
                if (!item.category()) locations.put(item.objectKey(), first);
            }
            book.setPrintArea(0, 0, 5, 0, Math.max(0, r - 1));
        }
        for (var item : plan.items)
            detail(
                    sheets.get(item.entry().key()),
                    item,
                    contents,
                    locations.get(item.entry().key()));
        book.setActiveSheet(0);
        book.setSelectedTab(0);
    }

    private void detail(
            XSSFSheet sheet, PdfExportPlan.Item item, XSSFSheet contents, Integer directoryRow)
            throws Exception {
        var entry = item.entry();
        var full = new ArrayList<FullText>();
        int r = 0;
        for (String part :
                chunks(
                        item.number() + " " + item.title(),
                        width(0, contents == null ? 5 : 4) * 11 / 15,
                        1)) {
            merged(sheet, r, 0, contents == null ? 5 : 4, part, title);
            sheet.getRow(r++).setHeightInPoints(20);
        }
        if (contents != null) {
            cell(sheet, 0, 5, labels.get("back"), variant(link, 11, HorizontalAlignment.RIGHT));
            hyperlink(sheet, 0, 5, contents, directoryRow, 0);
        }
        var metadata = DocumentExportContent.metadata(entry, labels, zh);
        for (int i = 0; i < metadata.size(); i++) {
            var values = metadata.get(i);
            if (i == 1) {
                // Keep keys inline. Extremely large definitions continue within the metadata
                // block instead of becoming remark links or exceeding Excel's row-height limit.
                var primary = chunks(ExportRenderer.text(values.get(1)), width(2, 2), 24);
                var unique = chunks(ExportRenderer.text(values.get(3)), width(5, 5), 24);
                for (int part = 0; part < Math.max(primary.size(), unique.size()); part++) {
                    merged(sheet, r, 0, 1, values.get(0), label);
                    cell(sheet, r, 2, part < primary.size() ? primary.get(part) : "", normal);
                    merged(sheet, r, 3, 4, values.get(2), label);
                    cell(sheet, r, 5, part < unique.size() ? unique.get(part) : "", normal);
                    fitRow(sheet, r++, 14);
                }
                continue;
            }
            merged(sheet, r, 0, 1, values.get(0), label);
            cell(
                    sheet,
                    r,
                    2,
                    abbreviated(values.get(1), width(2, 2), 2, r, 2, values.get(0), full),
                    variant(normal, i == 0 ? 12 : 11, HorizontalAlignment.LEFT));
            merged(sheet, r, 3, 4, values.get(2), label);
            cell(
                    sheet,
                    r,
                    5,
                    abbreviated(values.get(3), width(5, 5), 2, r, 5, values.get(2), full),
                    normal);
            fitRow(sheet, r++, 14);
        }
        merged(sheet, r, 0, 1, labels.get("description"), label);
        String description =
                ExportRenderer.text(
                        entry.detail().note() == null ? null : entry.detail().note().description());
        merged(
                sheet,
                r,
                2,
                5,
                abbreviated(description, width(2, 5), 2, r, 2, labels.get("description"), full),
                normal);
        fitRow(sheet, r++, 14);
        row(sheet, r++).setHeightInPoints(14);
        int fieldHeader = r;
        var headers = DocumentExportContent.headers(labels, zh);
        for (int c = 0; c < 6; c++) cell(sheet, r, c, headers.get(c), header);
        row(sheet, r++).setHeightInPoints(18);
        var fieldRows = new HashMap<String, Integer>();
        for (var values : DocumentExportContent.fields(entry, labels)) {
            fieldRows.put(values.get(1), r);
            XSSFCellStyle style = (r - fieldHeader) % 2 == 0 ? stripe : normal;
            for (int c = 0; c < 6; c++) {
                String text = ExportRenderer.text(values.get(c));
                boolean longRemark =
                        c == 5 && (lines(text, width(c, c), 11) > 3 || text.length() > 30000);
                String shown =
                        abbreviated(
                                text,
                                width(c, c),
                                longRemark ? 2 : 6,
                                r,
                                c,
                                values.get(1) + " · " + headers.get(c),
                                full);
                cell(
                        sheet,
                        r,
                        c,
                        shown,
                        variant(
                                style,
                                c == 1 ? 12 : 11,
                                c == 0 || c == 4
                                        ? HorizontalAlignment.CENTER
                                        : HorizontalAlignment.LEFT));
            }
            fitRow(sheet, r++, 14);
        }
        // The full text is outside the one-field-per-row area. No automatic filter or frozen pane.
        for (var column : entry.detail().structure().columns()) {
            var note = entry.detail().columnNotes().get(column.name());
            if (note != null && !ExportRenderer.text(note.description()).isBlank())
                full.add(
                        new FullText(
                                fieldRows.get(column.name()),
                                1,
                                column.name() + " · " + labels.get("description"),
                                ExportRenderer.text(note.description()),
                                false));
        }
        for (var text : full) {
            row(sheet, r++).setHeightInPoints(14);
            int target = r;
            String heading = text.title() + (zh ? "全文" : " (full text)");
            for (String part : chunks(heading, width(0, 4), 1)) {
                merged(sheet, r, 0, 4, part, header);
                row(sheet, r++).setHeightInPoints(18);
            }
            String back =
                    text.row() < fieldHeader
                            ? (zh ? "返回原位置" : "Back to source cell")
                            : (zh ? "返回字段" : "Back to field");
            cell(sheet, target, 5, back, link);
            hyperlink(sheet, target, 5, sheet, text.row(), text.column());
            if (text.linkSource()) hyperlink(sheet, text.row(), text.column(), sheet, target, 0);
            for (String part : chunks(text.value(), width(0, 5), 12)) {
                merged(sheet, r, 0, 5, part, normal);
                row(sheet, r++)
                        .setHeightInPoints(Math.max(14, lines(part, width(0, 5), 11) * 14 + 4));
            }
        }
        if (!entry.pictures().isEmpty()) {
            row(sheet, r++).setHeightInPoints(14);
            merged(sheet, r, 0, 5, labels.get("images"), header);
            row(sheet, r++).setHeightInPoints(18);
            for (var p : entry.pictures()) {
                var decoded = ImageIO.read(new ByteArrayInputStream(p.bytes()));
                if (decoded == null) throw new IllegalArgumentException("Invalid export image");
                int id =
                        book.addPicture(
                                p.bytes(),
                                p.mime().equals("image/png")
                                        ? XSSFWorkbook.PICTURE_TYPE_PNG
                                        : XSSFWorkbook.PICTURE_TYPE_JPEG);
                var anchor = book.getCreationHelper().createClientAnchor();
                anchor.setCol1(0);
                anchor.setRow1(r);
                var picture = sheet.createDrawingPatriarch().createPicture(anchor, id);
                picture.resize();
                picture.resize(Math.min(720.0 / decoded.getWidth(), 240.0 / decoded.getHeight()));
                int end = picture.getClientAnchor().getRow2() + 1;
                for (; r <= end; r++) row(sheet, r);
                for (String part : chunks(ExportRenderer.text(p.name()), width(0, 5), 1)) {
                    merged(sheet, r, 0, 5, part, link);
                    row(sheet, r++).setHeightInPoints(14);
                }
            }
        }
        sheet.setRepeatingRows(new CellRangeAddress(fieldHeader, fieldHeader, -1, -1));
        book.setPrintArea(book.getSheetIndex(sheet), 0, 5, 0, r - 1);
    }

    private String abbreviated(
            String value,
            double width,
            int maxLines,
            int row,
            int col,
            String heading,
            List<FullText> full) {
        String text = ExportRenderer.text(value);
        if (text.length() <= 30000 && lines(text, width, col == 1 ? 12 : 11) <= maxLines)
            return text;
        full.add(new FullText(row, col, heading, text));
        String paragraph = text.split("\\n", 2)[0];
        String preview = chunks(paragraph, width, maxLines).getFirst();
        if (preview.length() < text.length()) preview += "…";
        return preview + "\n" + (zh ? "查看备注全文" : "Read full text");
    }

    private XSSFSheet sheet(String name) {
        var sheet = book.createSheet(name);
        sheet.setDisplayGridlines(false);
        sheet.setDefaultRowHeightInPoints(14);
        for (int c = 0; c < WIDTHS.length; c++) sheet.setColumnWidth(c, WIDTHS[c] * 256);
        sheet.getPrintSetup().setPaperSize(PrintSetup.A4_PAPERSIZE);
        sheet.getPrintSetup().setLandscape(true);
        sheet.getPrintSetup().setFitWidth((short) 1);
        sheet.getPrintSetup().setFitHeight((short) 0);
        sheet.setFitToPage(true);
        sheet.setAutobreaks(true);
        sheet.setMargin(org.apache.poi.ss.usermodel.Sheet.LeftMargin, .3);
        sheet.setMargin(org.apache.poi.ss.usermodel.Sheet.RightMargin, .3);
        sheet.setMargin(org.apache.poi.ss.usermodel.Sheet.TopMargin, .45);
        sheet.setMargin(org.apache.poi.ss.usermodel.Sheet.BottomMargin, .45);
        sheet.getPrintSetup().setHeaderMargin(.18);
        sheet.getPrintSetup().setFooterMargin(.18);
        sheet.getHeader().setLeft("iDict " + labels.get("title"));
        // Escape ampersands: they introduce formatting controls in Excel headers.
        sheet.getHeader().setRight(name.replace("&", "&&"));
        sheet.getFooter().setCenter("- &P -");
        return sheet;
    }

    private String sheetName(String value) {
        String base =
                ExportRenderer.text(value).replaceAll("[\\p{Cntrl}\\\\/?:*\\[\\]]", " ").strip();
        while (base.startsWith("'")) base = base.substring(1);
        while (base.endsWith("'")) base = base.substring(0, base.length() - 1);
        if (base.isBlank()) base = "Object";
        String name = truncate(base, 31);
        while (name.endsWith("'")) name = name.substring(0, name.length() - 1);
        for (int n = 2; !usedNames.add(name.toLowerCase(Locale.ROOT)); n++) {
            String suffix = " (" + n + ")";
            name = truncate(base, 31 - suffix.length()) + suffix;
        }
        return name;
    }

    private static String truncate(String value, int units) {
        int end = Math.min(value.length(), units);
        if (end > 0 && Character.isHighSurrogate(value.charAt(end - 1))) end--;
        return value.substring(0, end);
    }

    private org.apache.poi.ss.usermodel.Row row(XSSFSheet sheet, int number) {
        if (number >= MAX_ROWS) throw new IllegalArgumentException("Workbook row limit");
        var row = sheet.getRow(number);
        return row == null ? sheet.createRow(number) : row;
    }

    private void cell(XSSFSheet sheet, int r, int c, String text, XSSFCellStyle style) {
        var cell = row(sheet, r).createCell(c);
        cell.setCellValue(text);
        cell.setCellStyle(style);
    }

    private void merged(
            XSSFSheet sheet, int r, int first, int last, String text, XSSFCellStyle style) {
        for (int c = first; c <= last; c++) cell(sheet, r, c, c == first ? text : "", style);
        if (first < last) sheet.addMergedRegion(new CellRangeAddress(r, r, first, last));
    }

    private void fitRow(XSSFSheet sheet, int r, float minimum) {
        int count = 1;
        var row = sheet.getRow(r);
        for (var cell : row) {
            int first = cell.getColumnIndex(), last = first;
            for (var region : sheet.getMergedRegions())
                if (region.isInRange(r, first)) {
                    last = region.getLastColumn();
                    break;
                }
            count =
                    Math.max(
                            count,
                            lines(
                                    cell.getStringCellValue(),
                                    width(first, last),
                                    ((XSSFCellStyle) cell.getCellStyle())
                                            .getFont()
                                            .getFontHeightInPoints()));
        }
        row.setHeightInPoints(Math.max(minimum, count == 1 ? 14 : count * 14 + 6));
    }

    private void hyperlink(
            XSSFSheet sheet, int r, int c, XSSFSheet target, int targetRow, int targetCol) {
        hyperlink(sheet, r, c, target, targetRow, targetCol, true);
    }

    private void hyperlink(
            XSSFSheet sheet,
            int r,
            int c,
            XSSFSheet target,
            int targetRow,
            int targetCol,
            boolean underline) {
        var value = book.getCreationHelper().createHyperlink(HyperlinkType.DOCUMENT);
        value.setAddress(
                "'"
                        + target.getSheetName().replace("'", "''")
                        + "'!"
                        + org.apache.poi.ss.util.CellReference.convertNumToColString(targetCol)
                        + (targetRow + 1));
        var cell = sheet.getRow(r).getCell(c);
        cell.setHyperlink(value);
        var style =
                variant(
                        (XSSFCellStyle) cell.getCellStyle(),
                        cell.getCellStyle().getFont().getFontHeightInPoints(),
                        cell.getCellStyle().getAlignment());
        String key = "link:" + underline + ":" + style.getIndex();
        cell.setCellStyle(
                variants.computeIfAbsent(
                        key,
                        ignored -> {
                            var s = book.createCellStyle();
                            s.cloneStyleFrom(style);
                            var font = book.createFont();
                            font.setFontName(style.getFont().getFontName());
                            font.setFontHeightInPoints(style.getFont().getFontHeightInPoints());
                            font.setColor(color(ExportStyle.BLUE));
                            font.setUnderline(
                                    underline
                                            ? org.apache.poi.ss.usermodel.Font.U_SINGLE
                                            : org.apache.poi.ss.usermodel.Font.U_NONE);
                            s.setFont(font);
                            return s;
                        }));
    }

    private XSSFCellStyle variant(XSSFCellStyle base, int size, HorizontalAlignment alignment) {
        String key = base.getIndex() + ":" + size + ":" + alignment;
        return variants.computeIfAbsent(
                key,
                ignored -> {
                    var style = book.createCellStyle();
                    style.cloneStyleFrom(base);
                    var font = book.createFont();
                    font.setFontName("Calibri");
                    font.setFontHeightInPoints((short) size);
                    font.setColor(base.getFont().getXSSFColor());
                    style.setFont(font);
                    style.setAlignment(alignment);
                    return style;
                });
    }

    private XSSFCellStyle style(int size, boolean bold, String fill, String text, boolean border) {
        var s = book.createCellStyle();
        s.setWrapText(true);
        s.setVerticalAlignment(VerticalAlignment.CENTER);
        if (fill != null) {
            s.setFillForegroundColor(color(fill));
            s.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        }
        if (border) {
            s.setBorderBottom(BorderStyle.THIN);
            s.setBorderTop(BorderStyle.THIN);
            s.setBorderLeft(BorderStyle.THIN);
            s.setBorderRight(BorderStyle.THIN);
            s.setBottomBorderColor(color(ExportStyle.BORDER));
            s.setTopBorderColor(color(ExportStyle.BORDER));
            s.setLeftBorderColor(color(ExportStyle.BORDER));
            s.setRightBorderColor(color(ExportStyle.BORDER));
        }
        var font = book.createFont();
        font.setFontName("Calibri");
        font.setFontHeightInPoints((short) size);
        font.setBold(bold);
        font.setColor(color(text));
        s.setFont(font);
        return s;
    }

    private static XSSFColor color(String hex) {
        return new XSSFColor(Color.decode("#" + hex), null);
    }

    private static double width(int first, int last) {
        double total = 0;
        for (int c = first; c <= last; c++) total += WIDTHS[c];
        return total - 2;
    }

    private static int lines(String value, double width, int fontSize) {
        double capacity = Math.max(1, width * .82 * 11 / fontSize);
        int count = 1;
        double used = 0;
        for (int cp : value.codePoints().toArray()) {
            double size = cp > 255 ? 2 : cp == '\t' ? 4 : 1;
            if (cp == '\n') {
                count++;
                used = 0;
            } else {
                if (used + size > capacity) {
                    count++;
                    used = 0;
                }
                used += size;
            }
        }
        return count;
    }

    /** Every input code point is retained exactly once across the returned parts. */
    private static List<String> chunks(String value, double width, int maxLines) {
        var parts = new ArrayList<String>();
        double capacity = Math.max(1, width * .82), used = 0;
        int start = 0, count = 1;
        for (int i = 0; i < value.length(); ) {
            int cp = value.codePointAt(i);
            double size = cp > 255 ? 2 : cp == '\t' ? 4 : 1;
            boolean nextLine = cp == '\n' || used + size > capacity;
            if (i - start >= 30000 || nextLine && count >= maxLines) {
                parts.add(value.substring(start, i));
                start = i;
                count = 1;
                used = 0;
            } else if (nextLine) {
                count++;
                used = 0;
            }
            if (cp != '\n') used += size;
            i += Character.charCount(cp);
        }
        parts.add(value.substring(start));
        return parts;
    }
}
