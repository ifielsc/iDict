// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.knowledge;

import com.ifielsc.idict.common.BusinessException;
import com.ifielsc.idict.common.ErrorCode;
import com.ifielsc.idict.common.Validation;
import com.ifielsc.idict.contract.knowledge.AssignmentRequest;
import com.ifielsc.idict.contract.knowledge.CategoryDTO;
import com.ifielsc.idict.contract.knowledge.CategoryRequest;
import com.ifielsc.idict.core.audit.AuditService;
import com.ifielsc.idict.core.catalog.CatalogBatch;
import com.ifielsc.idict.core.catalog.CatalogService;
import com.ifielsc.idict.core.permission.PermissionService;
import com.ifielsc.idict.core.source.SourceLocks;
import com.ifielsc.idict.core.support.IdAllocator;
import com.ifielsc.idict.core.support.ManagementTransactions;
import com.ifielsc.idict.core.support.ManagementValues;
import com.ifielsc.idict.infra.entity.AssignmentRow;
import com.ifielsc.idict.infra.entity.CategoryRow;
import com.ifielsc.idict.infra.mapper.CatalogMapper;
import com.ifielsc.idict.infra.mapper.KnowledgeMapper;
import com.ifielsc.idict.infra.mapper.SourceMapper;

import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Service
public class CategoryService {
    private final KnowledgeMapper mapper;
    private final CatalogService catalog;
    private final CatalogBatch batch;
    private final SourceMapper sources;
    private final PermissionService permissions;
    private final SourceLocks locks;
    private final ManagementTransactions transactions;
    private final IdAllocator ids;
    private final Clock clock;
    private final AuditService audit;

    public CategoryService(
            KnowledgeMapper mapper,
            CatalogService catalog,
            CatalogBatch batch,
            SourceMapper sources,
            PermissionService permissions,
            SourceLocks locks,
            ManagementTransactions transactions,
            IdAllocator ids,
            Clock clock,
            AuditService audit) {
        this.mapper = mapper;
        this.catalog = catalog;
        this.batch = batch;
        this.sources = sources;
        this.permissions = permissions;
        this.locks = locks;
        this.transactions = transactions;
        this.ids = ids;
        this.clock = clock;
        this.audit = audit;
    }

    public List<CategoryDTO> query(long actor, long source, boolean manage, String keywords) {
        return transactions.read(
                () -> {
                    if (manage
                            && !permissions.allowed(
                                    actor,
                                    "RULE_MANAGE",
                                    new PermissionService.Target(source, null, null)))
                        permissions.require(actor, "CATEGORY_MANAGE", source);
                    var categories = mapper.categories(source);
                    Map<Long, Long> counts = new HashMap<>();
                    var visibleObjects =
                            catalog.visibleMatches(
                                    new CatalogMapper.Query(
                                            actor,
                                            source,
                                            null,
                                            ManagementValues.term(keywords),
                                            null,
                                            false,
                                            0,
                                            1),
                                    keywords);
                    var assignments = batch.assignments(visibleObjects);
                    for (var object : visibleObjects) {
                        if (!Set.of("TABLE", "VIEW").contains(object.objectType())) continue;
                        var assignment = assignments.get(CatalogBatch.Key.of(object));
                        counts.merge(
                                assignment == null ? null : assignment.categoryId(), 1L, Long::sum);
                    }
                    Set<Long> visible = new HashSet<>(counts.keySet());
                    Map<Long, CategoryRow> byId = new HashMap<>();
                    categories.forEach(c -> byId.put(c.id(), c));
                    for (Long id :
                            List.copyOf(visible.stream().filter(Objects::nonNull).toList())) {
                        for (var c = byId.get(id);
                                c != null && c.parentId() != null;
                                c = byId.get(c.parentId())) visible.add(c.parentId());
                    }
                    var result = new ArrayList<CategoryDTO>();
                    // Virtual unclassified is represented by a null ID and localized by the client.
                    result.add(
                            new CategoryDTO(
                                    null, null, null, 0, null, counts.getOrDefault(null, 0L)));
                    for (var c : categories)
                        if (manage || visible.contains(c.id()))
                            result.add(
                                    new CategoryDTO(
                                            c.id().toString(),
                                            c.parentId() == null ? null : c.parentId().toString(),
                                            c.name(),
                                            c.sortOrder(),
                                            c.rowRevision().toString(),
                                            counts.getOrDefault(c.id(), 0L)));
                    return result;
                });
    }

    public CategoryDTO getDetail(long actor, long source, long id) {
        return query(actor, source, true, null).stream()
                .filter(c -> Long.toString(id).equals(c.id()))
                .findFirst()
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
    }

    public long create(long actor, long source, CategoryRequest r) {
        return save(actor, source, null, r);
    }

    public void update(long actor, long source, long id, CategoryRequest r) {
        save(actor, source, id, r);
    }

    private long save(long actor, long source, Long id, CategoryRequest r) {
        long result =
                locks.with(
                        source,
                        () ->
                                transactions.execute(
                                        () -> {
                                            permissions.require(actor, "CATEGORY_MANAGE", source);
                                            source(source);
                                            if (r.name() == null
                                                    || r.name().isBlank()
                                                    || r.name().length() > 128
                                                    || r.sortOrder() == null
                                                    || r.sortOrder() < 0
                                                    || r.sortOrder() > 1000000)
                                                throw new BusinessException(
                                                        ErrorCode.CATEGORY_INVALID);
                                            Long parent =
                                                    r.parentId() == null
                                                            ? null
                                                            : Validation.id(r.parentId());
                                            var rows = mapper.categories(source);
                                            if (id == null && rows.size() >= 1000)
                                                throw new BusinessException(
                                                        ErrorCode.CATEGORY_INVALID);
                                            var old = id == null ? null : require(source, id);
                                            if (old != null)
                                                NoteService.revision(
                                                        old.rowRevision(), r.revision());
                                            if (parent != null) require(source, parent);
                                            if (rows.stream()
                                                    .anyMatch(
                                                            c ->
                                                                    !c.id().equals(id)
                                                                            && Objects.equals(
                                                                                    c.parentId(),
                                                                                    parent)
                                                                            && c.name()
                                                                                    .equals(
                                                                                            r.name()
                                                                                                    .trim())))
                                                throw new BusinessException(ErrorCode.CONFLICT);
                                            long value = id == null ? ids.next("category") : id;
                                            Map<Long, Long> parents = new HashMap<>();
                                            rows.forEach(c -> parents.put(c.id(), c.parentId()));
                                            parents.put(value, parent);
                                            for (Long node : parents.keySet()) {
                                                Set<Long> seen = new HashSet<>();
                                                for (Long current = node;
                                                        current != null;
                                                        current = parents.get(current))
                                                    if (!seen.add(current) || seen.size() > 4)
                                                        throw new BusinessException(
                                                                ErrorCode.CATEGORY_INVALID);
                                            }
                                            var now = LocalDateTime.now(clock);
                                            var row =
                                                    new CategoryRow(
                                                            value,
                                                            source,
                                                            parent,
                                                            r.name().trim(),
                                                            r.sortOrder(),
                                                            old == null ? 1L : old.rowRevision(),
                                                            old == null ? now : old.createdAt(),
                                                            now);
                                            if (old == null) mapper.insertCategory(row);
                                            else if (mapper.updateCategory(row) != 1)
                                                throw new BusinessException(ErrorCode.CONFLICT);
                                            mapper.touch(source);
                                            return value;
                                        }));
        audit.record(actor, id == null ? "CATEGORY_CREATE" : "CATEGORY_UPDATE", result);
        return result;
    }

    public void delete(long actor, long source, long id, String revision) {
        var auditContext = audit.capture("CATEGORY_DELETE", id);
        locks.with(
                source,
                () ->
                        transactions.execute(
                                () -> {
                                    permissions.require(actor, "CATEGORY_MANAGE", source);
                                    NoteService.revision(
                                            require(source, id).rowRevision(), revision);
                                    if (mapper.categoryReferences(id) > 0)
                                        throw new BusinessException(ErrorCode.CONFLICT);
                                    mapper.deleteCategory(id);
                                    mapper.touch(source);
                                    return null;
                                }));
        audit.record(actor, "CATEGORY_DELETE", id, "OK", null, auditContext);
    }

    public void assign(long actor, long objectId, AssignmentRequest r) {
        var initial = permissions.object(actor, objectId, "RESOURCE_READ");
        locks.with(
                initial.sourceId(),
                () ->
                        transactions.execute(
                                () -> {
                                    var object =
                                            permissions.object(actor, objectId, "RESOURCE_READ");
                                    NoteService.table(object);
                                    permissions.require(
                                            actor, "CATEGORY_MANAGE", object.sourceId());
                                    if (r.origin() == null
                                            || !List.of("MANUAL", "RULE").contains(r.origin())
                                            || r.origin().equals("RULE") && r.categoryId() != null)
                                        throw new BusinessException(ErrorCode.BAD_REQUEST);
                                    Long category =
                                            r.categoryId() == null
                                                    ? null
                                                    : Validation.id(r.categoryId());
                                    if (category != null) require(object.sourceId(), category);
                                    var old =
                                            mapper.assignment(
                                                    object.sourceId(), object.resourceKey());
                                    NoteService.revision(
                                            old == null ? null : old.rowRevision(), r.revision());
                                    if (r.origin().equals("RULE"))
                                        mapper.deleteAssignment(
                                                object.sourceId(), object.resourceKey());
                                    else {
                                        var row =
                                                new AssignmentRow(
                                                        old == null
                                                                ? ids.next("object_category")
                                                                : old.id(),
                                                        object.sourceId(),
                                                        object.resourceKey(),
                                                        category,
                                                        "MANUAL",
                                                        old == null ? 1L : old.rowRevision(),
                                                        LocalDateTime.now(clock));
                                        if (old == null) mapper.insertAssignment(row);
                                        else mapper.updateAssignment(row);
                                    }
                                    mapper.touch(object.sourceId());
                                    return null;
                                }));
        audit.record(actor, "CATEGORY_ASSIGN", objectId);
    }

    public CategoryRow require(long source, long id) {
        var c = mapper.category(id);
        if (c == null || c.sourceId() != source)
            throw new BusinessException(ErrorCode.CATEGORY_INVALID);
        return c;
    }

    private void source(long source) {
        if (sources.find(source) == null) throw new BusinessException(ErrorCode.NOT_FOUND);
    }
}
