// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.export;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** One authorized object sequence drives PDF contents, body headings and bookmarks. */
final class PdfExportPlan {
    record Item(String number, int depth, String title, ExportDocument.Entry entry) {}

    record Contents(String number, int depth, String title, String objectKey, boolean category) {}

    private static final class Category {
        final String name;
        final long id;
        final int order;
        final Map<String, Category> children = new LinkedHashMap<>();
        final List<ExportDocument.Entry> entries = new ArrayList<>();

        Category(String name, long id, int order) {
            this.name = name;
            this.id = id;
            this.order = order;
        }
    }

    final List<Item> items = new ArrayList<>();
    final List<Contents> contents = new ArrayList<>();
    private final Map<String, Integer> names = new HashMap<>();
    private final boolean zh;

    PdfExportPlan(ExportDocument document) {
        zh = "zh-CN".equals(document.locale());
        var root = new Category("", 0, 0);
        var other = new Category(zh ? "其它" : "Other", Long.MAX_VALUE, Integer.MAX_VALUE);
        for (var entry : document.entries()) {
            names.merge(entry.detail().summary().objectName(), 1, Integer::sum);
            var path = document.pdfCategories().get(entry.key());
            Category parent = root;
            if (path != null && !path.isEmpty()) {
                for (var node : path)
                    parent =
                            parent.children.computeIfAbsent(
                                    "id:" + node.id(),
                                    ignored ->
                                            new Category(node.name(), node.id(), node.sortOrder()));
            } else if (!entry.category().isEmpty()) {
                for (String name : entry.category())
                    parent =
                            parent.children.computeIfAbsent(
                                    "name:" + name, ignored -> new Category(name, 0, 0));
            } else parent = other;
            parent.entries.add(entry);
        }
        if (root.children.isEmpty()) root.entries.addAll(other.entries);
        else if (!other.entries.isEmpty()) root.children.put("other", other);
        append(root, "", 0);
        // A single object needs neither category headings nor a category-shaped number.
        if (items.size() == 1) {
            var item = items.getFirst();
            items.set(0, new Item("1", 0, item.title(), item.entry()));
            contents.clear();
            contents.add(new Contents("1", 0, item.title(), item.entry().key(), false));
        }
    }

    private String append(Category category, String prefix, int depth) {
        String first = null;
        int ordinal = 0;
        var entries =
                category.entries.stream()
                        .sorted(
                                (a, b) -> {
                                    var x = a.detail().summary();
                                    var y = b.detail().summary();
                                    int result = natural(x.objectName(), y.objectName());
                                    if (result == 0)
                                        result = x.objectName().compareTo(y.objectName());
                                    if (result == 0)
                                        result = value(x.schema()).compareTo(value(y.schema()));
                                    if (result == 0)
                                        result = x.objectType().compareTo(y.objectType());
                                    if (result == 0) result = natural(x.id(), y.id());
                                    return result == 0 ? a.key().compareTo(b.key()) : result;
                                })
                        .toList();
        for (var entry : entries) {
            String number = prefix + (++ordinal);
            String title = title(entry);
            items.add(new Item(number, depth, title, entry));
            contents.add(new Contents(number, depth, title, entry.key(), false));
            if (first == null) first = entry.key();
        }
        for (var child :
                category.children.values().stream()
                        .sorted(
                                Comparator.comparingInt((Category c) -> c.order)
                                        .thenComparingLong(c -> c.id)
                                        .thenComparing(c -> c.name))
                        .toList()) {
            String number = prefix + (++ordinal);
            int position = contents.size();
            contents.add(null);
            String key = append(child, number + ".", depth + 1);
            contents.set(position, new Contents(number, depth, child.name, key, true));
            if (first == null) first = key;
        }
        return first;
    }

    private String title(ExportDocument.Entry entry) {
        var summary = entry.detail().summary();
        String name = summary.objectName();
        if (names.getOrDefault(name, 0) > 1 && !value(summary.schema()).isBlank())
            name = summary.schema() + "." + name;
        String label = label(entry).replaceAll("\\s+", " ").strip();
        // Full labels remain in metadata, while identifiers are never shortened.
        if (label.codePointCount(0, label.length()) > 120)
            label = label.substring(0, label.offsetByCodePoints(0, 120)) + "…";
        return name + (label.isBlank() ? "" : zh ? "（" + label + "）" : " (" + label + ")");
    }

    static String label(ExportDocument.Entry entry) {
        String label =
                entry.detail().note() == null
                        ? ""
                        : ExportRenderer.text(entry.detail().note().effectiveComment());
        String type = entry.detail().summary().objectType();
        if (("VIEW".equals(type) || "MATERIALIZED_VIEW".equals(type))
                && label.strip().matches("(?i)(VIEW|MATERIALIZED[ _]VIEW|视图|物化视图)")) return "";
        return label;
    }

    static String value(String value) {
        return value == null ? "" : value;
    }

    static int natural(String left, String right) {
        String a = value(left).toLowerCase(Locale.ROOT), b = value(right).toLowerCase(Locale.ROOT);
        int x = 0, y = 0;
        while (x < a.length() && y < b.length()) {
            char ac = a.charAt(x), bc = b.charAt(y);
            if (ac >= '0' && ac <= '9' && bc >= '0' && bc <= '9') {
                int endA = x, endB = y;
                while (endA < a.length() && a.charAt(endA) >= '0' && a.charAt(endA) <= '9') endA++;
                while (endB < b.length() && b.charAt(endB) >= '0' && b.charAt(endB) <= '9') endB++;
                String na = a.substring(x, endA).replaceFirst("^0+(?!$)", "");
                String nb = b.substring(y, endB).replaceFirst("^0+(?!$)", "");
                int comparison = Integer.compare(na.length(), nb.length());
                if (comparison == 0) comparison = na.compareTo(nb);
                if (comparison != 0) return comparison;
                x = endA;
                y = endB;
            } else {
                if (ac != bc) return Character.compare(ac, bc);
                x++;
                y++;
            }
        }
        return Integer.compare(a.length() - x, b.length() - y);
    }
}
