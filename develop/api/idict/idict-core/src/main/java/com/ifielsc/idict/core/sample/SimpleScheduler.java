// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.sample;

import com.ifielsc.idict.common.BusinessException;
import com.ifielsc.idict.common.ErrorCode;
import com.ifielsc.idict.core.permission.PermissionService;
import com.ifielsc.idict.core.source.SourceService;
import com.ifielsc.idict.core.support.IdAllocator;
import com.ifielsc.idict.core.support.ManagementTransactions;
import com.ifielsc.idict.core.sync.SyncService;
import com.ifielsc.idict.infra.entity.ScheduleRow;
import com.ifielsc.idict.infra.entity.TaskRow;
import com.ifielsc.idict.infra.mapper.ScheduleMapper;
import com.ifielsc.idict.infra.mapper.TaskMapper;

import jakarta.annotation.PreDestroy;

import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * Future-only in-memory registrations. The database holds configuration and outcomes, never leases.
 */
@Component
public class SimpleScheduler {
    private record Registration(long revision, CronExpression cron, LocalDateTime next) {}

    private final Map<Long, Registration> registrations = new HashMap<>();
    private LocalDateTime previous;
    private final ScheduledExecutorService ticker =
            Executors.newSingleThreadScheduledExecutor(
                    Thread.ofPlatform().daemon().name("idict-scheduler").factory());
    private final ScheduleMapper schedules;
    private final TaskMapper tasks;
    private final PermissionService permissions;
    private final SourceService sources;
    private final SyncService metadata;
    private final SampleService samples;
    private final ManagementTransactions transactions;
    private final IdAllocator ids;
    private final Clock clock;
    private final boolean enabled;

    public SimpleScheduler(
            ScheduleMapper schedules,
            TaskMapper tasks,
            PermissionService permissions,
            SourceService sources,
            SyncService metadata,
            SampleService samples,
            ManagementTransactions transactions,
            IdAllocator ids,
            Clock clock,
            @Value("${idict.scheduler.enabled:true}") boolean enabled) {
        this.schedules = schedules;
        this.tasks = tasks;
        this.permissions = permissions;
        this.sources = sources;
        this.metadata = metadata;
        this.samples = samples;
        this.transactions = transactions;
        this.ids = ids;
        this.clock = clock;
        this.enabled = enabled;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void start() {
        if (enabled)
            ticker.scheduleWithFixedDelay(
                    () -> {
                        try {
                            tick();
                        } catch (Exception e) {
                            LoggerFactory.getLogger(SimpleScheduler.class)
                                    .warn(
                                            "Schedule polling failed causeType={}",
                                            e.getClass().getSimpleName());
                        }
                    },
                    0,
                    1,
                    TimeUnit.SECONDS);
    }

    public synchronized void tick() {
        var now = LocalDateTime.now(clock);
        if (previous != null && now.isBefore(previous)) registrations.clear();
        previous = now;
        var rows = transactions.execute(schedules::all);
        var enabledIds =
                rows.stream()
                        .filter(ScheduleRow::enabled)
                        .map(ScheduleRow::id)
                        .collect(Collectors.toSet());
        registrations.keySet().retainAll(enabledIds);
        for (var row : rows)
            if (row.enabled()) {
                var registration = registrations.get(row.id());
                if (registration == null || registration.revision() != row.rowRevision()) {
                    var cron = ScheduleService.cron(row.cron());
                    registrations.put(
                            row.id(), new Registration(row.rowRevision(), cron, cron.next(now)));
                    continue;
                }
                if (registration.next() == null || registration.next().isAfter(now)) continue;
                registrations.put(
                        row.id(),
                        new Registration(
                                row.rowRevision(),
                                registration.cron(),
                                registration.cron().next(now)));
                // A stopped/paused process does not replay missed runs.
                if (Duration.between(registration.next(), now).compareTo(Duration.ofSeconds(2))
                        <= 0) trigger(row);
            }
    }

    private void trigger(ScheduleRow scheduled) {
        var row = transactions.execute(() -> schedules.find(scheduled.id()));
        if (row == null || !row.enabled() || !row.rowRevision().equals(scheduled.rowRevision()))
            return;
        try {
            permissions.require(row.requestedBy(), "SYNC_EXECUTE", row.sourceId());
            if (row.taskType().equals("METADATA_SYNC"))
                metadata.synchronize(row.sourceId(), row.requestedBy(), "SCHEDULED");
            else samples.synchronize(row.requestedBy(), row.sourceId(), "SCHEDULED");
        } catch (BusinessException e) {
            if (e.code() != ErrorCode.NOT_FOUND) skipped(row, e.code().name());
        }
    }

    private void skipped(ScheduleRow schedule, String code) {
        transactions.execute(
                () -> {
                    try {
                        sources.require(schedule.sourceId());
                    } catch (BusinessException e) {
                        return null;
                    }
                    long id = ids.next("task");
                    var now = LocalDateTime.now(clock);
                    var row =
                            new TaskRow(
                                    id,
                                    schedule.sourceId(),
                                    schedule.requestedBy(),
                                    "RUNNING",
                                    now,
                                    null,
                                    0,
                                    0,
                                    0,
                                    0,
                                    0,
                                    0,
                                    null,
                                    null,
                                    null,
                                    schedule.taskType(),
                                    "SCHEDULED");
                    tasks.insert(row);
                    tasks.finish(
                            new TaskRow(
                                    id,
                                    schedule.sourceId(),
                                    schedule.requestedBy(),
                                    "FAILED",
                                    now,
                                    now,
                                    0,
                                    0,
                                    0,
                                    0,
                                    0,
                                    0,
                                    code,
                                    "SCHEDULE_SKIPPED",
                                    null,
                                    schedule.taskType(),
                                    "SCHEDULED"));
                    return null;
                });
    }

    @PreDestroy
    public void close() {
        ticker.shutdownNow();
    }
}
