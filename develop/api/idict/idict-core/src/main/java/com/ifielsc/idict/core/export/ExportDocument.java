// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.export;

import com.ifielsc.idict.contract.catalog.ObjectDetail;
import com.ifielsc.idict.contract.sample.SampleDTO;
import com.ifielsc.idict.spi.DatabaseType;
import com.ifielsc.idict.spi.MetadataSnapshot;

import java.util.List;
import java.util.Map;

public record ExportDocument(
        String locale,
        String generatedAt,
        List<Entry> entries,
        Map<String, List<Category>> pdfCategories) {
    public ExportDocument(String locale, String generatedAt, List<Entry> entries) {
        this(locale, generatedAt, entries, Map.of());
    }

    public record Category(long id, String name, int sortOrder) {}

    public record Picture(String name, String mime, byte[] bytes) {}

    public record Entry(
            String key,
            String source,
            DatabaseType sourceType,
            List<String> category,
            ObjectDetail detail,
            MetadataSnapshot.DbObject raw,
            List<Picture> pictures,
            SampleDTO sample) {}
}
