// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.catalog;

import com.ifielsc.idict.common.BusinessException;
import com.ifielsc.idict.common.ErrorCode;
import com.ifielsc.idict.common.PageResult;
import com.ifielsc.idict.contract.catalog.CatalogSource;
import com.ifielsc.idict.contract.catalog.ObjectDetail;
import com.ifielsc.idict.contract.catalog.PortalObject;
import com.ifielsc.idict.contract.knowledge.CategoryDTO;
import com.ifielsc.idict.core.support.ManagementTransactions;
import com.ifielsc.idict.core.support.ManagementValues;
import com.ifielsc.idict.infra.entity.AssignmentRow;
import com.ifielsc.idict.infra.entity.CategoryRow;
import com.ifielsc.idict.infra.entity.MetaObjectRow;
import com.ifielsc.idict.infra.mapper.CatalogMapper;
import com.ifielsc.idict.infra.mapper.KnowledgeMapper;
import com.ifielsc.idict.infra.mapper.MetadataMapper;

import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Reader navigation shares the catalog's visibility and effective-comment semantics. */
@Service
public class PortalCatalogService {
    private final CatalogMapper mapper;
    private final CatalogBatch batch;
    private final KnowledgeMapper knowledge;
    private final CatalogService catalog;
    private final ManagementTransactions transactions;
    private final MetadataMapper metadata;

    public PortalCatalogService(
            CatalogMapper mapper,
            CatalogBatch batch,
            KnowledgeMapper knowledge,
            CatalogService catalog,
            ManagementTransactions transactions,
            MetadataMapper metadata) {
        this.mapper = mapper;
        this.batch = batch;
        this.knowledge = knowledge;
        this.catalog = catalog;
        this.transactions = transactions;
        this.metadata = metadata;
    }

    private CatalogMapper.Query query(
            long actor,
            Long source,
            String term,
            Long category,
            boolean other,
            int offset,
            int limit) {
        return new CatalogMapper.Query(
                actor, source, null, term, category, other, offset, limit, true);
    }

    public List<CatalogSource> sources(long actor) {
        return transactions.read(
                () -> {
                    var result = new ArrayList<CatalogSource>();
                    for (var source : catalog.sources(actor)) {
                        long count =
                                mapper.count(
                                        query(
                                                actor,
                                                Long.valueOf(source.id()),
                                                null,
                                                null,
                                                false,
                                                0,
                                                1));
                        if (count > 0)
                            result.add(
                                    new CatalogSource(
                                            source.id(),
                                            source.name(),
                                            source.databaseType(),
                                            source.schemaKey(),
                                            source.enabled(),
                                            count,
                                            source.actions()));
                    }
                    return List.copyOf(result);
                });
    }

    public PageResult<PortalObject> search(
            long actor,
            Long source,
            String keywords,
            String target,
            Long category,
            boolean other,
            int page,
            int size) {
        return search(actor, source, keywords, target, category, other, false, page, size);
    }

    public PageResult<PortalObject> search(
            long actor,
            Long source,
            String keywords,
            String target,
            Long category,
            boolean other,
            boolean includeDescendants,
            int page,
            int size) {
        if (!Set.of("ALL", "OBJECT", "FIELD").contains(target)
                || category != null && (source == null || other))
            throw new BusinessException(ErrorCode.BAD_REQUEST);
        boolean subtree = includeDescendants && category != null;
        var q =
                query(
                        actor,
                        source,
                        ManagementValues.term(keywords),
                        subtree ? null : category,
                        other,
                        ManagementValues.offset(page, size),
                        size);
        return transactions.read(
                () -> {
                    List<MetaObjectRow> rows;
                    long total;
                    if (q.term() == null && !subtree) {
                        rows = mapper.page(q);
                        total = mapper.count(q);
                    } else {
                        String term =
                                q.term() == null ? null : keywords.trim().toLowerCase(Locale.ROOT);
                        Set<Long> scope = subtree ? categoryScope(source, category) : Set.of();
                        // SQL restricts authorized candidates. Parsed labels/remarks and match
                        // scope
                        // must be checked before total and pagination, never on a client-side page.
                        var candidates = mapper.visible(q);
                        var assignments =
                                subtree
                                        ? batch.assignments(candidates)
                                        : Map.<CatalogBatch.Key, AssignmentRow>of();
                        var scoped =
                                candidates.stream()
                                        .filter(
                                                row -> {
                                                    if (!subtree) return true;
                                                    var assignment =
                                                            assignments.get(
                                                                    CatalogBatch.Key.of(row));
                                                    return assignment != null
                                                            && assignment.categoryId() != null
                                                            && scope.contains(
                                                                    assignment.categoryId());
                                                })
                                        .toList();
                        var matches = batch.matches(scoped, term, target);
                        total = matches.size();
                        rows = matches.stream().skip(q.offset()).limit(size).toList();
                    }
                    var assignments = batch.assignments(rows);
                    var pageNotes = batch.objectNotes(rows);
                    Map<Long, String> names = new HashMap<>();
                    mapper.publicSources(actor).forEach(s -> names.put(s.id(), s.name()));
                    Map<Long, Map<Long, CategoryRow>> paths = new HashMap<>();
                    return new PageResult<>(
                            rows.stream()
                                    .map(
                                            row -> {
                                                var assignment =
                                                        assignments.get(CatalogBatch.Key.of(row));
                                                Long id =
                                                        assignment == null
                                                                ? null
                                                                : assignment.categoryId();
                                                var categories =
                                                        paths.computeIfAbsent(
                                                                row.sourceId(), this::categoryMap);
                                                var note = pageNotes.get(CatalogBatch.Key.of(row));
                                                return new PortalObject(
                                                        catalog.summary(row, note),
                                                        names.get(row.sourceId()),
                                                        id == null ? null : id.toString(),
                                                        path(categories, id),
                                                        note == null || note.description() == null
                                                                ? ""
                                                                : note.description());
                                            })
                                    .toList(),
                            total,
                            page,
                            size);
                });
    }

    public List<CategoryDTO> categories(long actor, long source) {
        return transactions.read(
                () -> {
                    var categories = categoryMap(source);
                    Map<Long, Long> counts = new HashMap<>();
                    var visibleRows = mapper.visible(query(actor, source, null, null, false, 0, 1));
                    var assignments = batch.assignments(visibleRows);
                    for (var row : visibleRows) {
                        var assignment = assignments.get(CatalogBatch.Key.of(row));
                        Long id = assignment == null ? null : assignment.categoryId();
                        counts.merge(id, 1L, Long::sum);
                    }
                    Set<Long> visible = new HashSet<>();
                    for (Long id : counts.keySet()) {
                        var visited = new HashSet<Long>();
                        while (id != null && visited.add(id)) {
                            var row = categories.get(id);
                            if (row == null) break;
                            visible.add(id);
                            id = row.parentId();
                        }
                    }
                    var result = new ArrayList<CategoryDTO>();
                    result.add(
                            new CategoryDTO(
                                    null, null, null, 0, null, counts.getOrDefault(null, 0L)));
                    for (var row : categories.values()) {
                        if (visible.contains(row.id()))
                            result.add(
                                    new CategoryDTO(
                                            row.id().toString(),
                                            row.parentId() == null
                                                    ? null
                                                    : row.parentId().toString(),
                                            row.name(),
                                            row.sortOrder(),
                                            row.rowRevision().toString(),
                                            counts.getOrDefault(row.id(), 0L)));
                    }
                    return List.copyOf(result);
                });
    }

    public ObjectDetail detail(long actor, long id) {
        return transactions.read(
                () -> {
                    var detail = catalog.getDetail(actor, id);
                    if (!Set.of("TABLE", "VIEW", "MATERIALIZED_VIEW")
                                    .contains(detail.summary().objectType())
                            || Boolean.FALSE.equals(detail.note().visibleToUsers()))
                        throw new BusinessException(ErrorCode.NOT_FOUND);
                    return detail;
                });
    }

    public ObjectDetail resolve(long actor, long source, String key) {
        if (key == null || !key.matches("[0-9a-f]{64}"))
            throw new BusinessException(ErrorCode.BAD_REQUEST);
        return transactions.read(
                () -> {
                    var row = metadata.findResource(source, key);
                    if (row == null) throw new BusinessException(ErrorCode.NOT_FOUND);
                    // The same visibility, resource authorization and field redaction as ID
                    // navigation.
                    return detail(actor, row.id());
                });
    }

    private Map<Long, CategoryRow> categoryMap(long source) {
        Map<Long, CategoryRow> result = new LinkedHashMap<>();
        knowledge.categories(source).forEach(c -> result.put(c.id(), c));
        return result;
    }

    private Set<Long> categoryScope(long source, long selected) {
        var categories = categoryMap(source);
        if (!categories.containsKey(selected)) return Set.of();
        Map<Long, List<Long>> children = new HashMap<>();
        for (var category : categories.values()) {
            if (category.parentId() != null)
                children.computeIfAbsent(category.parentId(), ignored -> new ArrayList<>())
                        .add(category.id());
        }
        Set<Long> result = new HashSet<>();
        List<Long> pending = new ArrayList<>();
        pending.add(selected);
        for (int i = 0; i < pending.size(); i++) {
            Long id = pending.get(i);
            if (result.add(id)) pending.addAll(children.getOrDefault(id, List.of()));
        }
        return result;
    }

    private List<String> path(Map<Long, CategoryRow> categories, Long id) {
        var result = new ArrayList<String>();
        var visited = new HashSet<Long>();
        while (id != null && visited.add(id)) {
            var row = categories.get(id);
            if (row == null) break;
            result.add(row.name());
            id = row.parentId();
        }
        Collections.reverse(result);
        return List.copyOf(result);
    }
}
