// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.export;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.pdmodel.interactive.action.PDActionGoTo;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageXYZDestination;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** PDF-only layout. Office exports keep their existing shared blocks and styles. */
final class PdfExport implements AutoCloseable {
    private static final float PAGE_HEIGHT = PDRectangle.A4.getHeight();
    private static final float LEFT = 46, WIDTH = PDRectangle.A4.getWidth() - 2 * LEFT;
    private static final float TOP = PAGE_HEIGHT - 68, BOTTOM = 48;
    private static final float FONT = 9, LEADING = 12.5f, PAD = 5;
    private static final float TITLE_FONT = 14, TITLE_LEADING = 20, BACK_FONT = 9;
    private static final float[] FIELDS = {
        WIDTH * .05f, WIDTH * .23f, WIDTH * .17f, WIDTH * .17f, WIDTH * .09f, WIDTH * .29f
    };
    private static final float[] META = {WIDTH * .16f, WIDTH * .34f, WIDTH * .16f, WIDTH * .34f};
    private static final float[] SUMMARY = {META[0], WIDTH - META[0]};
    private static final Color BLUE = Color.decode("#3264DC"),
            INK = Color.decode("#26344B"),
            MUTED = Color.decode("#52627A"),
            PALE = Color.decode("#EDF3FF"),
            BORDER = Color.decode("#DCE3ED"),
            LEADER = Color.decode("#BECBDD"),
            STRIPE = Color.decode("#F8FAFC");
    private final PDDocument doc;
    private final PDType0Font font;
    private final ExportDocument data;
    private final ExportLabels labels;
    private final PdfExportPlan plan;
    private final boolean zh;
    private final List<TocRow> tocRows = new ArrayList<>();
    private final Map<String, Position> positions = new HashMap<>();
    private final Map<String, Position> contentsPositions = new HashMap<>();
    private final List<BackLink> backLinks = new ArrayList<>();
    private PDPageContentStream stream;
    private PDPage page;
    private float y;
    private PdfExportPlan.Item current;

    private record Position(PDPage page, float top) {}

    private record TocRow(
            PdfExportPlan.Contents item,
            int page,
            float top,
            float size,
            float left,
            List<String> lines,
            float height) {}

    private record BackLink(PDPage page, PDRectangle area, String key) {}

    private PdfExport(PDDocument doc, PDType0Font font, ExportDocument data, ExportLabels labels) {
        this.doc = doc;
        this.font = font;
        this.data = data;
        this.labels = labels;
        this.plan = new PdfExportPlan(data);
        this.zh = "zh-CN".equals(data.locale());
    }

    static byte[] render(ExportDocument data, ExportLabels labels) throws Exception {
        if (data.entries().isEmpty()) throw new IllegalArgumentException("Empty PDF");
        try (var doc = new PDDocument();
                var input = PdfExport.class.getResourceAsStream("/fonts/NotoSansSC-Regular.ttf");
                var out = new ByteArrayOutputStream()) {
            var font = PDType0Font.load(doc, input, true);
            try (var pdf = new PdfExport(doc, font, data, labels)) {
                pdf.layout();
                doc.getDocumentInformation()
                        .setTitle(data.entries().getFirst().source() + " - " + labels.get("title"));
                doc.getDocumentInformation().setAuthor("iDict");
                doc.save(out);
                return out.toByteArray();
            }
        }
    }

    private void layout() throws IOException {
        doc.addPage(new PDPage(PDRectangle.A4));
        int tocPages = measureContents();
        for (int i = 0; i < tocPages; i++) doc.addPage(new PDPage(PDRectangle.A4));
        newPage(false);
        for (var item : plan.items) object(item);
        close();
        cover();
        contents();
        bookmarks();
        for (var link : backLinks)
            link(link.page(), link.area(), contentsPositions.get(link.key()));
        var brand = PDImageXObject.createFromByteArray(doc, ExportBrand.mark(), "iDict");
        for (int i = 0; i < doc.getNumberOfPages(); i++) {
            try (var out =
                    new PDPageContentStream(
                            doc, doc.getPage(i), PDPageContentStream.AppendMode.APPEND, true)) {
                String header = "iDict " + (zh ? "数据字典" : "Data Dictionary");
                if (i == 0) {
                    out.drawImage(brand, LEFT, PAGE_HEIGHT - 39, 18, 18);
                    text(out, "iDict", LEFT + 22, PAGE_HEIGHT - 35, 13, BLUE);
                    text(out, header, LEFT + WIDTH - width(header, 8), PAGE_HEIGHT - 35, 8, MUTED);
                } else {
                    out.drawImage(brand, LEFT, PAGE_HEIGHT - 38, 12, 12);
                    text(out, header, LEFT + 16, PAGE_HEIGHT - 35, 9, MUTED);
                    out.setStrokingColor(BORDER);
                    out.setLineWidth(.45f);
                    out.moveTo(LEFT, PAGE_HEIGHT - 44);
                    out.lineTo(LEFT + WIDTH, PAGE_HEIGHT - 44);
                    out.stroke();
                }
                centered(out, "- " + (i + 1) + " -", 24, 8, MUTED);
            }
        }
    }

    private int measureContents() throws IOException {
        if (plan.items.size() == 1) return 0;
        int index = 1;
        float top = TOP - 40;
        var measured = new ArrayList<TocRow>();
        for (var item : plan.contents) {
            // Categories are slightly smaller than table entries, as approved.
            float size = item.category() ? 9 : 9.5f;
            float x = LEFT + item.depth() * 13;
            float hanging = Math.min(width(item.number() + "  ", size), 70);
            var lines =
                    wrapHanging(
                            item.number() + "  " + item.title(),
                            size,
                            WIDTH - item.depth() * 13 - 43,
                            hanging);
            float height = lines.size() * 14 + (item.depth() == 0 ? 7 : 3);
            measured.add(new TocRow(item, 0, 0, size, x, lines, height));
        }
        for (int i = 0; i < measured.size(); i++) {
            var row = measured.get(i);
            float keep = row.height();
            // Never orphan a category path without its first selected table.
            for (int j = i + 1; row.item().category() && j < measured.size(); j++) {
                keep += measured.get(j).height();
                if (!measured.get(j).item().category()) break;
            }
            if (top - Math.min(keep, TOP - 40 - BOTTOM) < BOTTOM) {
                index++;
                top = TOP - 40;
            }
            if (row.height() > TOP - 40 - BOTTOM) throw new IOException("Contents entry too tall");
            tocRows.add(
                    new TocRow(
                            row.item(),
                            index,
                            top,
                            row.size(),
                            row.left(),
                            row.lines(),
                            row.height()));
            top -= row.height();
        }
        return index;
    }

    private void cover() throws IOException {
        try (var out = new PDPageContentStream(doc, doc.getPage(0))) {
            String source = ExportRenderer.text(data.entries().getFirst().source());
            float size = 28;
            List<String> names = wrap(source, size, WIDTH);
            while (names.size() > 3 && size > 22) names = wrap(source, --size, WIDTH);
            float nameLeading = size * 1.4f;
            float total = names.size() * nameLeading + 22 + 30 + 20 + 17;
            float baseline = PAGE_HEIGHT * .60f + 6 * 72 / 25.4f + total / 2 - size;
            for (String line : names) {
                centered(out, line, baseline, size, BLUE);
                baseline -= nameLeading;
            }
            baseline -= 12;
            centered(out, labels.get("title"), baseline, 21, INK);
            baseline -= 40;
            String date =
                    data.generatedAt().length() >= 10
                            ? data.generatedAt().substring(0, 10)
                            : data.generatedAt();
            centered(out, date, baseline, 12, MUTED);
        }
    }

    private void contents() throws IOException {
        int index = -1;
        PDPageContentStream out = null;
        try {
            for (var row : tocRows) {
                if (index != row.page()) {
                    if (out != null) out.close();
                    index = row.page();
                    out = new PDPageContentStream(doc, doc.getPage(index));
                    centered(out, labels.get("contents"), TOP - 10, 13, INK);
                }
                float baseline = row.top() - row.size();
                float hanging = Math.min(width(row.item().number() + "  ", row.size()), 70);
                for (int line = 0; line < row.lines().size(); line++) {
                    float x = row.left() + (line == 0 ? 0 : hanging);
                    String value = row.lines().get(line);
                    text(out, value, x, baseline, row.size(), row.item().category() ? BLUE : INK);
                    if (line == row.lines().size() - 1) {
                        var position = positions.get(row.item().objectKey());
                        String number =
                                Integer.toString(doc.getPages().indexOf(position.page()) + 1);
                        float end = LEFT + WIDTH - 34;
                        float start = x + width(value, row.size()) + 8;
                        if (start < end) {
                            out.setStrokingColor(LEADER);
                            out.setLineWidth(.5f);
                            out.setLineDashPattern(new float[] {1, 2.4f}, 0);
                            out.moveTo(start, baseline + 2);
                            out.lineTo(end, baseline + 2);
                            out.stroke();
                            out.setLineDashPattern(new float[] {}, 0);
                        }
                        text(out, number, LEFT + WIDTH - width(number, 9), baseline, 9, INK);
                    }
                    baseline -= 14;
                }
                var tocPage = doc.getPage(index);
                link(
                        tocPage,
                        new PDRectangle(
                                row.left(),
                                row.top() - row.height(),
                                LEFT + WIDTH - row.left(),
                                row.height()),
                        positions.get(row.item().objectKey()));
                if (!row.item().category())
                    contentsPositions.put(
                            row.item().objectKey(), new Position(tocPage, row.top() + 3));
            }
        } finally {
            if (out != null) out.close();
        }
    }

    private void bookmarks() {
        var outline = new PDDocumentOutline();
        doc.getDocumentCatalog().setDocumentOutline(outline);
        var ancestors = new ArrayList<PDOutlineItem>();
        for (var row : plan.contents) {
            var item = new PDOutlineItem();
            item.setTitle(row.number() + " " + row.title());
            item.setDestination(destination(positions.get(row.objectKey())));
            while (ancestors.size() > row.depth()) ancestors.removeLast();
            if (ancestors.isEmpty()) outline.addLast(item);
            else ancestors.getLast().addLast(item);
            if (row.category()) ancestors.add(item);
        }
    }

    private void object(PdfExportPlan.Item item) throws IOException {
        var metadata = metadata(item.entry());
        var columns = fields(item.entry());
        var summary = List.of(labels.get("description"), summary(item.entry()));
        String title = item.number() + "  " + item.title();
        float backWidth = width(labels.get("back"), BACK_FONT);
        float titleWidth = WIDTH - (plan.items.size() > 1 ? backWidth + 14 : 0);
        float opening = wrap(title, TITLE_FONT, titleWidth).size() * TITLE_LEADING + 12;
        for (var row : metadata) opening += rowHeight(row, META);
        opening += rowHeight(summary, SUMMARY) + 12 + rowHeight(headers(), FIELDS);
        for (var row : columns.subList(0, Math.min(3, columns.size())))
            opening += rowHeight(row, FIELDS);
        if (current != null) y -= 25;
        if (y - Math.min(opening, TOP - BOTTOM) < BOTTOM) {
            current = null;
            newPage(false);
        }
        current = item;
        positions.put(item.entry().key(), new Position(page, y + 4));
        if (plan.items.size() > 1) {
            String back = labels.get("back");
            text(stream, back, LEFT + WIDTH - backWidth, y - 12, BACK_FONT, BLUE);
            backLinks.add(
                    new BackLink(
                            page,
                            new PDRectangle(LEFT + WIDTH - backWidth, y - 16, backWidth, 14),
                            item.entry().key()));
        }
        for (String line : wrap(title, TITLE_FONT, titleWidth)) {
            ensure(TITLE_LEADING + 2, false);
            text(stream, line, LEFT, y - TITLE_FONT, TITLE_FONT, BLUE);
            y -= TITLE_LEADING;
        }
        y -= 12;
        for (var row : metadata) tableRow(row, META, false, false, false);
        tableRow(summary, SUMMARY, false, false, false);
        y -= 12;
        header();
        for (int i = 0; i < columns.size(); i++)
            tableRow(columns.get(i), FIELDS, false, i % 2 == 1, true);
        supplementary(item.entry());
    }

    private List<List<String>> metadata(ExportDocument.Entry entry) {
        return DocumentExportContent.metadata(entry, labels, zh);
    }

    private String summary(ExportDocument.Entry entry) throws IOException {
        if (entry.detail().note() == null) return "";
        String original = ExportRenderer.text(entry.detail().note().description());
        if (original.isBlank()) return "";
        String plain =
                original.replaceAll("(?m)^\\s*#{1,6}\\s+", "")
                        .replaceAll("\\[([^\\]]+)\\]\\([^)]*\\)", "$1")
                        .replaceAll("\\*\\*([^*]+)\\*\\*", "$1")
                        .replaceAll("(?<!\\w)_([^_]+)_(?!\\w)", "$1")
                        .replace("`", "")
                        .replaceAll("\\s+", " ")
                        .strip();
        if (plain.isBlank()) return "";
        float available = SUMMARY[1] - 2 * PAD;
        var lines = new ArrayList<>(wrapHanging(plain, FONT, available, 0, true));
        if (lines.size() > 2) {
            lines = new ArrayList<>(lines.subList(0, 2));
            lines.set(1, ellipsis(lines.get(1), FONT, available));
        }
        return String.join("\n", lines);
    }

    private List<String> headers() {
        return DocumentExportContent.headers(labels, zh);
    }

    private List<List<String>> fields(ExportDocument.Entry entry) {
        return DocumentExportContent.fields(entry, labels);
    }

    private float rowHeight(List<String> cells, float[] widths) throws IOException {
        int maximum = 1;
        for (int i = 0; i < cells.size(); i++)
            maximum = Math.max(maximum, wrap(cells.get(i), FONT, cellWidth(widths, i)).size());
        return maximum * LEADING + 2 * PAD;
    }

    private void header() throws IOException {
        tableRow(headers(), FIELDS, true, false, false);
    }

    private void tableRow(
            List<String> values, float[] widths, boolean heading, boolean stripe, boolean field)
            throws IOException {
        var cells = new ArrayList<List<String>>();
        int maximum = 1;
        for (int i = 0; i < values.size(); i++) {
            var lines = wrap(values.get(i), FONT, cellWidth(widths, i));
            cells.add(lines);
            maximum = Math.max(maximum, lines.size());
        }
        float full = maximum * LEADING + 2 * PAD;
        float capacity =
                TOP - BOTTOM - continuationHeight() - (field ? rowHeight(headers(), FIELDS) : 0);
        if (full <= capacity && y - full < BOTTOM) newPage(field);
        for (int start = 0; start < maximum; ) {
            int available = (int) ((y - BOTTOM - 2 * PAD) / LEADING);
            if (available < 1) {
                newPage(field);
                available = (int) ((y - BOTTOM - 2 * PAD) / LEADING);
            }
            int count = Math.min(maximum - start, available);
            // Split only truly oversized rows; retain identity on every continuation segment.
            var visible = new ArrayList<List<String>>();
            for (int c = 0; c < cells.size(); c++) {
                var cell = cells.get(c);
                List<String> lines =
                        start >= cell.size()
                                ? List.of()
                                : cell.subList(start, Math.min(cell.size(), start + count));
                if (field && start > 0 && c < 2) {
                    lines =
                            wrap(
                                    values.get(c) + (c == 1 ? " " + labels.get("continued") : ""),
                                    FONT,
                                    widths[c] - 2 * PAD);
                    if (lines.size() > available) lines = lines.subList(0, available);
                } else if (field && start > 0 && c >= 2 && c < 5 && lines.isEmpty()) {
                    lines = cells.get(c).subList(0, Math.min(cells.get(c).size(), available));
                }
                visible.add(lines);
            }
            int painted = Math.max(count, visible.stream().mapToInt(List::size).max().orElse(1));
            float height = painted * LEADING + 2 * PAD;
            float x = LEFT;
            for (int c = 0; c < widths.length; c++) {
                Color fill =
                        heading
                                ? PALE
                                : (widths == META || widths == SUMMARY) && c % 2 == 0
                                        ? STRIPE
                                        : stripe ? STRIPE : Color.WHITE;
                box(x, y - height, widths[c], height, fill);
                for (int line = 0; line < visible.get(c).size(); line++) {
                    String value = visible.get(c).get(line);
                    float offset =
                            widths == FIELDS && (c == 0 || c == 4)
                                    ? (widths[c] - width(value, FONT)) / 2
                                    : PAD;
                    text(
                            stream,
                            value,
                            x + offset,
                            y - PAD - FONT - line * LEADING,
                            FONT,
                            heading ? BLUE : INK);
                }
                x += widths[c];
            }
            y -= height;
            start += count;
        }
    }

    private void supplementary(ExportDocument.Entry entry) throws IOException {
        for (var column : entry.detail().structure().columns()) {
            var note = entry.detail().columnNotes().get(column.name());
            if (note == null || ExportRenderer.text(note.description()).isBlank()) continue;
            y -= 12;
            paragraph(column.name() + " - " + labels.get("description"), 10, BLUE);
            paragraph(note.description(), FONT, INK);
        }
        for (var picture : entry.pictures()) {
            var image = PDImageXObject.createFromByteArray(doc, picture.bytes(), picture.name());
            float ratio = Math.min(WIDTH / image.getWidth(), 240f / image.getHeight());
            float height = image.getHeight() * ratio;
            var caption = wrap(picture.name(), 8, WIDTH);
            ensure(height + caption.size() * 12 + 20, false);
            y -= 12;
            stream.drawImage(image, LEFT, y - height, image.getWidth() * ratio, height);
            y -= height + 4;
            paragraph(picture.name(), 8, MUTED);
        }
    }

    private void paragraph(String value, float size, Color color) throws IOException {
        for (String line : wrap(value, size, WIDTH)) {
            ensure(size * 1.5f, false);
            text(stream, line, LEFT, y - size, size, color);
            y -= size * 1.5f;
        }
    }

    private float continuationHeight() throws IOException {
        return current == null ? 0 : wrap(continuationTitle(), 10, WIDTH).size() * 14 + 9;
    }

    private String continuationTitle() {
        return current.number()
                + "  "
                + current.entry().detail().summary().objectName()
                + " "
                + labels.get("continued");
    }

    private void newPage(boolean fields) throws IOException {
        close();
        if (doc.getNumberOfPages() >= 1000) throw new IOException("PDF page limit");
        page = new PDPage(PDRectangle.A4);
        doc.addPage(page);
        stream = new PDPageContentStream(doc, page);
        y = TOP;
        if (current != null) {
            for (String line : wrap(continuationTitle(), 10, WIDTH)) {
                text(stream, line, LEFT, y - 10, 10, BLUE);
                y -= 14;
            }
            y -= 9;
        }
        if (fields) header();
    }

    private void ensure(float height, boolean fields) throws IOException {
        if (y - height < BOTTOM) newPage(fields);
    }

    private List<String> wrap(String value, float size, float maximum) throws IOException {
        return wrapHanging(value, size, maximum, 0);
    }

    private float cellWidth(float[] widths, int column) {
        return widths[column] - 2 * (widths == FIELDS && column == 0 ? 3 : PAD);
    }

    private List<String> wrapHanging(String value, float size, float maximum, float hanging)
            throws IOException {
        return wrapHanging(value, size, maximum, hanging, false);
    }

    private List<String> wrapHanging(
            String value, float size, float maximum, float hanging, boolean summaryFlow)
            throws IOException {
        var result = new ArrayList<String>();
        for (String paragraph : ExportRenderer.text(value).replace('\t', ' ').split("\\n", -1)) {
            var line = new StringBuilder();
            float used = 0;
            for (int cp : paragraph.codePoints().toArray()) {
                String token = new String(Character.toChars(cp));
                float next = width(token, size);
                float available = maximum - (result.isEmpty() ? 0 : hanging);
                if (used + next > available && !line.isEmpty()) {
                    int space = Math.max(line.lastIndexOf(" "), line.lastIndexOf("_"));
                    // Summary cells should not move already-fitting Chinese text to the next line.
                    if (space > 0
                            && (!summaryFlow
                                    || line.substring(space + 1)
                                            .codePoints()
                                            .noneMatch(Character::isIdeographic))) {
                        int end = space + 1;
                        result.add(line.substring(0, end).stripTrailing());
                        line.delete(0, end);
                        used = width(line.toString(), size);
                    } else {
                        result.add(line.toString());
                        line.setLength(0);
                        used = 0;
                    }
                    if (cp == ' ' && line.isEmpty()) continue;
                }
                // A hanging continuation can be narrower than the first line.
                if (used + next > maximum - (result.isEmpty() ? 0 : hanging) && !line.isEmpty()) {
                    result.add(line.toString());
                    line.setLength(0);
                    used = 0;
                }
                line.append(token);
                used += next;
            }
            result.add(line.toString());
        }
        return result;
    }

    private String ellipsis(String value, float size, float maximum) throws IOException {
        String result = value.stripTrailing();
        while (!result.isEmpty() && width(result + "…", size) > maximum)
            result = result.substring(0, result.offsetByCodePoints(result.length(), -1));
        return result + "…";
    }

    private float width(String value, float size) throws IOException {
        return font.getStringWidth(value) * size / 1000f;
    }

    private void centered(
            PDPageContentStream out, String value, float baseline, float size, Color color)
            throws IOException {
        text(out, value, LEFT + (WIDTH - width(value, size)) / 2, baseline, size, color);
    }

    private void text(
            PDPageContentStream out, String value, float x, float baseline, float size, Color color)
            throws IOException {
        out.beginText();
        out.setFont(font, size);
        out.setNonStrokingColor(color);
        out.newLineAtOffset(x, baseline);
        out.showText(value);
        out.endText();
    }

    private void box(float x, float bottom, float width, float height, Color fill)
            throws IOException {
        stream.setNonStrokingColor(fill);
        stream.addRect(x, bottom, width, height);
        stream.fill();
        stream.setStrokingColor(BORDER);
        stream.setLineWidth(.4f);
        stream.addRect(x, bottom, width, height);
        stream.stroke();
    }

    private PDPageXYZDestination destination(Position position) {
        var destination = new PDPageXYZDestination();
        destination.setPage(position.page());
        destination.setTop(Math.round(position.top()));
        destination.setLeft(Math.round(LEFT));
        destination.setZoom(0);
        return destination;
    }

    private void link(PDPage source, PDRectangle area, Position position) throws IOException {
        if (position == null) return;
        var link = new PDAnnotationLink();
        link.setRectangle(area);
        var border = new org.apache.pdfbox.cos.COSArray();
        for (int i = 0; i < 3; i++) border.add(org.apache.pdfbox.cos.COSInteger.ZERO);
        link.setBorder(border);
        var action = new PDActionGoTo();
        action.setDestination(destination(position));
        link.setAction(action);
        source.getAnnotations().add(link);
    }

    @Override
    public void close() throws IOException {
        if (stream != null) {
            stream.close();
            stream = null;
        }
    }
}
