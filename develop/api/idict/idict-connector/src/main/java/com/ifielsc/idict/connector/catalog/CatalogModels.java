// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.connector.catalog;

import com.ifielsc.idict.spi.CollectionException;
import com.ifielsc.idict.spi.MetadataSnapshot;
import com.ifielsc.idict.spi.ObjectIdentity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class CatalogModels {
    private CatalogModels() {}

    public static final class ObjectBuilder {
        public final ObjectIdentity identity;
        public String comment, definition;
        public String definitionStatus = "NOT_APPLICABLE";
        public final Map<String, String> properties = new LinkedHashMap<>();
        public final List<MetadataSnapshot.Column> columns = new ArrayList<>();
        public final List<MetadataSnapshot.Constraint> constraints = new ArrayList<>();
        public final List<MetadataSnapshot.Index> indexes = new ArrayList<>();
        public final List<MetadataSnapshot.Parameter> parameters = new ArrayList<>();
        public final List<MetadataSnapshot.Dependency> dependencies = new ArrayList<>();

        public ObjectBuilder(ObjectIdentity identity) {
            this.identity = identity;
        }

        public void definition(String text) {
            if (text == null || text.isBlank())
                throw new CollectionException("SOURCE_PERMISSION_DENIED");
            definition = text;
            definitionStatus = "AVAILABLE";
        }

        public MetadataSnapshot.DbObject build() {
            columns.sort(Comparator.comparing(MetadataSnapshot.Column::ordinal));
            constraints.sort(Comparator.comparing(c -> c.kind() + "\u0000" + c.name()));
            indexes.sort(Comparator.comparing(MetadataSnapshot.Index::name));
            parameters.sort(Comparator.comparing(MetadataSnapshot.Parameter::ordinal));
            dependencies.sort(
                    Comparator.comparing(d -> d.kind() + "\u0000" + d.referencedLocator()));
            return new MetadataSnapshot.DbObject(
                    identity,
                    comment,
                    definition,
                    definitionStatus,
                    Map.copyOf(properties),
                    List.copyOf(columns),
                    List.copyOf(constraints),
                    List.copyOf(indexes),
                    List.copyOf(parameters),
                    List.copyOf(dependencies));
        }
    }

    public static String normalized(String raw) {
        if (raw == null || raw.contains("[]")) return "UNKNOWN";
        String type = raw.toLowerCase(Locale.ROOT).replaceAll("\\(.*", "").trim();
        if (type.equals("year")) return "INTEGER";
        if (type.equals("long")) return "STRING";
        if (type.equals("long raw")) return "BINARY";
        if (type.matches(
                "(tinyint|smallint|mediumint|int|integer|int2|int4|serial|smallserial|bigint|int8|bigserial).*"))
            return "INTEGER";
        if (type.matches("(numeric|decimal|number|money|smallmoney).*")) return "DECIMAL";
        if (type.matches("(float|double precision|real|binary_float|binary_double|double).*"))
            return "FLOAT";
        if (type.equals("boolean") || type.equals("bool") || type.equals("bit")) return "BOOLEAN";
        if (type.contains("char")
                || type.contains("text")
                || type.contains("clob")
                || type.equals("name")) return "STRING";
        if (type.equals("date")) return "DATE";
        if (type.contains("timestamp")
                || type.startsWith("datetime")
                || type.equals("smalldatetime")) return "DATETIME";
        if (type.startsWith("time")) return "TIME";
        if (type.contains("binary")
                || type.contains("blob")
                || type.equals("bytea")
                || type.equals("raw")
                || type.equals("image")
                || type.equals("rowversion")) return "BINARY";
        if (type.equals("json") || type.equals("jsonb")) return "JSON";
        if (type.equals("uuid") || type.equals("uniqueidentifier")) return "UUID";
        return "UNKNOWN";
    }

    public static MetadataSnapshot snapshot(List<ObjectBuilder> objects) {
        return new MetadataSnapshot(
                objects.stream()
                        .map(ObjectBuilder::build)
                        .sorted(
                                Comparator.comparing(
                                        o ->
                                                o.identity().objectType()
                                                        + "\u0000"
                                                        + o.identity().objectName()
                                                        + "\u0000"
                                                        + o.identity().routineSignature()))
                        .toList());
    }
}
