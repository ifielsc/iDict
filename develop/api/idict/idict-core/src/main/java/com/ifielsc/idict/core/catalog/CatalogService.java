// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.catalog;

import com.ifielsc.idict.common.BusinessException;
import com.ifielsc.idict.common.ErrorCode;
import com.ifielsc.idict.common.PageResult;
import com.ifielsc.idict.contract.catalog.CatalogSource;
import com.ifielsc.idict.contract.catalog.ObjectDetail;
import com.ifielsc.idict.contract.catalog.ObjectKindCount;
import com.ifielsc.idict.contract.catalog.ObjectSummary;
import com.ifielsc.idict.contract.knowledge.AssignmentDTO;
import com.ifielsc.idict.contract.knowledge.AttachmentDTO;
import com.ifielsc.idict.contract.knowledge.NoteDTO;
import com.ifielsc.idict.core.knowledge.NoteService;
import com.ifielsc.idict.core.permission.PermissionService;
import com.ifielsc.idict.core.support.ManagementTransactions;
import com.ifielsc.idict.core.support.ManagementValues;
import com.ifielsc.idict.infra.entity.MetaObjectRow;
import com.ifielsc.idict.infra.entity.NoteRow;
import com.ifielsc.idict.infra.mapper.CatalogMapper;
import com.ifielsc.idict.infra.mapper.KnowledgeMapper;
import com.ifielsc.idict.infra.mapper.SourceMapper;
import com.ifielsc.idict.spi.ColumnTypeFormatter;
import com.ifielsc.idict.spi.DatabaseType;

import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class CatalogService {
    private static final List<String> OBJECT_KINDS =
            List.of(
                    "TABLE",
                    "VIEW",
                    "MATERIALIZED_VIEW",
                    "SEQUENCE",
                    "FUNCTION",
                    "PROCEDURE",
                    "TRIGGER",
                    "PACKAGE",
                    "PACKAGE_BODY",
                    "TYPE");
    private final CatalogMapper mapper;
    private final CatalogBatch batch;
    private final MetadataStore store;
    private final MetadataCodec codec;
    private final KnowledgeMapper knowledge;
    private final NoteService notes;
    private final PermissionService permissions;
    private final ManagementTransactions transactions;
    private final SourceMapper sources;
    private final ColumnTypeFormatter typeFormatter;

    public CatalogService(
            CatalogMapper mapper,
            CatalogBatch batch,
            MetadataStore store,
            MetadataCodec codec,
            KnowledgeMapper knowledge,
            NoteService notes,
            PermissionService permissions,
            ManagementTransactions transactions,
            SourceMapper sources,
            ColumnTypeFormatter typeFormatter) {
        this.mapper = mapper;
        this.batch = batch;
        this.store = store;
        this.codec = codec;
        this.knowledge = knowledge;
        this.notes = notes;
        this.permissions = permissions;
        this.transactions = transactions;
        this.sources = sources;
        this.typeFormatter = typeFormatter;
    }

    public PageResult<ObjectSummary> queryPage(
            long actor,
            Long source,
            String kind,
            String keywords,
            Long category,
            boolean uncategorized,
            int page,
            int size) {
        return queryPage(actor, source, kind, keywords, category, uncategorized, page, size, false);
    }

    public PageResult<ObjectSummary> queryPage(
            long actor,
            Long source,
            String kind,
            String keywords,
            Long category,
            boolean uncategorized,
            int page,
            int size,
            boolean includeDescendants) {
        if (kind != null
                && !Set.of(
                                "TABLE",
                                "VIEW",
                                "TRIGGER",
                                "FUNCTION",
                                "PROCEDURE",
                                "MATERIALIZED_VIEW",
                                "SEQUENCE",
                                "PACKAGE",
                                "PACKAGE_BODY",
                                "TYPE")
                        .contains(kind)) throw new BusinessException(ErrorCode.BAD_REQUEST);
        var q =
                new CatalogMapper.Query(
                        actor,
                        source,
                        kind,
                        ManagementValues.term(keywords),
                        category,
                        uncategorized,
                        ManagementValues.offset(page, size),
                        size,
                        false,
                        includeDescendants);
        return transactions.read(
                () -> {
                    if (q.term() != null) {
                        // SQL narrows authorized candidates. Central parsing removes matches that
                        // span a split boundary; filtering must happen before count and pagination.
                        var matched = visibleMatches(q, keywords);
                        var pageRows = matched.stream().skip(q.offset()).limit(size).toList();
                        var pageNotes = batch.objectNotes(pageRows);
                        return new PageResult<>(
                                pageRows.stream()
                                        .map(
                                                row ->
                                                        summary(
                                                                row,
                                                                pageNotes.get(
                                                                        CatalogBatch.Key.of(row))))
                                        .toList(),
                                matched.size(),
                                page,
                                size);
                    }
                    var rows = mapper.page(q);
                    var pageNotes = batch.objectNotes(rows);
                    return new PageResult<>(
                            rows.stream()
                                    .map(
                                            row ->
                                                    summary(
                                                            row,
                                                            pageNotes.get(
                                                                    CatalogBatch.Key.of(row))))
                                    .toList(),
                            mapper.count(q),
                            page,
                            size);
                });
    }

    public List<MetaObjectRow> visibleMatches(CatalogMapper.Query query, String keywords) {
        return batch.matches(mapper.visible(query), keywords, "ALL");
    }

    public List<ObjectKindCount> kindCounts(
            long actor, Long source, String keywords, Long category, boolean uncategorized) {
        return kindCounts(actor, source, keywords, category, uncategorized, false);
    }

    public List<ObjectKindCount> kindCounts(
            long actor,
            Long source,
            String keywords,
            Long category,
            boolean uncategorized,
            boolean includeDescendants) {
        var q =
                new CatalogMapper.Query(
                        actor,
                        source,
                        null,
                        ManagementValues.term(keywords),
                        category,
                        uncategorized,
                        0,
                        1,
                        false,
                        includeDescendants);
        return transactions.read(
                () -> {
                    List<ObjectKindCount> counts;
                    if (q.term() == null) {
                        counts =
                                mapper.countByKind(q).stream()
                                        .map(
                                                row ->
                                                        new ObjectKindCount(
                                                                row.objectType(),
                                                                row.objectCount()))
                                        .toList();
                    } else {
                        // Keep exact field-label/remark matching identical to search, before
                        // aggregation.
                        Map<String, Long> grouped = new LinkedHashMap<>();
                        for (var row : visibleMatches(q, keywords))
                            grouped.merge(row.objectType(), 1L, Long::sum);
                        counts =
                                grouped.entrySet().stream()
                                        .map(
                                                entry ->
                                                        new ObjectKindCount(
                                                                entry.getKey(), entry.getValue()))
                                        .toList();
                    }
                    return counts.stream()
                            .sorted(
                                    Comparator.comparingInt(
                                            c -> OBJECT_KINDS.indexOf(c.objectType())))
                            .toList();
                });
    }

    public List<CatalogSource> sources(long actor) {
        return transactions.read(
                () ->
                        mapper.publicSources(actor).stream()
                                .map(
                                        s ->
                                                new CatalogSource(
                                                        s.id().toString(),
                                                        s.name(),
                                                        s.dbType(),
                                                        permissions.schemaKey(
                                                                s.dbType().equals("ORACLE")
                                                                        ? null
                                                                        : s.databaseName(),
                                                                s.schemaName()),
                                                        s.enabled(),
                                                        mapper.count(
                                                                new CatalogMapper.Query(
                                                                        actor, s.id(), null, null,
                                                                        null, false, 0, 1)),
                                                        sourceActions(actor, s.id())))
                                .toList());
    }

    private List<String> sourceActions(long actor, long source) {
        var actions = new ArrayList<String>();
        for (String action : List.of("SYSTEM_MANAGE"))
            if (permissions.allowed(
                    actor, action, new PermissionService.Target(source, null, null)))
                actions.add(action);
        if (mapper.queryableCount(actor, source) > 0) actions.add("QUERY_EXECUTE");
        for (String action : List.of("DOCUMENT_EXPORT", "DDL_EXPORT"))
            if (mapper.exportableCount(actor, source, action) > 0) actions.add(action);
        return List.copyOf(actions);
    }

    ObjectSummary summary(MetaObjectRow row) {
        return summary(row, knowledge.note(row.sourceId(), row.resourceKey(), null));
    }

    ObjectSummary summary(MetaObjectRow row, NoteRow note) {
        return new ObjectSummary(
                row.id().toString(),
                row.sourceId().toString(),
                row.resourceKey(),
                row.catalogName(),
                row.schemaName(),
                row.objectType(),
                row.objectName(),
                row.routineSignature(),
                row.sourceComment(),
                row.definitionStatus(),
                ManagementValues.time(row.updatedAt()),
                notes.effective(note, row.sourceComment()));
    }

    public ObjectDetail getDetail(long actor, long id) {
        return transactions.read(
                () -> {
                    var row = permissions.object(actor, id, "RESOURCE_READ");
                    var snapshot = store.structure(row);
                    var sourceType = DatabaseType.valueOf(sources.find(row.sourceId()).dbType());
                    var displayTypes = new LinkedHashMap<String, String>();
                    snapshot.columns()
                            .forEach(
                                    c ->
                                            displayTypes.put(
                                                    c.name(), typeFormatter.format(sourceType, c)));
                    var raw = codec.read(codec.write(snapshot), ObjectDetail.Definition.class);
                    boolean ddl = permissions.allowed(actor, "DDL_EXPORT", permissions.target(row));
                    // Expressions and dependency locators may contain names outside the authorized
                    // object.
                    // They accompany DDL permission; ordinary structure remains safe and useful.
                    var columns =
                            raw.columns().stream()
                                    .map(
                                            c ->
                                                    new ObjectDetail.Column(
                                                            c.name(),
                                                            c.ordinal(),
                                                            c.rawType(),
                                                            c.normalizedType(),
                                                            c.length(),
                                                            c.precision(),
                                                            c.scale(),
                                                            c.nullable(),
                                                            ddl ? c.defaultExpr() : null,
                                                            ddl ? c.identityExpr() : null,
                                                            c.comment(),
                                                            ddl ? c.properties() : Map.of(),
                                                            displayTypes.get(c.name())))
                                    .toList();
                    var constraints =
                            raw.constraints().stream()
                                    .filter(c -> ddl || !"FOREIGN_KEY".equals(c.kind()))
                                    .map(
                                            c ->
                                                    new ObjectDetail.Constraint(
                                                            c.name(),
                                                            c.kind(),
                                                            ddl ? c.expression() : null,
                                                            ddl ? c.reference() : null,
                                                            c.updateRule(),
                                                            c.deleteRule(),
                                                            c.columns()))
                                    .toList();
                    var indexes = ddl ? raw.indexes() : List.<ObjectDetail.Index>of();
                    var structure =
                            new ObjectDetail.Definition(
                                    raw.identity(),
                                    raw.comment(),
                                    ddl ? raw.definition() : null,
                                    raw.definitionStatus(),
                                    ddl ? raw.properties() : Map.of(),
                                    columns,
                                    constraints,
                                    indexes,
                                    ddl ? raw.parameters() : List.of(),
                                    ddl ? raw.dependencies() : List.of());
                    Map<String, String> rawComments = new LinkedHashMap<>();
                    for (var column : raw.columns())
                        rawComments.put(
                                codec.columnKey(row.resourceKey(), column.name()),
                                column.comment());
                    var savedNotes = notes.columns(row, rawComments);
                    Map<String, NoteDTO> columnNotes = new LinkedHashMap<>();
                    for (var column : raw.columns())
                        columnNotes.put(
                                column.name(),
                                savedNotes.get(codec.columnKey(row.resourceKey(), column.name())));
                    var assignment = knowledge.assignment(row.sourceId(), row.resourceKey());
                    return new ObjectDetail(
                            summary(row),
                            structure,
                            notes.dto(row, null, row.sourceComment()),
                            columnNotes,
                            knowledge.attachments(row.sourceId(), row.resourceKey()).stream()
                                    .map(
                                            a ->
                                                    new AttachmentDTO(
                                                            a.id().toString(),
                                                            a.mimeType(),
                                                            a.sizeBytes(),
                                                            a.originalName(),
                                                            ManagementValues.time(a.createdAt())))
                                    .toList(),
                            new AssignmentDTO(
                                    assignment == null || assignment.categoryId() == null
                                            ? null
                                            : assignment.categoryId().toString(),
                                    assignment == null ? "RULE" : assignment.assignmentOrigin(),
                                    assignment == null
                                            ? null
                                            : assignment.rowRevision().toString()),
                            java.util.stream.Stream.concat(
                                            PermissionService.OBJECT_ACTIONS.stream(),
                                            java.util.stream.Stream.of("SYSTEM_MANAGE"))
                                    .sorted()
                                    .filter(
                                            a ->
                                                    permissions.allowed(
                                                            actor, a, permissions.target(row)))
                                    .toList());
                });
    }
}
