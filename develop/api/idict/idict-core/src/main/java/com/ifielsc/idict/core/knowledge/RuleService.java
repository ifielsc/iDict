// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.knowledge;

import com.ifielsc.idict.common.BusinessException;
import com.ifielsc.idict.common.ErrorCode;
import com.ifielsc.idict.common.Validation;
import com.ifielsc.idict.contract.knowledge.RuleCondition;
import com.ifielsc.idict.contract.knowledge.RuleDTO;
import com.ifielsc.idict.contract.knowledge.RulePreview;
import com.ifielsc.idict.contract.knowledge.RuleRequest;
import com.ifielsc.idict.core.audit.AuditService;
import com.ifielsc.idict.core.catalog.MetadataCodec;
import com.ifielsc.idict.core.permission.PermissionService;
import com.ifielsc.idict.core.source.SourceLocks;
import com.ifielsc.idict.core.support.IdAllocator;
import com.ifielsc.idict.core.support.ManagementTransactions;
import com.ifielsc.idict.infra.entity.AssignmentRow;
import com.ifielsc.idict.infra.entity.MetaObjectRow;
import com.ifielsc.idict.infra.entity.RuleRow;
import com.ifielsc.idict.infra.mapper.CatalogMapper;
import com.ifielsc.idict.infra.mapper.KnowledgeMapper;
import com.ifielsc.idict.infra.mapper.MetadataMapper;
import com.ifielsc.idict.infra.mapper.SourceMapper;

import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

@Service
public class RuleService {
    private final KnowledgeMapper mapper;
    private final MetadataMapper metadata;
    private final CatalogMapper catalog;
    private final SourceMapper sources;
    private final CategoryService categories;
    private final NoteService notes;
    private final MetadataCodec codec;
    private final PermissionService permissions;
    private final SourceLocks locks;
    private final ManagementTransactions transactions;
    private final IdAllocator ids;
    private final Clock clock;
    private final AuditService audit;

    public RuleService(
            KnowledgeMapper mapper,
            MetadataMapper metadata,
            CatalogMapper catalog,
            SourceMapper sources,
            CategoryService categories,
            NoteService notes,
            MetadataCodec codec,
            PermissionService permissions,
            SourceLocks locks,
            ManagementTransactions transactions,
            IdAllocator ids,
            Clock clock,
            AuditService audit) {
        this.mapper = mapper;
        this.metadata = metadata;
        this.catalog = catalog;
        this.sources = sources;
        this.categories = categories;
        this.notes = notes;
        this.codec = codec;
        this.permissions = permissions;
        this.locks = locks;
        this.transactions = transactions;
        this.ids = ids;
        this.clock = clock;
        this.audit = audit;
    }

    public List<RuleDTO> query(long actor, long source) {
        permissions.require(actor, "RULE_MANAGE", source);
        return mapper.rules(source).stream().map(this::dto).toList();
    }

    public RuleDTO getDetail(long actor, long source, long id) {
        permissions.require(actor, "RULE_MANAGE", source);
        return dto(require(source, id));
    }

    public long create(long actor, long source, RuleRequest r) {
        return save(actor, source, null, r);
    }

    public void update(long actor, long source, long id, RuleRequest r) {
        save(actor, source, id, r);
    }

    private long save(long actor, long source, Long id, RuleRequest r) {
        long result =
                locks.with(
                        source,
                        () ->
                                transactions.execute(
                                        () -> {
                                            permissions.require(actor, "RULE_MANAGE", source);
                                            if (r.name() == null || r.name().isBlank())
                                                throw new BusinessException(
                                                        ErrorCode.RULE_NAME_REQUIRED);
                                            if (r.name().length() > 128)
                                                throw new BusinessException(
                                                        ErrorCode.RULE_NAME_INVALID);
                                            if (r.categoryId() == null || r.categoryId().isBlank())
                                                throw new BusinessException(
                                                        ErrorCode.RULE_CATEGORY_REQUIRED);
                                            if (r.priority() == null
                                                    || r.priority() < 0
                                                    || r.priority() > 1000000
                                                    || r.enabled() == null)
                                                throw new BusinessException(
                                                        ErrorCode.RULE_SETTINGS_INVALID);
                                            categories.require(
                                                    source, Validation.id(r.categoryId()));
                                            validate(r.condition(), 0, new int[] {0});
                                            if (id == null && mapper.rules(source).size() >= 200)
                                                throw new BusinessException(
                                                        ErrorCode.RULE_LIMIT_EXCEEDED);
                                            var old = id == null ? null : require(source, id);
                                            if (old != null)
                                                NoteService.revision(
                                                        old.rowRevision(), r.revision());
                                            var now = LocalDateTime.now(clock);
                                            long value = id == null ? ids.next("rule") : id;
                                            var row =
                                                    new RuleRow(
                                                            value,
                                                            source,
                                                            "CATEGORY",
                                                            r.name().trim(),
                                                            r.priority(),
                                                            r.enabled(),
                                                            codec.write(r.condition()),
                                                            Validation.id(r.categoryId()),
                                                            old == null ? 1L : old.rowRevision(),
                                                            old == null ? now : old.createdAt(),
                                                            now);
                                            if (old == null) mapper.insertRule(row);
                                            else if (mapper.updateRule(row) != 1)
                                                throw new BusinessException(ErrorCode.CONFLICT);
                                            mapper.touch(source);
                                            return value;
                                        }));
        audit.record(actor, id == null ? "RULE_CREATE" : "RULE_UPDATE", result);
        return result;
    }

    public void delete(long actor, long source, long id, String revision) {
        var auditContext = audit.capture("RULE_DELETE", id);
        locks.with(
                source,
                () ->
                        transactions.execute(
                                () -> {
                                    permissions.require(actor, "RULE_MANAGE", source);
                                    NoteService.revision(
                                            require(source, id).rowRevision(), revision);
                                    mapper.deleteRule(id);
                                    mapper.touch(source);
                                    return null;
                                }));
        audit.record(actor, "RULE_DELETE", id, "OK", null, auditContext);
    }

    public RulePreview preview(long actor, long source) {
        return transactions.execute(() -> plan(actor, source));
    }

    private RulePreview plan(long actor, long source) {
        permissions.require(actor, "RULE_MANAGE", source);
        var src = sources.find(source);
        if (src == null) throw new BusinessException(ErrorCode.NOT_FOUND);
        var rules = mapper.rules(source).stream().filter(RuleRow::enabled).toList();
        List<RulePreview.Match> matches = new ArrayList<>();
        for (var object :
                catalog.visible(
                        new CatalogMapper.Query(actor, source, null, null, null, false, 0, 1))) {
            if (!Set.of("TABLE", "VIEW").contains(object.objectType())) continue;
            var old = mapper.assignment(source, object.resourceKey());
            if (old != null && old.assignmentOrigin().equals("MANUAL")) {
                matches.add(
                        new RulePreview.Match(
                                object.id().toString(),
                                object.objectName(),
                                old.categoryId() == null ? null : old.categoryId().toString(),
                                "MANUAL",
                                null,
                                old.categoryId() == null ? null : old.categoryId().toString()));
                continue;
            }
            var rule =
                    rules.stream()
                            .filter(
                                    r ->
                                            matches(
                                                    codec.read(
                                                            r.conditionJson(), RuleCondition.class),
                                                    object))
                            .findFirst()
                            .orElse(null);
            matches.add(
                    new RulePreview.Match(
                            object.id().toString(),
                            object.objectName(),
                            rule == null ? null : rule.categoryId().toString(),
                            "RULE",
                            rule == null ? null : rule.id().toString(),
                            old == null || old.categoryId() == null
                                    ? null
                                    : old.categoryId().toString()));
        }
        return new RulePreview(src.contentRevision().toString(), matches);
    }

    public RulePreview apply(long actor, long source, String revision) {
        var result =
                locks.with(
                        source,
                        () ->
                                transactions.execute(
                                        () -> {
                                            permissions.require(actor, "CATEGORY_MANAGE", source);
                                            var plan = plan(actor, source);
                                            if (Validation.id(revision)
                                                    != Validation.id(plan.revision()))
                                                throw new BusinessException(ErrorCode.CONFLICT);
                                            for (var match : plan.matches()) {
                                                if (match.origin().equals("MANUAL")) continue;
                                                var object =
                                                        metadata.find(
                                                                Validation.id(match.objectId()));
                                                var old =
                                                        mapper.assignment(
                                                                source, object.resourceKey());
                                                Long category =
                                                        match.categoryId() == null
                                                                ? null
                                                                : Validation.id(match.categoryId());
                                                if (category == null) {
                                                    if (old != null)
                                                        mapper.deleteAssignment(
                                                                source, object.resourceKey());
                                                    continue;
                                                }
                                                if (old != null
                                                        && Objects.equals(
                                                                old.categoryId(), category))
                                                    continue;
                                                var row =
                                                        new AssignmentRow(
                                                                old == null
                                                                        ? ids.next(
                                                                                "object_category")
                                                                        : old.id(),
                                                                source,
                                                                object.resourceKey(),
                                                                category,
                                                                "RULE",
                                                                old == null
                                                                        ? 1L
                                                                        : old.rowRevision(),
                                                                LocalDateTime.now(clock));
                                                if (old == null) mapper.insertAssignment(row);
                                                else mapper.updateAssignment(row);
                                            }
                                            mapper.touch(source);
                                            return plan;
                                        }));
        audit.record(actor, "RULE_APPLY", source);
        return result;
    }

    public void validate(RuleCondition c, int depth, int[] nodes) {
        if (c == null || depth > 8 || ++nodes[0] > 64)
            throw new BusinessException(ErrorCode.RULE_INVALID);
        int forms =
                (c.all() != null ? 1 : 0)
                        + (c.any() != null ? 1 : 0)
                        + (c.not() != null ? 1 : 0)
                        + (c.field() != null ? 1 : 0);
        if (forms != 1) throw new BusinessException(ErrorCode.RULE_INVALID);
        if (c.field() != null) {
            if (!Set.of("NAME", "SCHEMA", "TYPE", "COMMENT", "COLUMN_NAME", "COLUMN_COMMENT")
                            .contains(c.field())
                    || c.operator() == null
                    || !Set.of("EQUALS", "CONTAINS", "STARTS_WITH", "ENDS_WITH")
                            .contains(c.operator())
                    || c.value() == null
                    || c.value().isBlank()
                    || c.value().length() > 128)
                throw new BusinessException(ErrorCode.RULE_INVALID);
        } else {
            if (c.operator() != null || c.value() != null)
                throw new BusinessException(ErrorCode.RULE_INVALID);
            if (c.not() != null) validate(c.not(), depth + 1, nodes);
            else {
                var children = c.all() != null ? c.all() : c.any();
                if (children.isEmpty() || children.size() > 32)
                    throw new BusinessException(ErrorCode.RULE_INVALID);
                for (var child : children) validate(child, depth + 1, nodes);
            }
        }
    }

    public boolean matches(RuleCondition c, MetaObjectRow o) {
        if (c.all() != null) return c.all().stream().allMatch(x -> matches(x, o));
        if (c.any() != null) return c.any().stream().anyMatch(x -> matches(x, o));
        if (c.not() != null) return !matches(c.not(), o);
        return switch (c.field()) {
            case "NAME" -> text(c, o.objectName());
            case "SCHEMA" -> text(c, o.schemaName());
            case "TYPE" -> text(c, o.objectType());
            case "COMMENT" ->
                    text(
                            c,
                            notes.effective(
                                    mapper.note(o.sourceId(), o.resourceKey(), null),
                                    o.sourceComment()));
            case "COLUMN_NAME" ->
                    metadata.columns(o.id()).stream().anyMatch(col -> text(c, col.name()));
            case "COLUMN_COMMENT" ->
                    metadata.columns(o.id()).stream()
                            .anyMatch(
                                    col ->
                                            text(
                                                    c,
                                                    notes.effective(
                                                            mapper.note(
                                                                    o.sourceId(),
                                                                    o.resourceKey(),
                                                                    codec.columnKey(
                                                                            o.resourceKey(),
                                                                            col.name())),
                                                            col.comment())));
            default -> false;
        };
    }

    private boolean text(RuleCondition c, String value) {
        if (value == null) return false;
        String v = value.toLowerCase(Locale.ROOT), term = c.value().toLowerCase(Locale.ROOT);
        return switch (c.operator()) {
            case "EQUALS" -> v.equals(term);
            case "CONTAINS" -> v.contains(term);
            case "STARTS_WITH" -> v.startsWith(term);
            case "ENDS_WITH" -> v.endsWith(term);
            default -> false;
        };
    }

    private RuleRow require(long source, long id) {
        var r = mapper.rule(id);
        if (r == null || r.sourceId() != source) throw new BusinessException(ErrorCode.NOT_FOUND);
        return r;
    }

    private RuleDTO dto(RuleRow r) {
        return new RuleDTO(
                r.id().toString(),
                r.name(),
                r.priority(),
                r.enabled(),
                codec.read(r.conditionJson(), RuleCondition.class),
                r.categoryId().toString(),
                r.rowRevision().toString());
    }
}
