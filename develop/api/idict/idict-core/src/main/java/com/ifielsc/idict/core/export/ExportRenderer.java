// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.export;

import com.ifielsc.idict.contract.export.ExportRequest;
import com.ifielsc.idict.core.catalog.MetadataCodec;
import com.ifielsc.idict.spi.DatabaseType;
import com.ifielsc.idict.spi.DdlExporter;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class ExportRenderer {
    public record Result(byte[] bytes, String status) {}

    enum TableKind {
        FIELDS,
        METADATA,
        SAMPLES
    }

    record Block(
            int level,
            String text,
            List<List<String>> rows,
            ExportDocument.Picture picture,
            TableKind kind) {
        Block(int level, String text, List<List<String>> rows, ExportDocument.Picture picture) {
            this(level, text, rows, picture, null);
        }
    }

    private final DdlExporter ddl;
    private final MetadataCodec codec;

    public ExportRenderer(DdlExporter ddl, MetadataCodec codec) {
        this.ddl = ddl;
        this.codec = codec;
    }

    public Result render(ExportDocument document, ExportRequest request) throws Exception {
        if (request.format().equals("DDL")) return ddl(document, request);
        var labels = new ExportLabels(document.locale());
        if (request.format().equals("PDF"))
            return new Result(PdfExport.render(document, labels), "SUCCESS");
        byte[] bytes =
                switch (request.format()) {
                    case "XLSX" -> ExcelExport.render(document, labels);
                    case "DOCX" -> WordExport.render(document, labels);
                    default -> throw new IllegalArgumentException();
                };
        return new Result(bytes, "SUCCESS");
    }

    private Result ddl(ExportDocument d, ExportRequest r) {
        var inputs =
                d.entries().stream()
                        .map(e -> new DdlExporter.Input(e.key(), e.sourceType(), e.raw()))
                        .toList();
        var names =
                d.entries().stream()
                        .collect(
                                java.util.stream.Collectors.toMap(
                                        ExportDocument.Entry::key,
                                        e -> e.detail().summary().objectName()));
        return DdlSql.render(
                prepareDdl(inputs, r),
                names,
                d.entries().getFirst().source(),
                d.entries().getFirst().sourceType(),
                r,
                d.generatedAt());
    }

    public List<DdlExporter.Output> prepareDdl(
            List<DdlExporter.Input> inputs, ExportRequest request) {
        return ddl.export(
                inputs.stream()
                        .map(
                                i ->
                                        new DdlExporter.Input(
                                                i.key(),
                                                i.sourceType(),
                                                i.object(),
                                                request.oracleCharacterMode()))
                        .toList(),
                request.targetType() == null ? null : DatabaseType.valueOf(request.targetType()),
                request.targetSchema(),
                request.ddlMode().equals("NATIVE"));
    }

    static String text(String s) {
        return s == null
                ? ""
                : s.replaceAll("!\\[[^\\]\\r\\n]*\\]\\(attachment:[0-9]+\\)", "")
                        .replaceAll("[\\p{Cntrl}&&[^\\n\\t]]", "");
    }

    static List<List<String>> columns(ExportDocument.Entry e, ExportLabels l) {
        var rows = new ArrayList<List<String>>();
        rows.add(
                List.of(
                        l.get("fieldName"),
                        l.get("fieldLabel"),
                        l.get("type"),
                        l.get("nullable"),
                        l.get("fieldRemark")));
        for (var c : e.detail().structure().columns()) {
            var note = e.detail().columnNotes().get(c.name());
            rows.add(
                    List.of(
                            c.name(),
                            text(note == null ? c.comment() : note.fieldLabel()),
                            c.displayType(),
                            c.nullable() == null ? "" : l.get(c.nullable() ? "yes" : "no"),
                            text(note == null ? "" : note.fieldRemark())));
        }
        return rows;
    }

    static List<Block> blocks(ExportDocument d, ExportLabels l) {
        var blocks = new ArrayList<Block>();
        String previous = "";
        for (var e : d.entries()) {
            String category =
                    e.source()
                            + " / "
                            + (e.category().isEmpty()
                                    ? l.get("uncategorized")
                                    : String.join(" / ", e.category()));
            if (!previous.equals(category)) {
                blocks.add(new Block(1, category, null, null));
                previous = category;
            }
            var detail = e.detail();
            blocks.add(new Block(2, objectTitle(e), null, null));
            blocks.add(new Block(0, null, metadata(e, l), null, TableKind.METADATA));
            blocks.add(new Block(3, l.get("fields"), null, null));
            blocks.add(new Block(0, null, columns(e, l), null, TableKind.FIELDS));
            paragraph(blocks, l.get("description"), detail.note().description());
            for (var c : detail.structure().columns()) {
                var note = detail.columnNotes().get(c.name());
                if (note != null)
                    paragraph(blocks, c.name() + " " + l.get("description"), note.description());
            }
            if (!detail.structure().constraints().isEmpty()) {
                blocks.add(new Block(3, l.get("constraints"), null, null));
                for (var c : detail.structure().constraints())
                    paragraph(
                            blocks,
                            l.get(c.kind()),
                            String.join(
                                    ", ", c.columns().stream().map(v -> v.columnName()).toList()));
            }
            if (!e.pictures().isEmpty()) {
                blocks.add(new Block(3, l.get("images"), null, null));
                for (var picture : e.pictures())
                    blocks.add(new Block(0, picture.name(), null, picture));
            }
            if (e.sample() == null) blocks.add(new Block(0, l.get("omitted"), null, null));
            else {
                blocks.add(new Block(3, l.get("samples"), null, null));
                blocks.add(new Block(0, l.get(e.sample().status()), null, null));
                if (e.sample().result() != null) {
                    var result = e.sample().result();
                    // Vertical records retain readable widths even for very wide samples.
                    var rows = new ArrayList<List<String>>();
                    rows.add(
                            List.of(
                                    l.get("ordinal"),
                                    l.get("name"),
                                    l.get("type"),
                                    l.get("samples")));
                    for (int i = 0; i < result.rows().size(); i++)
                        for (int j = 0; j < result.columns().size(); j++) {
                            var cell = result.rows().get(i).get(j);
                            rows.add(
                                    List.of(
                                            Integer.toString(i + 1),
                                            result.columns().get(j).name(),
                                            cell.type(),
                                            cell.value() == null ? "NULL" : cell.value()));
                        }
                    if (rows.size() > 10001)
                        throw new IllegalArgumentException("Sample export limit");
                    blocks.add(new Block(0, null, rows, null, TableKind.SAMPLES));
                    if (result.truncated())
                        blocks.add(new Block(0, l.get("truncated"), null, null));
                }
            }
        }
        return List.copyOf(blocks);
    }

    private static void paragraph(List<Block> blocks, String label, String value) {
        if (value != null && !text(value).isBlank())
            blocks.add(new Block(0, label + ": " + text(value), null, null));
    }

    static List<List<String>> metadata(ExportDocument.Entry e, ExportLabels l) {
        var detail = e.detail();
        var primary =
                detail.structure().constraints().stream()
                        .filter(c -> "PRIMARY_KEY".equals(c.kind()))
                        .map(
                                c ->
                                        String.join(
                                                ", ",
                                                c.columns().stream()
                                                        .map(v -> v.columnName())
                                                        .toList()))
                        .collect(java.util.stream.Collectors.joining("; "));
        var unique = new java.util.LinkedHashSet<String>();
        detail.structure().constraints().stream()
                .filter(c -> "UNIQUE".equals(c.kind()))
                .forEach(
                        c ->
                                unique.add(
                                        String.join(
                                                ", ",
                                                c.columns().stream()
                                                        .map(v -> v.columnName())
                                                        .toList())));
        detail.structure().indexes().stream()
                .filter(i -> Boolean.TRUE.equals(i.uniqueFlag()))
                .forEach(
                        i ->
                                unique.add(
                                        String.join(
                                                ", ",
                                                i.columns().stream()
                                                        .filter(
                                                                c ->
                                                                        !Boolean.TRUE.equals(
                                                                                c.includedFlag()))
                                                        .map(
                                                                c ->
                                                                        c.columnName() == null
                                                                                ? text(
                                                                                        c
                                                                                                .expression())
                                                                                : c.columnName())
                                                        .toList())));
        return List.of(
                List.of(
                        l.get("object"),
                        text(detail.summary().objectName()),
                        l.get("objectLabel"),
                        text(detail.note().effectiveComment())),
                List.of(
                        l.get("source"),
                        text(e.source()),
                        "Schema",
                        text(detail.summary().schema())),
                List.of(
                        l.get("PRIMARY_KEY"),
                        primary,
                        l.get("uniqueIndex"),
                        String.join("; ", unique)),
                List.of(
                        l.get("updated"),
                        text(detail.note().businessUpdatedAt()),
                        l.get("frequency"),
                        text(detail.note().updateFrequency())));
    }

    static String scope(ExportDocument d) {
        String scope =
                d.entries().stream()
                        .map(ExportDocument.Entry::source)
                        .distinct()
                        .collect(java.util.stream.Collectors.joining(" / "));
        return shortened(scope, 160);
    }

    static String objectTitle(ExportDocument.Entry e) {
        return text(e.detail().summary().objectName())
                + "  "
                + shortened(text(e.detail().note().effectiveComment()).replace('\n', ' '), 120);
    }

    private static String shortened(String value, int count) {
        return value.codePointCount(0, value.length()) > count
                ? value.substring(0, value.offsetByCodePoints(0, count)) + "..."
                : value;
    }
}
