// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.permission;

import com.ifielsc.idict.common.BusinessException;
import com.ifielsc.idict.common.ErrorCode;
import com.ifielsc.idict.common.Validation;
import com.ifielsc.idict.contract.permission.GrantBatchRequest;
import com.ifielsc.idict.contract.permission.GrantBatchResult;
import com.ifielsc.idict.contract.permission.GrantDTO;
import com.ifielsc.idict.contract.permission.GrantRequest;
import com.ifielsc.idict.contract.permission.GrantVersion;
import com.ifielsc.idict.core.audit.AuditService;
import com.ifielsc.idict.core.source.SourceExtension;
import com.ifielsc.idict.core.source.SourceLocks;
import com.ifielsc.idict.core.support.IdAllocator;
import com.ifielsc.idict.core.support.ManagementTransactions;
import com.ifielsc.idict.infra.entity.GrantRow;
import com.ifielsc.idict.infra.mapper.CatalogMapper;
import com.ifielsc.idict.infra.mapper.GrantMapper;
import com.ifielsc.idict.infra.mapper.MetadataMapper;
import com.ifielsc.idict.infra.mapper.RoleMapper;
import com.ifielsc.idict.infra.mapper.SourceMapper;

import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
public class GrantService implements SourceExtension {
    private final GrantMapper mapper;
    private final RoleMapper roles;
    private final SourceMapper sources;
    private final CatalogMapper catalog;
    private final MetadataMapper metadata;
    private final PermissionService permissions;
    private final ManagementTransactions transactions;
    private final SourceLocks locks;
    private final IdAllocator ids;
    private final Clock clock;
    private final AuditService audit;

    public GrantService(
            GrantMapper mapper,
            RoleMapper roles,
            SourceMapper sources,
            CatalogMapper catalog,
            MetadataMapper metadata,
            PermissionService permissions,
            ManagementTransactions transactions,
            SourceLocks locks,
            IdAllocator ids,
            Clock clock,
            AuditService audit) {
        this.mapper = mapper;
        this.roles = roles;
        this.sources = sources;
        this.catalog = catalog;
        this.metadata = metadata;
        this.permissions = permissions;
        this.transactions = transactions;
        this.locks = locks;
        this.ids = ids;
        this.clock = clock;
        this.audit = audit;
    }

    public List<GrantDTO> query(long role, long actor) {
        permissions.require(actor, "USER_MANAGE", null);
        requireRole(role);
        return mapper.forRole(role).stream().map(PermissionService::dto).toList();
    }

    public List<com.ifielsc.idict.contract.permission.PermissionTarget> targets(long actor) {
        permissions.require(actor, "USER_MANAGE", null);
        return transactions.execute(
                () ->
                        catalog.allSources().stream()
                                .map(
                                        s -> {
                                            var objects = metadata.all(s.id());
                                            var schemas = new LinkedHashMap<String, String>();
                                            schemas.put(
                                                    permissions.schemaKey(
                                                            s.dbType().equals("ORACLE")
                                                                    ? null
                                                                    : s.databaseName(),
                                                            s.schemaName()),
                                                    s.schemaName());
                                            objects.forEach(
                                                    o ->
                                                            schemas.put(
                                                                    permissions
                                                                            .target(o)
                                                                            .schemaKey(),
                                                                    o.schemaName()));
                                            return new com.ifielsc.idict.contract.permission
                                                    .PermissionTarget(
                                                    s.id().toString(),
                                                    s.name(),
                                                    schemas.entrySet().stream()
                                                            .map(
                                                                    e ->
                                                                            new com.ifielsc.idict
                                                                                    .contract
                                                                                    .permission
                                                                                    .PermissionTarget
                                                                                    .Schema(
                                                                                    e.getKey(),
                                                                                    e.getValue()))
                                                            .toList(),
                                                    objects.stream()
                                                            .map(
                                                                    o ->
                                                                            new com.ifielsc.idict
                                                                                    .contract
                                                                                    .permission
                                                                                    .PermissionTarget
                                                                                    .Resource(
                                                                                    o.id().toString(),
                                                                                    o.resourceKey(),
                                                                                    o.objectName(),
                                                                                    o.objectType(),
                                                                                    permissions
                                                                                            .target(
                                                                                                    o)
                                                                                            .schemaKey()))
                                                            .toList());
                                        })
                                .toList());
    }

    public GrantDTO getDetail(long role, long id, long actor) {
        permissions.require(actor, "USER_MANAGE", null);
        return PermissionService.dto(require(id, role));
    }

    public com.ifielsc.idict.contract.permission.PermissionPreview preview(
            long actor, long user, String action, Long object, Long source) {
        permissions.require(actor, "USER_MANAGE", null);
        if (object != null) {
            var row = metadata.find(object);
            if (row == null || source != null && !source.equals(row.sourceId()))
                throw new BusinessException(ErrorCode.NOT_FOUND);
            return permissions.preview(user, action, permissions.target(row));
        }
        if (PermissionService.OBJECT_ACTIONS.contains(action))
            throw new BusinessException(ErrorCode.BAD_REQUEST);
        if (source != null && sources.find(source) == null)
            throw new BusinessException(ErrorCode.NOT_FOUND);
        return permissions.preview(user, action, new PermissionService.Target(source, null, null));
    }

    public long create(long role, GrantRequest r, long actor) {
        return save(role, null, r, actor);
    }

    public void update(long role, long id, GrantRequest r, long actor) {
        save(role, id, r, actor);
    }

    /** Atomically adds actions or replaces the complete scope/effect group seen by the caller. */
    public GrantBatchResult saveBatch(
            long role, GrantBatchRequest request, boolean replace, long actor) {
        permissions.require(actor, "SYSTEM_MANAGE", null);
        if (request == null
                || request.actions() == null
                || request.actions().isEmpty()
                || request.actions().size() > PermissionService.SCOPES.size()
                || new HashSet<>(request.actions()).size() != request.actions().size()
                || (!replace && request.originals() != null && !request.originals().isEmpty()))
            throw new BusinessException(ErrorCode.BAD_REQUEST);
        Long source = request.sourceId() == null ? null : Validation.id(request.sourceId());
        if (source == null) throw new BusinessException(ErrorCode.BAD_REQUEST);
        GrantBatchResult result =
                locks.with(
                        source,
                        () ->
                                transactions.execute(
                                        () -> {
                                            permissions.require(actor, "SYSTEM_MANAGE", null);
                                            requireRole(role);
                                            for (String action : request.actions())
                                                validate(
                                                        new GrantRequest(
                                                                action,
                                                                request.effect(),
                                                                request.scopeType(),
                                                                request.sourceId(),
                                                                request.schemaKey(),
                                                                request.resourceKey(),
                                                                null),
                                                        source);
                                            var rows = mapper.forRole(role);
                                            var originals =
                                                    replace
                                                            ? checkedGroup(
                                                                    rows, request.originals())
                                                            : List.<GrantRow>of();
                                            if (replace
                                                    && (originals.stream()
                                                                    .anyMatch(
                                                                            row ->
                                                                                    !PermissionService
                                                                                            .SCOPES
                                                                                            .containsKey(
                                                                                                    row
                                                                                                            .action()))
                                                            || !sameTarget(
                                                                    originals.getFirst(),
                                                                    request,
                                                                    source)))
                                                throw new BusinessException(ErrorCode.BAD_REQUEST);
                                            var originalIds =
                                                    originals.stream()
                                                            .map(GrantRow::id)
                                                            .collect(Collectors.toSet());
                                            var remaining =
                                                    rows.stream()
                                                            .filter(
                                                                    row ->
                                                                            !originalIds.contains(
                                                                                    row.id()))
                                                            .toList();
                                            var added = new ArrayList<String>();
                                            int skipped = 0;
                                            for (String action : request.actions()) {
                                                boolean existing =
                                                        remaining.stream()
                                                                .anyMatch(
                                                                        row ->
                                                                                sameTarget(
                                                                                                row,
                                                                                                request,
                                                                                                source)
                                                                                        && row.effect()
                                                                                                .equals(
                                                                                                        request
                                                                                                                .effect())
                                                                                        && row.action()
                                                                                                .equals(
                                                                                                        action));
                                                if (existing) skipped++;
                                                else added.add(action);
                                            }
                                            // Keep unchanged rows, including their revisions, when
                                            // editing a group.
                                            var retained =
                                                    originals.stream()
                                                            .filter(
                                                                    row ->
                                                                            row.effect()
                                                                                            .equals(
                                                                                                    request
                                                                                                            .effect())
                                                                                    && added
                                                                                            .contains(
                                                                                                    row
                                                                                                            .action()))
                                                            .toList();
                                            var retainedActions = new HashSet<String>();
                                            var retainedIds = new HashSet<Long>();
                                            for (var row : retained)
                                                if (retainedActions.add(row.action()))
                                                    retainedIds.add(row.id());
                                            added.removeAll(retainedActions);
                                            var removed =
                                                    originals.stream()
                                                            .filter(
                                                                    row ->
                                                                            !retainedIds.contains(
                                                                                    row.id()))
                                                            .toList();
                                            if (rows.size() - removed.size() + added.size() > 500)
                                                throw new BusinessException(ErrorCode.BAD_REQUEST);
                                            var now = LocalDateTime.now(clock);
                                            for (var row : removed) mapper.delete(row.id());
                                            for (String action : added)
                                                mapper.insert(
                                                        new GrantRow(
                                                                ids.next("grant"),
                                                                role,
                                                                action,
                                                                request.effect(),
                                                                request.scopeType(),
                                                                source,
                                                                request.schemaKey(),
                                                                request.resourceKey(),
                                                                1L,
                                                                now,
                                                                now));
                                            if (!removed.isEmpty() || !added.isEmpty()) {
                                                mapper.touchRole(role, now);
                                                mapper.touchSource(source);
                                            }
                                            return new GrantBatchResult(
                                                    added.size(), removed.size(), skipped);
                                        }));
        audit.record(actor, replace ? "GRANT_BATCH_UPDATE" : "GRANT_BATCH_CREATE", role);
        return result;
    }

    public void deleteBatch(long role, List<GrantVersion> versions, long actor) {
        permissions.require(actor, "SYSTEM_MANAGE", null);
        if (versions == null
                || versions.isEmpty()
                || versions.size() > 500
                || versions.getFirst() == null) throw new BusinessException(ErrorCode.BAD_REQUEST);
        var prior = require(Validation.id(versions.getFirst().id()), role);
        java.util.function.Supplier<Void> work =
                () ->
                        transactions.execute(
                                () -> {
                                    permissions.require(actor, "SYSTEM_MANAGE", null);
                                    requireRole(role);
                                    var group = checkedGroup(mapper.forRole(role), versions);
                                    for (var row : group) mapper.delete(row.id());
                                    mapper.touchRole(role, LocalDateTime.now(clock));
                                    if (prior.sourceId() != null)
                                        mapper.touchSource(prior.sourceId());
                                    return null;
                                });
        if (prior.sourceId() == null) work.get();
        else locks.with(prior.sourceId(), work);
        audit.record(actor, "GRANT_BATCH_DELETE", role);
    }

    private List<GrantRow> checkedGroup(List<GrantRow> rows, List<GrantVersion> versions) {
        if (versions == null || versions.isEmpty() || versions.size() > 500)
            throw new BusinessException(ErrorCode.BAD_REQUEST);
        var selected = new ArrayList<GrantRow>();
        var seen = new HashSet<Long>();
        for (var version : versions) {
            if (version == null) throw new BusinessException(ErrorCode.BAD_REQUEST);
            long id = Validation.id(version.id());
            if (!seen.add(id)) throw new BusinessException(ErrorCode.BAD_REQUEST);
            var row =
                    rows.stream()
                            .filter(r -> r.id() == id)
                            .findFirst()
                            .orElseThrow(() -> new BusinessException(ErrorCode.CONFLICT));
            if (row.rowRevision() != Validation.id(version.revision()))
                throw new BusinessException(ErrorCode.CONFLICT);
            selected.add(row);
        }
        var first = selected.getFirst();
        var actual = rows.stream().filter(row -> sameGroup(row, first)).toList();
        if (actual.size() != selected.size()
                || selected.stream().anyMatch(row -> !sameGroup(row, first)))
            throw new BusinessException(ErrorCode.CONFLICT);
        return selected;
    }

    private boolean sameGroup(GrantRow a, GrantRow b) {
        return a.effect().equals(b.effect())
                && a.scopeType().equals(b.scopeType())
                && Objects.equals(a.sourceId(), b.sourceId())
                && Objects.equals(a.schemaKey(), b.schemaKey())
                && Objects.equals(a.resourceKey(), b.resourceKey())
                && PermissionService.SCOPES.containsKey(a.action())
                        == PermissionService.SCOPES.containsKey(b.action());
    }

    private boolean sameTarget(GrantRow row, GrantBatchRequest request, Long source) {
        return row.scopeType().equals(request.scopeType())
                && Objects.equals(row.sourceId(), source)
                && Objects.equals(row.schemaKey(), request.schemaKey())
                && Objects.equals(row.resourceKey(), request.resourceKey());
    }

    private long save(long role, Long id, GrantRequest r, long actor) {
        Long source = r.sourceId() == null ? null : Validation.id(r.sourceId());
        // Scope identity is immutable on update; replacement uses explicit delete/create.
        java.util.function.Supplier<Long> work =
                () ->
                        transactions.execute(
                                () -> {
                                    permissions.require(actor, "USER_MANAGE", null);
                                    requireRole(role);
                                    validate(r, source);
                                    if (id == null && mapper.forRole(role).size() >= 500)
                                        throw new BusinessException(ErrorCode.BAD_REQUEST);
                                    GrantRow old = id == null ? null : require(id, role);
                                    if (old != null
                                            && (!Objects.equals(old.sourceId(), source)
                                                    || !old.scopeType().equals(r.scopeType())
                                                    || !Objects.equals(
                                                            old.schemaKey(), r.schemaKey())
                                                    || !Objects.equals(
                                                            old.resourceKey(), r.resourceKey())))
                                        throw new BusinessException(ErrorCode.BAD_REQUEST);
                                    long value = id == null ? ids.next("grant") : id;
                                    var now = LocalDateTime.now(clock);
                                    var row =
                                            new GrantRow(
                                                    value,
                                                    role,
                                                    r.action(),
                                                    r.effect(),
                                                    r.scopeType(),
                                                    source,
                                                    r.schemaKey(),
                                                    r.resourceKey(),
                                                    id == null ? 1L : Validation.id(r.revision()),
                                                    old == null ? now : old.createdAt(),
                                                    now);
                                    if (id == null) mapper.insert(row);
                                    else if (mapper.update(row) != 1)
                                        throw new BusinessException(ErrorCode.CONFLICT);
                                    mapper.touchRole(role, now);
                                    if (source != null) mapper.touchSource(source);
                                    return value;
                                });
        long result = source == null ? work.get() : locks.with(source, work);
        audit.record(actor, id == null ? "GRANT_CREATE" : "GRANT_UPDATE", result);
        return result;
    }

    public void delete(long role, long id, String revision, long actor) {
        var auditContext = audit.capture("GRANT_DELETE", id);
        permissions.require(actor, "USER_MANAGE", null);
        var prior = require(id, role);
        java.util.function.Supplier<Void> work =
                () ->
                        transactions.execute(
                                () -> {
                                    permissions.require(actor, "USER_MANAGE", null);
                                    requireRole(role);
                                    var row = require(id, role);
                                    if (row.rowRevision() != Validation.id(revision))
                                        throw new BusinessException(ErrorCode.CONFLICT);
                                    mapper.delete(id);
                                    mapper.touchRole(role, LocalDateTime.now(clock));
                                    if (row.sourceId() != null) mapper.touchSource(row.sourceId());
                                    return null;
                                });
        if (prior.sourceId() == null) work.get();
        else locks.with(prior.sourceId(), work);
        audit.record(actor, "GRANT_DELETE", id, "OK", null, auditContext);
    }

    private GrantRow require(long id, long role) {
        var row = mapper.find(id);
        if (row == null || row.roleId() != role) throw new BusinessException(ErrorCode.NOT_FOUND);
        return row;
    }

    private void requireRole(long role) {
        var r = roles.selectById(role);
        if (r == null) throw new BusinessException(ErrorCode.NOT_FOUND);
        if (r.systemAdmin()) throw new BusinessException(ErrorCode.BUILTIN_ROLE);
    }

    private void validate(GrantRequest r, Long source) {
        if (r.action() == null
                || r.scopeType() == null
                || r.effect() == null
                || !PermissionService.SCOPES.containsKey(r.action())
                || !PermissionService.SCOPES.get(r.action()).contains(r.scopeType())
                || !List.of("ALLOW", "DENY").contains(r.effect()))
            throw new BusinessException(ErrorCode.BAD_REQUEST);
        if (r.scopeType().equals("GLOBAL")) {
            if (source != null || r.schemaKey() != null || r.resourceKey() != null)
                throw new BusinessException(ErrorCode.BAD_REQUEST);
            return;
        }
        if (source == null || sources.find(source) == null)
            throw new BusinessException(ErrorCode.BAD_REQUEST);
        boolean schema = r.scopeType().equals("SCHEMA"), object = r.scopeType().equals("OBJECT");
        if (schema
                ? r.schemaKey() == null || !r.schemaKey().matches("[a-f0-9]{64}")
                : r.schemaKey() != null) throw new BusinessException(ErrorCode.BAD_REQUEST);
        if (object
                ? r.resourceKey() == null || !r.resourceKey().matches("[a-f0-9]{64}")
                : r.resourceKey() != null) throw new BusinessException(ErrorCode.BAD_REQUEST);
        if (object
                && metadata.all(source).stream()
                        .noneMatch(o -> o.resourceKey().equals(r.resourceKey())))
            throw new BusinessException(ErrorCode.NOT_FOUND);
        if (schema) {
            var s = sources.find(source);
            if (!r.schemaKey()
                            .equals(
                                    permissions.schemaKey(
                                            s.dbType().equals("ORACLE") ? null : s.databaseName(),
                                            s.schemaName()))
                    && metadata.all(source).stream()
                            .noneMatch(
                                    o -> permissions.target(o).schemaKey().equals(r.schemaKey())))
                throw new BusinessException(ErrorCode.BAD_REQUEST);
        }
    }

    @Override
    public Map<String, Long> deletionCounts(long source) {
        return Map.of("grants", mapper.countSource(source));
    }

    @Override
    public void deleteInTransaction(long source) {
        mapper.touchSourceRoles(source);
        mapper.deleteSource(source);
    }
}
