// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.sync;

import com.ifielsc.idict.common.BusinessException;
import com.ifielsc.idict.common.ErrorCode;
import com.ifielsc.idict.common.PageResult;
import com.ifielsc.idict.common.SafeDiagnostics;
import com.ifielsc.idict.contract.sync.DifferenceDTO;
import com.ifielsc.idict.contract.sync.TaskDTO;
import com.ifielsc.idict.core.catalog.MetadataCodec;
import com.ifielsc.idict.core.catalog.MetadataStore;
import com.ifielsc.idict.core.source.SourceExtension;
import com.ifielsc.idict.core.source.SourceLocks;
import com.ifielsc.idict.core.source.SourceService;
import com.ifielsc.idict.core.support.IdAllocator;
import com.ifielsc.idict.core.support.ManagementTransactions;
import com.ifielsc.idict.core.support.ManagementValues;
import com.ifielsc.idict.core.support.QueuedTask;
import com.ifielsc.idict.infra.entity.MetaObjectRow;
import com.ifielsc.idict.infra.entity.SourceRow;
import com.ifielsc.idict.infra.entity.TaskRow;
import com.ifielsc.idict.infra.mapper.MetadataMapper;
import com.ifielsc.idict.infra.mapper.SourceMapper;
import com.ifielsc.idict.infra.mapper.TaskMapper;
import com.ifielsc.idict.spi.CollectionException;
import com.ifielsc.idict.spi.MetadataSnapshot;

import jakarta.annotation.PreDestroy;

import org.slf4j.LoggerFactory;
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
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

@Service
public class SyncService {
    private final com.ifielsc.idict.core.audit.AuditService audit;
    private final SourceService sources;
    private final com.ifielsc.idict.core.permission.PermissionService permissions;
    private final SourceMapper sourceMapper;
    private final MetadataMapper metadata;
    private final MetadataStore store;
    private final MetadataCodec codec;
    private final TaskMapper tasks;
    private final IdAllocator ids;
    private final ManagementTransactions transactions;
    private final SourceLocks locks;
    private final DifferenceLogs logs;
    private final List<SourceExtension> extensions;
    private final Clock clock;
    private final ThreadPoolExecutor executor =
            new ThreadPoolExecutor(
                    2,
                    2,
                    0,
                    TimeUnit.SECONDS,
                    new ArrayBlockingQueue<>(8),
                    Thread.ofPlatform().name("idict-sync-", 0).factory(),
                    new ThreadPoolExecutor.AbortPolicy());

    public SyncService(
            SourceService sources,
            com.ifielsc.idict.core.permission.PermissionService permissions,
            SourceMapper sourceMapper,
            MetadataMapper metadata,
            MetadataStore store,
            MetadataCodec codec,
            TaskMapper tasks,
            IdAllocator ids,
            ManagementTransactions transactions,
            SourceLocks locks,
            DifferenceLogs logs,
            List<SourceExtension> extensions,
            Clock clock,
            com.ifielsc.idict.core.audit.AuditService audit) {
        this.audit = audit;
        this.sources = sources;
        this.permissions = permissions;
        this.sourceMapper = sourceMapper;
        this.metadata = metadata;
        this.store = store;
        this.codec = codec;
        this.tasks = tasks;
        this.ids = ids;
        this.transactions = transactions;
        this.locks = locks;
        this.logs = logs;
        this.extensions = extensions;
        this.clock = clock;
    }

    public void markInterrupted() {
        transactions.execute(() -> tasks.interrupt(LocalDateTime.now(clock)));
    }

    public long synchronize(long sourceId, long actor) {
        return synchronize(sourceId, actor, "MANUAL");
    }

    public long synchronize(long sourceId, long actor, String trigger) {
        AutoCloseable lock = locks.acquire(sourceId);
        long taskId = 0;
        try {
            SourceRow source = sources.require(sourceId);
            if (!source.enabled()) throw new BusinessException(ErrorCode.SOURCE_DISABLED);
            // Resolve credentials before creating a task; never enqueue secret-bearing command
            // objects.
            sources.connection(source);
            taskId =
                    transactions.execute(
                            () -> {
                                long id = ids.next("task");
                                tasks.insert(
                                        new TaskRow(
                                                id,
                                                sourceId,
                                                actor,
                                                "RUNNING",
                                                LocalDateTime.now(clock),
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
                                                "METADATA_SYNC",
                                                trigger));
                                return id;
                            });
            long id = taskId;
            audit.record(actor, "METADATA_SYNC_START", id);
            executor.execute(
                    new QueuedTask(
                            () -> execute(source, id, lock),
                            () -> {
                                try {
                                    fail(id, "SERVICE_INTERRUPTED");
                                    audit.record(
                                            actor,
                                            "METADATA_SYNC_FINISH",
                                            id,
                                            "SERVICE_INTERRUPTED",
                                            "objects=0");
                                } finally {
                                    release(lock);
                                }
                            }));
            return taskId;
        } catch (RuntimeException ex) {
            if (taskId != 0) {
                fail(taskId, "SOURCE_BUSY");
                audit.record(actor, "METADATA_SYNC_FINISH", taskId, "SOURCE_BUSY", "objects=0");
            }
            release(lock);
            if (ex instanceof RejectedExecutionException)
                throw new BusinessException(ErrorCode.SOURCE_BUSY);
            throw ex;
        }
    }

    private void execute(SourceRow source, long taskId, AutoCloseable lock) {
        try {
            MetadataSnapshot snapshot =
                    sources.connector(source)
                            .read(sources.connection(source), sources.scope(source));
            List<DifferenceDTO> differences =
                    transactions.execute(() -> merge(source, taskId, snapshot));
            try {
                String reference = logs.write(source.id(), taskId, differences);
                transactions.execute(() -> tasks.warning(taskId, null, reference));
            } catch (Exception ex) {
                LoggerFactory.getLogger(SyncService.class)
                        .warn(
                                "Difference log unavailable sourceId={} taskId={} failure={}",
                                source.id(),
                                taskId,
                                SafeDiagnostics.describe(ex));
            }
        } catch (Exception ex) {
            String code =
                    ex instanceof CollectionException ce
                            ? ce.code()
                            : ex instanceof BusinessException be
                                    ? be.code().name()
                                    : "INTERNAL_ERROR";
            LoggerFactory.getLogger(SyncService.class)
                    .warn(
                            "Metadata collection failed sourceId={} taskId={} code={} failure={}",
                            source.id(),
                            taskId,
                            code,
                            SafeDiagnostics.describe(ex));
            fail(taskId, code);
        } finally {
            release(lock);
            var completed = tasks.find(taskId);
            if (completed != null)
                audit.record(
                        completed.requestedBy(),
                        "METADATA_SYNC_FINISH",
                        taskId,
                        completed.errorCode() == null ? completed.status() : completed.errorCode(),
                        "objects=" + completed.totalCount());
        }
    }

    private List<DifferenceDTO> merge(SourceRow source, long taskId, MetadataSnapshot snapshot) {
        if (Thread.currentThread().isInterrupted())
            throw new CollectionException("SERVICE_INTERRUPTED");
        SourceRow current = sources.require(source.id());
        if (!current.rowRevision().equals(source.rowRevision()))
            throw new BusinessException(ErrorCode.SOURCE_CHANGED);
        Map<String, MetaObjectRow> previous = new HashMap<>();
        for (var row : metadata.all(source.id())) previous.put(row.resourceKey(), row);
        Set<String> seen = new HashSet<>(), changed = new HashSet<>();
        List<DifferenceDTO> differences = new ArrayList<>();
        int added = 0, updated = 0, deleted = 0;
        LocalDateTime now = LocalDateTime.now(clock);
        if (snapshot.objects().size() > sources.scope(source).maxObjects())
            throw new BusinessException(ErrorCode.SOURCE_LIMIT_EXCEEDED);
        for (var object : snapshot.objects()) {
            String key = codec.key(source.id(), object.identity());
            if (!seen.add(key)) throw new BusinessException(ErrorCode.SOURCE_CHANGED);
            MetaObjectRow old = previous.remove(key);
            if (old != null
                    && !old.identityJson().equals(codec.identity(source.id(), object.identity())))
                throw new BusinessException(ErrorCode.SOURCE_CHANGED);
            if (!List.of("AVAILABLE", "NOT_APPLICABLE").contains(object.definitionStatus()))
                throw new BusinessException(ErrorCode.SOURCE_PERMISSION_DENIED);
            if (old != null && old.structureHash().equals(codec.fingerprint(object))) continue;
            List<String> parts = new ArrayList<>();
            if (old != null) {
                var prior = store.structure(old);
                if (!Objects.equals(prior.comment(), object.comment())) parts.add("COMMENT");
                if (!Objects.equals(prior.definition(), object.definition())
                        || !Objects.equals(prior.definitionStatus(), object.definitionStatus()))
                    parts.add("DEFINITION");
                if (!prior.columns().equals(object.columns())) parts.add("COLUMNS");
                if (!prior.constraints().equals(object.constraints())) parts.add("CONSTRAINTS");
                if (!prior.indexes().equals(object.indexes())) parts.add("INDEXES");
                if (!prior.parameters().equals(object.parameters())) parts.add("PARAMETERS");
                if (!prior.dependencies().equals(object.dependencies())) parts.add("DEPENDENCIES");
                if (!prior.properties().equals(object.properties())) parts.add("PROPERTIES");
            }
            store.save(source.id(), object, old, now);
            changed.add(key);
            differences.add(
                    new DifferenceDTO(
                            key,
                            object.identity().objectType(),
                            object.identity().objectName(),
                            old == null ? "ADDED" : "CHANGED",
                            parts));
            if (old == null) added++;
            else updated++;
        }
        // Connectors only return a snapshot after privilege, namespace and stability checks
        // succeed.
        for (var old : previous.values()) {
            metadata.delete(old.id());
            changed.add(old.resourceKey());
            differences.add(
                    new DifferenceDTO(
                            old.resourceKey(),
                            old.objectType(),
                            old.objectName(),
                            "DELETED",
                            List.of()));
            deleted++;
        }
        for (var extension : extensions) extension.invalidateInTransaction(source.id(), changed);
        sourceMapper.touch(source.id(), now);
        TaskRow task = require(taskId);
        tasks.finish(
                new TaskRow(
                        task.id(),
                        task.sourceId(),
                        task.requestedBy(),
                        "SUCCESS",
                        task.startedAt(),
                        now,
                        snapshot.objects().size(),
                        snapshot.objects().size(),
                        0,
                        added,
                        updated,
                        deleted,
                        null,
                        "DIFF_LOG_WRITE_FAILED",
                        null));
        return differences;
    }

    private void fail(long id, String code) {
        try {
            transactions.execute(
                    () -> {
                        var task = require(id);
                        tasks.finish(
                                new TaskRow(
                                        id,
                                        task.sourceId(),
                                        task.requestedBy(),
                                        "FAILED",
                                        task.startedAt(),
                                        LocalDateTime.now(clock),
                                        0,
                                        0,
                                        0,
                                        0,
                                        0,
                                        0,
                                        code,
                                        null,
                                        null));
                        return null;
                    });
        } catch (Exception ex) {
            LoggerFactory.getLogger(SyncService.class)
                    .error(
                            "Could not finalize taskId={} failure={}",
                            id,
                            SafeDiagnostics.describe(ex));
        }
    }

    private void release(AutoCloseable lock) {
        try {
            lock.close();
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private TaskRow require(long id) {
        var row = tasks.find(id);
        if (row == null) throw new BusinessException(ErrorCode.NOT_FOUND);
        return row;
    }

    public TaskDTO getDetail(long actor, long id) {
        var task = require(id);
        permissions.require(actor, "SYNC_EXECUTE", task.sourceId());
        return dto(task);
    }

    public List<DifferenceDTO> differences(long actor, long id) {
        return transactions.execute(
                () -> {
                    var task = require(id);
                    permissions.require(actor, "SYNC_EXECUTE", task.sourceId());
                    var current = metadata.all(task.sourceId());
                    return differences(id).stream()
                            .filter(
                                    d -> {
                                        var object =
                                                current.stream()
                                                        .filter(
                                                                o ->
                                                                        o.resourceKey()
                                                                                .equals(
                                                                                        d
                                                                                                .resourceKey()))
                                                        .findFirst()
                                                        .orElse(null);
                                        return permissions.allowed(
                                                actor,
                                                "RESOURCE_READ",
                                                object == null
                                                        ? new com.ifielsc.idict.core.permission
                                                                .PermissionService.Target(
                                                                task.sourceId(),
                                                                null,
                                                                d.resourceKey())
                                                        : permissions.target(object));
                                    })
                            .toList();
                });
    }

    public TaskDTO getDetail(long id) {
        return dto(require(id));
    }

    public PageResult<TaskDTO> queryPage(long source, int page, int size) {
        sources.require(source);
        int offset = ManagementValues.offset(page, size);
        return new PageResult<>(
                tasks.page(source, offset, size).stream().map(this::dto).toList(),
                tasks.count(source),
                page,
                size);
    }

    public List<DifferenceDTO> differences(long id) {
        TaskRow task = require(id);
        if (task.diffLogRef() == null) throw new BusinessException(ErrorCode.DIFF_LOG_UNAVAILABLE);
        try {
            return logs.read(task.sourceId(), id);
        } catch (Exception ex) {
            throw new BusinessException(ErrorCode.DIFF_LOG_UNAVAILABLE);
        }
    }

    private TaskDTO dto(TaskRow r) {
        return new TaskDTO(
                r.id().toString(),
                r.sourceId().toString(),
                r.status(),
                ManagementValues.time(r.startedAt()),
                r.finishedAt() == null ? null : ManagementValues.time(r.finishedAt()),
                r.totalCount(),
                r.successCount(),
                r.failureCount(),
                r.addedCount(),
                r.changedCount(),
                r.deletedCount(),
                r.errorCode(),
                r.warningCode(),
                r.taskType(),
                r.triggerType());
    }

    @PreDestroy
    public void close() {
        QueuedTask.shutdown(executor);
    }
}
