// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.sample;

import com.ifielsc.idict.common.BusinessException;
import com.ifielsc.idict.common.ErrorCode;
import com.ifielsc.idict.contract.sample.ScheduleDTO;
import com.ifielsc.idict.contract.sample.ScheduleRequest;
import com.ifielsc.idict.core.audit.AuditService;
import com.ifielsc.idict.core.knowledge.NoteService;
import com.ifielsc.idict.core.permission.PermissionService;
import com.ifielsc.idict.core.source.SourceExtension;
import com.ifielsc.idict.core.source.SourceLocks;
import com.ifielsc.idict.core.source.SourceService;
import com.ifielsc.idict.core.support.IdAllocator;
import com.ifielsc.idict.core.support.ManagementTransactions;
import com.ifielsc.idict.core.support.ManagementValues;
import com.ifielsc.idict.infra.entity.ScheduleRow;
import com.ifielsc.idict.infra.mapper.KnowledgeMapper;
import com.ifielsc.idict.infra.mapper.ScheduleMapper;

import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class ScheduleService implements SourceExtension {
    private final ScheduleMapper mapper;
    private final KnowledgeMapper knowledge;
    private final SourceService sources;
    private final PermissionService permissions;
    private final SourceLocks locks;
    private final ManagementTransactions transactions;
    private final IdAllocator ids;
    private final Clock clock;
    private final AuditService audit;

    public ScheduleService(
            ScheduleMapper mapper,
            KnowledgeMapper knowledge,
            SourceService sources,
            PermissionService permissions,
            SourceLocks locks,
            ManagementTransactions transactions,
            IdAllocator ids,
            Clock clock,
            AuditService audit) {
        this.mapper = mapper;
        this.knowledge = knowledge;
        this.sources = sources;
        this.permissions = permissions;
        this.locks = locks;
        this.transactions = transactions;
        this.ids = ids;
        this.clock = clock;
        this.audit = audit;
    }

    public List<ScheduleDTO> query(long actor, long source) {
        permissions.require(actor, "SYNC_EXECUTE", source);
        sources.require(source);
        return mapper.source(source).stream().map(this::dto).toList();
    }

    public ScheduleDTO getDetail(long actor, long source, long id) {
        permissions.require(actor, "SYNC_EXECUTE", source);
        return dto(require(source, id));
    }

    private ScheduleRow require(long source, long id) {
        var row = mapper.find(id);
        if (row == null || row.sourceId() != source)
            throw new BusinessException(ErrorCode.NOT_FOUND);
        return row;
    }

    public static CronExpression cron(String expression) {
        try {
            if (expression == null
                    || expression.length() > 128
                    || expression.trim().split("\\s+").length != 6)
                throw new IllegalArgumentException();
            return CronExpression.parse(expression);
        } catch (IllegalArgumentException e) {
            throw new BusinessException(ErrorCode.SCHEDULE_INVALID);
        }
    }

    public List<String> preview(long actor, long source, String expression) {
        permissions.require(actor, "SYNC_EXECUTE", source);
        sources.require(source);
        var cron = cron(expression);
        var next = LocalDateTime.now(clock);
        List<String> results = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            next = cron.next(next);
            if (next == null) break;
            results.add(ManagementValues.time(next));
        }
        if (results.isEmpty()) throw new BusinessException(ErrorCode.SCHEDULE_INVALID);
        return results;
    }

    public long save(long actor, long source, Long id, ScheduleRequest request) {
        long result =
                locks.with(
                        source,
                        () ->
                                transactions.execute(
                                        () -> {
                                            permissions.require(actor, "SYNC_EXECUTE", source);
                                            sources.require(source);
                                            preview(actor, source, request.cron());
                                            if (request.taskType() == null
                                                    || !Set.of("METADATA_SYNC", "SAMPLE_SYNC")
                                                            .contains(request.taskType())
                                                    || request.enabled() == null)
                                                throw new BusinessException(
                                                        ErrorCode.SCHEDULE_INVALID);
                                            var old = id == null ? null : require(source, id);
                                            NoteService.revision(
                                                    old == null ? null : old.rowRevision(),
                                                    request.revision());
                                            if (old != null
                                                    && !old.taskType().equals(request.taskType()))
                                                throw new BusinessException(ErrorCode.BAD_REQUEST);
                                            if (id == null
                                                    && mapper.source(source).stream()
                                                            .anyMatch(
                                                                    s ->
                                                                            s.taskType()
                                                                                    .equals(
                                                                                            request
                                                                                                    .taskType())))
                                                throw new BusinessException(ErrorCode.CONFLICT);
                                            long value = id == null ? ids.next("schedule") : id;
                                            var now = LocalDateTime.now(clock);
                                            var row =
                                                    new ScheduleRow(
                                                            value,
                                                            source,
                                                            request.taskType(),
                                                            request.cron().trim(),
                                                            request.enabled(),
                                                            actor,
                                                            old == null ? 1L : old.rowRevision(),
                                                            old == null ? now : old.createdAt(),
                                                            now);
                                            if (old == null) mapper.insert(row);
                                            else if (mapper.update(row) != 1)
                                                throw new BusinessException(ErrorCode.CONFLICT);
                                            knowledge.touch(source);
                                            return value;
                                        }));
        audit.record(actor, id == null ? "SCHEDULE_CREATE" : "SCHEDULE_UPDATE", result);
        return result;
    }

    public void delete(long actor, long source, long id, String revision) {
        var auditContext = audit.capture("SCHEDULE_DELETE", id);
        locks.with(
                source,
                () ->
                        transactions.execute(
                                () -> {
                                    permissions.require(actor, "SYNC_EXECUTE", source);
                                    NoteService.revision(
                                            require(source, id).rowRevision(), revision);
                                    mapper.delete(id);
                                    knowledge.touch(source);
                                    return null;
                                }));
        audit.record(actor, "SCHEDULE_DELETE", id, "OK", null, auditContext);
    }

    private ScheduleDTO dto(ScheduleRow row) {
        var next = row.enabled() ? cron(row.cron()).next(LocalDateTime.now(clock)) : null;
        return new ScheduleDTO(
                row.id().toString(),
                row.taskType(),
                row.cron(),
                row.enabled(),
                next == null ? null : ManagementValues.time(next),
                row.rowRevision().toString());
    }

    @Override
    public Map<String, Long> deletionCounts(long source) {
        return Map.of("schedules", (long) mapper.source(source).size());
    }

    @Override
    public void deleteInTransaction(long source) {
        mapper.deleteSource(source);
    }
}
