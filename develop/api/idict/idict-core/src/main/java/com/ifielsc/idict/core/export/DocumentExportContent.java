// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.export;

import com.ifielsc.idict.contract.catalog.ObjectDetail;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.stream.Collectors;

final class DocumentExportContent {
    private DocumentExportContent() {}

    static List<List<String>> metadata(
            ExportDocument.Entry entry, ExportLabels labels, boolean zh) {
        var detail = entry.detail();
        var note = detail.note();
        var primary =
                detail.structure().constraints().stream()
                        .filter(c -> "PRIMARY_KEY".equals(c.kind()))
                        .toList();
        var primarySets =
                primary.stream()
                        .map(
                                c ->
                                        c.columns().stream()
                                                .map(ObjectDetail.ConstraintColumn::columnName)
                                                .sorted()
                                                .collect(Collectors.joining("\u0000")))
                        .toList();
        String keys =
                primary.stream()
                        .map(
                                c ->
                                        c.columns().stream()
                                                .sorted(
                                                        Comparator.comparing(
                                                                ObjectDetail.ConstraintColumn
                                                                        ::ordinal))
                                                .map(ObjectDetail.ConstraintColumn::columnName)
                                                .collect(Collectors.joining(",")))
                        .collect(Collectors.joining(";"));
        var unique = new LinkedHashMap<String, String>();
        for (var constraint : detail.structure().constraints())
            if ("UNIQUE".equals(constraint.kind())) {
                var names =
                        constraint.columns().stream()
                                .sorted(
                                        Comparator.comparing(
                                                ObjectDetail.ConstraintColumn::ordinal))
                                .map(ObjectDetail.ConstraintColumn::columnName)
                                .toList();
                String signature = names.stream().sorted().collect(Collectors.joining("\u0000"));
                if (!primarySets.contains(signature))
                    unique.putIfAbsent(signature, String.join(",", names));
            }
        for (var index : detail.structure().indexes())
            if (Boolean.TRUE.equals(index.uniqueFlag())) {
                var names =
                        index.columns().stream()
                                .filter(c -> !Boolean.TRUE.equals(c.includedFlag()))
                                .sorted(Comparator.comparing(ObjectDetail.IndexColumn::ordinal))
                                .map(
                                        c ->
                                                c.columnName() == null
                                                        ? ExportRenderer.text(c.expression())
                                                        : c.columnName())
                                .toList();
                String signature = names.stream().sorted().collect(Collectors.joining("\u0000"));
                if (!primarySets.contains(signature))
                    unique.putIfAbsent(signature, String.join(",", names));
            }
        return List.of(
                List.of(
                        zh ? "表名" : "Name",
                        detail.summary().objectName(),
                        zh ? "中文名" : "Chinese name",
                        PdfExportPlan.label(entry)),
                List.of(
                        labels.get("PRIMARY_KEY"),
                        keys,
                        zh ? "唯一索引" : "Unique indexes",
                        String.join(";", unique.values())),
                List.of(
                        labels.get("updated"),
                        note == null ? "" : ExportRenderer.text(note.businessUpdatedAt()),
                        labels.get("frequency"),
                        note == null ? "" : ExportRenderer.text(note.updateFrequency())));
    }

    static List<String> headers(ExportLabels labels, boolean zh) {
        return List.of(
                labels.get("ordinal"),
                zh ? "字段名" : "Field name",
                zh ? "中文名" : "Chinese name",
                labels.get("type"),
                labels.get("nullable"),
                labels.get("fieldRemark"));
    }

    static List<List<String>> fields(ExportDocument.Entry entry, ExportLabels labels) {
        var rows = new ArrayList<List<String>>();
        int ordinal = 0;
        for (var column :
                entry.detail().structure().columns().stream()
                        .sorted(Comparator.comparing(ObjectDetail.Column::ordinal))
                        .toList()) {
            var note = entry.detail().columnNotes().get(column.name());
            rows.add(
                    List.of(
                            Integer.toString(++ordinal),
                            column.name(),
                            ExportRenderer.text(
                                    note == null ? column.comment() : note.fieldLabel()),
                            PdfExportPlan.value(column.displayType()),
                            column.nullable() == null
                                    ? ""
                                    : labels.get(column.nullable() ? "yes" : "no"),
                            ExportRenderer.text(note == null ? "" : note.fieldRemark())));
        }
        return rows;
    }
}
