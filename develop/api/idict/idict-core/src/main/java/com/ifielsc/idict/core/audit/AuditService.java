// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.audit;

import com.ifielsc.idict.common.SafeDiagnostics;
import com.ifielsc.idict.core.support.IdAllocator;
import com.ifielsc.idict.core.support.ManagementTransactions;
import com.ifielsc.idict.infra.entity.AuditRow;
import com.ifielsc.idict.infra.mapper.AuditMapper;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;

@Service
public class AuditService {
    public record Context(String targetType, Long sourceId, String sourceName, String targetName) {}

    private static final Logger LOG = LoggerFactory.getLogger(AuditService.class);
    private final ManagementTransactions transactions;
    private final AuditMapper mapper;
    private final IdAllocator ids;
    private final Clock clock;
    private final com.github.benmanes.caffeine.cache.Cache<String, Boolean> denied =
            com.github.benmanes.caffeine.cache.Caffeine.newBuilder()
                    .maximumSize(10000)
                    .expireAfterWrite(java.time.Duration.ofMinutes(1))
                    .build();
    private long denialWindow = System.nanoTime();
    private int denialCount;

    public AuditService(
            ManagementTransactions transactions, AuditMapper mapper, IdAllocator ids, Clock clock) {
        this.transactions = transactions;
        this.mapper = mapper;
        this.ids = ids;
        this.clock = clock;
    }

    /** Called after the business transaction has returned and released its connection. */
    public void record(long actor, String action, long target) {
        record(actor, action, target, "OK", null);
    }

    private synchronized boolean allowDenial(long actor, String action) {
        long now = System.nanoTime();
        if (now - denialWindow >= java.time.Duration.ofMinutes(1).toNanos()) {
            denialWindow = now;
            denialCount = 0;
        }
        if (denialCount >= 60 || denied.asMap().putIfAbsent(actor + ":" + action, true) != null)
            return false;
        denialCount++;
        return true;
    }

    public void denied(long actor, String action, Long source) {
        if (!allowDenial(actor, action)) return;
        record(
                actor,
                "ACCESS_DENIED",
                null,
                "FORBIDDEN",
                null,
                new Context("ACTION", source, null, action));
    }

    public void record(long actor, String action, long target, String result, String summary) {
        record(actor, action, target, result, summary, null);
    }

    /**
     * Capture deletion labels outside the business transaction; optional audit reads must not veto
     * work.
     */
    public Context capture(String action, long target) {
        String type = AuditEvents.targetType(action);
        try {
            var found = mapper.target(type, target);
            return new Context(
                    type,
                    found == null ? null : found.sourceId(),
                    found == null || found.sourceId() == null
                            ? null
                            : mapper.sourceName(found.sourceId()),
                    found == null ? null : found.targetName());
        } catch (RuntimeException error) {
            LOG.warn(
                    "Audit context unavailable action={} target={} failure={}",
                    action,
                    target,
                    SafeDiagnostics.describe(error));
            return new Context(type, null, null, null);
        }
    }

    public void record(
            Long actor,
            String action,
            Long target,
            String result,
            String summary,
            Context context) {
        try {
            transactions.execute(
                    () -> {
                        var c =
                                context != null
                                        ? context
                                        : target == null
                                                ? new Context(
                                                        AuditEvents.targetType(action),
                                                        null,
                                                        null,
                                                        null)
                                                : capture(action, target);
                        return mapper.insert(
                                new AuditRow(
                                        ids.next("audit"),
                                        actor,
                                        action,
                                        target,
                                        LocalDateTime.now(clock),
                                        result,
                                        summary,
                                        c.targetType(),
                                        c.sourceId(),
                                        c.sourceName(),
                                        org.slf4j.MDC.get("traceId"),
                                        actor == null ? null : mapper.actorName(actor),
                                        c.targetName()));
                    });
        } catch (RuntimeException error) {
            LOG.error(
                    "Audit persistence failed, actor={}, action={}, target={}, failure={}",
                    actor,
                    action,
                    target,
                    SafeDiagnostics.describe(error));
        }
    }
}
