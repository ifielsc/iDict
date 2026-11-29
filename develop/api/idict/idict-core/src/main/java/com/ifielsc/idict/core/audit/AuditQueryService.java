// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.audit;

import com.ifielsc.idict.common.BusinessException;
import com.ifielsc.idict.common.ErrorCode;
import com.ifielsc.idict.common.PageResult;
import com.ifielsc.idict.contract.audit.AuditDTO;
import com.ifielsc.idict.core.permission.PermissionService;
import com.ifielsc.idict.core.support.ManagementTransactions;
import com.ifielsc.idict.core.support.ManagementValues;
import com.ifielsc.idict.infra.entity.AuditRow;
import com.ifielsc.idict.infra.mapper.AuditMapper;

import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;

@Service
public class AuditQueryService {
    private final AuditMapper mapper;
    private final PermissionService permissions;
    private final ManagementTransactions transactions;

    public AuditQueryService(
            AuditMapper mapper,
            PermissionService permissions,
            ManagementTransactions transactions) {
        this.mapper = mapper;
        this.permissions = permissions;
        this.transactions = transactions;
    }

    public PageResult<AuditDTO> queryPage(
            long actor,
            int page,
            int size,
            String from,
            String until,
            String operator,
            String action,
            String result,
            Long source,
            String target) {
        return queryPage(
                actor, page, size, from, until, operator, action, result, source, target, null,
                null);
    }

    public PageResult<AuditDTO> queryPage(
            long actor,
            int page,
            int size,
            String from,
            String until,
            String operator,
            String action,
            String result,
            Long source,
            String target,
            String actionGroup,
            String resultGroup) {
        int offset = ManagementValues.offset(page, size);
        var start = time(from);
        var end = time(until);
        if (start != null && end != null && start.isAfter(end) || source != null && source < 1)
            throw new BusinessException(ErrorCode.BAD_REQUEST);
        var filter =
                new AuditMapper.Filter(
                        start,
                        end == null ? null : end.plusSeconds(1),
                        ManagementValues.term(operator),
                        code(action),
                        code(result),
                        source,
                        ManagementValues.term(target),
                        AuditGroups.actions(actionGroup),
                        "OTHER".equals(actionGroup),
                        AuditGroups.results(resultGroup),
                        "OTHER".equals(resultGroup));
        return transactions.execute(
                () -> {
                    permissions.require(actor, "SYSTEM_MANAGE", null);
                    return new PageResult<>(
                            mapper.page(filter, offset, size).stream().map(this::dto).toList(),
                            mapper.count(filter),
                            page,
                            size);
                });
    }

    public AuditDTO getDetail(long actor, long id) {
        permissions.require(actor, "SYSTEM_MANAGE", null);
        var row = mapper.find(id);
        if (row == null) throw new BusinessException(ErrorCode.NOT_FOUND);
        return dto(row);
    }

    private static LocalDateTime time(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            if (value.length() != 19) throw new IllegalArgumentException();
            return LocalDateTime.parse(
                    value,
                    DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss")
                            .withResolverStyle(ResolverStyle.STRICT));
        } catch (RuntimeException e) {
            throw new BusinessException(ErrorCode.BAD_REQUEST);
        }
    }

    private static String code(String value) {
        if (value == null || value.isBlank()) return null;
        if (!value.matches("[A-Z][A-Z0-9_]{0,63}"))
            throw new BusinessException(ErrorCode.BAD_REQUEST);
        return value;
    }

    private static String id(Long value) {
        return value == null ? null : value.toString();
    }

    private AuditDTO dto(AuditRow row) {
        return new AuditDTO(
                id(row.id()),
                id(row.actorId()),
                row.actorName(),
                row.action(),
                row.targetType(),
                id(row.targetId()),
                row.targetName(),
                id(row.sourceId()),
                row.sourceName(),
                ManagementValues.time(row.occurredAt()),
                row.resultCode(),
                row.summary(),
                row.traceId(),
                row.targetType() == null ? AuditEvents.targetType(row.action()) : row.targetType(),
                AuditGroups.resultGroup(row.resultCode()));
    }
}
