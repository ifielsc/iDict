// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.source;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.ifielsc.idict.common.BusinessException;
import com.ifielsc.idict.common.ErrorCode;
import com.ifielsc.idict.contract.source.DeleteSummary;
import com.ifielsc.idict.core.audit.AuditService;
import com.ifielsc.idict.core.catalog.MetadataCodec;
import com.ifielsc.idict.core.support.ManagementTransactions;
import com.ifielsc.idict.core.sync.DifferenceLogs;
import com.ifielsc.idict.infra.entity.SourceRow;
import com.ifielsc.idict.infra.mapper.MetadataMapper;
import com.ifielsc.idict.infra.mapper.SourceMapper;
import com.ifielsc.idict.infra.mapper.TaskMapper;

import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class SourceDeletionService {
    private record Preview(long actor, long source, String fingerprint) {}

    private final Cache<String, Preview> previews =
            Caffeine.newBuilder().maximumSize(500).expireAfterWrite(Duration.ofMinutes(5)).build();
    private final SourceService sources;
    private final SourceMapper mapper;
    private final MetadataMapper metadata;
    private final TaskMapper tasks;
    private final SourceLocks locks;
    private final ManagementTransactions transactions;
    private final MetadataCodec codec;
    private final DifferenceLogs logs;
    private final AuditService audit;
    private final List<SourceExtension> extensions;

    public SourceDeletionService(
            SourceService sources,
            SourceMapper mapper,
            MetadataMapper metadata,
            TaskMapper tasks,
            SourceLocks locks,
            ManagementTransactions transactions,
            MetadataCodec codec,
            DifferenceLogs logs,
            AuditService audit,
            List<SourceExtension> extensions) {
        this.sources = sources;
        this.mapper = mapper;
        this.metadata = metadata;
        this.tasks = tasks;
        this.locks = locks;
        this.transactions = transactions;
        this.codec = codec;
        this.logs = logs;
        this.audit = audit;
        this.extensions = extensions;
    }

    public DeleteSummary preview(long id, long actor) {
        return locks.with(
                id,
                () ->
                        transactions.execute(
                                () -> {
                                    var row = sources.require(id);
                                    var counts = counts(id);
                                    String token = UUID.randomUUID().toString();
                                    previews.put(
                                            token,
                                            new Preview(actor, id, fingerprint(row, counts)));
                                    return new DeleteSummary(
                                            Long.toString(id),
                                            row.name(),
                                            row.rowRevision().toString(),
                                            token,
                                            counts);
                                }));
    }

    public boolean delete(long id, long actor, String token) {
        var context = new java.util.concurrent.atomic.AtomicReference<AuditService.Context>();
        boolean cleaned =
                locks.withDeletion(
                        id,
                        () -> {
                            transactions.execute(
                                    () -> {
                                        Preview preview =
                                                token == null ? null : previews.asMap().get(token);
                                        if (preview == null
                                                || preview.actor() != actor
                                                || preview.source() != id)
                                            throw new BusinessException(
                                                    ErrorCode.DELETE_PREVIEW_EXPIRED);
                                        var row = sources.require(id);
                                        if (!preview.fingerprint()
                                                .equals(fingerprint(row, counts(id))))
                                            throw new BusinessException(ErrorCode.CONFLICT);
                                        context.set(
                                                new AuditService.Context(
                                                        "SOURCE", id, row.name(), row.name()));
                                        previews.invalidate(token);
                                        for (var extension : extensions)
                                            extension.deleteInTransaction(id);
                                        mapper.delete(id);
                                        return null;
                                    });
                            boolean complete = true;
                            try {
                                logs.delete(id);
                            } catch (Exception ex) {
                                complete = false;
                            }
                            for (var extension : extensions)
                                try {
                                    extension.cleanupExternal(id);
                                } catch (Exception ex) {
                                    complete = false;
                                }
                            return complete;
                        });
        audit.record(
                actor,
                cleaned ? "SOURCE_DELETE" : "SOURCE_DELETE_CLEANUP_FAILED",
                id,
                cleaned ? "OK" : "EXTERNAL_CLEANUP_FAILED",
                null,
                context.get());
        return cleaned;
    }

    private Map<String, Long> counts(long id) {
        Map<String, Long> result = new LinkedHashMap<>();
        result.put("connections", 1L);
        result.put("objects", metadata.count(id, null, null));
        result.put("columns", metadata.columnCount(id));
        result.put("tasks", tasks.count(id));
        for (var extension : extensions)
            extension
                    .deletionCounts(id)
                    .forEach((key, value) -> result.merge(key, value, Long::sum));
        return result;
    }

    private String fingerprint(SourceRow row, Map<String, Long> counts) {
        return codec.hash(
                codec.write(List.of(row.id(), row.rowRevision(), row.contentRevision(), counts)));
    }
}
