// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.role;

import com.ifielsc.idict.common.BusinessException;
import com.ifielsc.idict.common.ErrorCode;
import com.ifielsc.idict.common.PageResult;
import com.ifielsc.idict.common.Validation;
import com.ifielsc.idict.contract.role.RoleDTO;
import com.ifielsc.idict.contract.role.RoleRequest;
import com.ifielsc.idict.core.audit.AuditService;
import com.ifielsc.idict.core.support.IdAllocator;
import com.ifielsc.idict.core.support.ManagementTransactions;
import com.ifielsc.idict.core.support.ManagementValues;
import com.ifielsc.idict.infra.entity.RoleRow;
import com.ifielsc.idict.infra.mapper.RoleMapper;

import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;

@Service
public class RoleService {
    private final RoleMapper roles;
    private final com.ifielsc.idict.infra.mapper.GrantMapper grants;
    private final IdAllocator ids;
    private final ManagementTransactions transactions;
    private final Clock clock;
    private final AuditService audit;

    public RoleService(
            RoleMapper roles,
            com.ifielsc.idict.infra.mapper.GrantMapper grants,
            IdAllocator ids,
            ManagementTransactions transactions,
            Clock clock,
            AuditService audit) {
        this.roles = roles;
        this.grants = grants;
        this.ids = ids;
        this.transactions = transactions;
        this.clock = clock;
        this.audit = audit;
    }

    public PageResult<RoleDTO> queryPage(int page, int size, String keywords) {
        int offset = ManagementValues.offset(page, size);
        String term = ManagementValues.term(keywords);
        return new PageResult<>(
                roles.selectPage(term, offset, size).stream().map(this::dto).toList(),
                roles.count(term),
                page,
                size);
    }

    public RoleDTO getDetail(long id) {
        return dto(require(id));
    }

    public long create(RoleRequest request, long actor) {
        long id =
                transactions.execute(
                        () -> {
                            validate(request);
                            if (roles.selectByCode(request.code()) != null)
                                throw new BusinessException(ErrorCode.CONFLICT);
                            long value = ids.next("role");
                            LocalDateTime now = LocalDateTime.now(clock);
                            roles.insert(
                                    new RoleRow(
                                            value,
                                            request.code(),
                                            request.name().trim(),
                                            request.enabled(),
                                            false,
                                            1L,
                                            now,
                                            now));
                            return value;
                        });
        audit.record(actor, "ROLE_CREATE", id);
        return id;
    }

    public void update(long id, RoleRequest request, long actor) {
        transactions.execute(
                () -> {
                    RoleRow old = require(id);
                    validate(request);
                    if (old.systemAdmin()) throw new BusinessException(ErrorCode.BUILTIN_ROLE);
                    if (!old.code().equals(request.code()))
                        throw new BusinessException(ErrorCode.BAD_REQUEST);
                    if (roles.update(
                                    new RoleRow(
                                            id,
                                            old.code(),
                                            request.name().trim(),
                                            request.enabled(),
                                            false,
                                            Validation.id(request.revision()),
                                            old.createdAt(),
                                            LocalDateTime.now(clock)))
                            != 1) throw new BusinessException(ErrorCode.CONFLICT);
                    grants.touchRoleSources(id);
                    return null;
                });
        audit.record(actor, "ROLE_UPDATE", id);
    }

    public void delete(long id, long actor) {
        deleteBatch(List.of(id), actor);
    }

    public void deleteBatch(List<Long> targets, long actor) {
        if (targets == null
                || targets.isEmpty()
                || targets.size() > 100
                || new HashSet<>(targets).size() != targets.size())
            throw new BusinessException(ErrorCode.BAD_REQUEST);
        var contexts = new LinkedHashMap<Long, AuditService.Context>();
        transactions.execute(
                () -> {
                    for (long id : targets) {
                        var row = require(id);
                        contexts.put(id, new AuditService.Context("ROLE", null, null, row.name()));
                        if (row.systemAdmin()) throw new BusinessException(ErrorCode.BUILTIN_ROLE);
                        if (roles.countReferences(id) > 0)
                            throw new BusinessException(ErrorCode.CONFLICT);
                    }
                    for (long id : targets) {
                        grants.touchRoleSources(id);
                        grants.deleteRole(id);
                        roles.delete(id);
                    }
                    return null;
                });
        for (long id : targets)
            audit.record(actor, "ROLE_DELETE", id, "OK", null, contexts.get(id));
    }

    private RoleRow require(long id) {
        RoleRow row = roles.selectById(id);
        if (row == null) throw new BusinessException(ErrorCode.NOT_FOUND);
        return row;
    }

    private void validate(RoleRequest request) {
        if (request.code() == null
                || !request.code().matches("[A-Z][A-Z0-9_]{2,63}")
                || request.name() == null
                || request.name().isBlank()
                || request.name().length() > 128
                || request.enabled() == null) throw new BusinessException(ErrorCode.BAD_REQUEST);
    }

    private RoleDTO dto(RoleRow row) {
        return new RoleDTO(
                row.id().toString(),
                row.code(),
                row.name(),
                row.enabled(),
                row.systemAdmin(),
                row.rowRevision().toString(),
                ManagementValues.time(row.createdAt()),
                ManagementValues.time(row.updatedAt()));
    }
}
