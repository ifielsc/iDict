// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.contract.catalog;

import java.util.List;
import java.util.Map;

public record ObjectDetail(
        ObjectSummary summary,
        Definition structure,
        com.ifielsc.idict.contract.knowledge.NoteDTO note,
        Map<String, com.ifielsc.idict.contract.knowledge.NoteDTO> columnNotes,
        List<com.ifielsc.idict.contract.knowledge.AttachmentDTO> attachments,
        com.ifielsc.idict.contract.knowledge.AssignmentDTO category,
        List<String> actions) {
    public ObjectDetail(ObjectSummary summary, Definition structure) {
        this(summary, structure, null, Map.of(), List.of(), null, List.of());
    }

    public record Locator(
            String catalog,
            String schema,
            String objectType,
            String objectName,
            String routineSignature) {}

    public record Definition(
            Locator identity,
            String comment,
            String definition,
            String definitionStatus,
            Map<String, String> properties,
            List<Column> columns,
            List<Constraint> constraints,
            List<Index> indexes,
            List<Parameter> parameters,
            List<Dependency> dependencies) {}

    public record Column(
            String name,
            Integer ordinal,
            String rawType,
            String normalizedType,
            Long length,
            Integer precision,
            Integer scale,
            Boolean nullable,
            String defaultExpr,
            String identityExpr,
            String comment,
            Map<String, String> properties,
            String displayType) {
        public Column {
            if (displayType == null) displayType = rawType;
        }

        public Column(
                String name,
                Integer ordinal,
                String rawType,
                String normalizedType,
                Long length,
                Integer precision,
                Integer scale,
                Boolean nullable,
                String defaultExpr,
                String identityExpr,
                String comment,
                Map<String, String> properties) {
            this(
                    name,
                    ordinal,
                    rawType,
                    normalizedType,
                    length,
                    precision,
                    scale,
                    nullable,
                    defaultExpr,
                    identityExpr,
                    comment,
                    properties,
                    rawType);
        }
    }

    public record Constraint(
            String name,
            String kind,
            String expression,
            Locator reference,
            String updateRule,
            String deleteRule,
            List<ConstraintColumn> columns) {}

    public record ConstraintColumn(
            Integer ordinal, String columnName, String referencedColumnName) {}

    public record Index(
            String name,
            Boolean uniqueFlag,
            String method,
            String predicate,
            Map<String, String> properties,
            List<IndexColumn> columns) {}

    public record IndexColumn(
            Integer ordinal,
            String columnName,
            String expression,
            String direction,
            Boolean includedFlag) {}

    public record Parameter(
            Integer ordinal, String name, String mode, String rawType, String defaultExpr) {}

    public record Dependency(String referencedLocator, String kind) {}
}
