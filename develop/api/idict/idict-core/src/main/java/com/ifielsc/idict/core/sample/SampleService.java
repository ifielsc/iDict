// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.sample;

import com.ifielsc.idict.common.BusinessException;
import com.ifielsc.idict.common.ErrorCode;
import com.ifielsc.idict.common.SafeDiagnostics;
import com.ifielsc.idict.contract.sample.SampleAction;
import com.ifielsc.idict.contract.sample.SampleDTO;
import com.ifielsc.idict.core.audit.AuditService;
import com.ifielsc.idict.core.permission.PermissionService;
import com.ifielsc.idict.core.source.SourceLocks;
import com.ifielsc.idict.core.source.SourceService;
import com.ifielsc.idict.core.support.IdAllocator;
import com.ifielsc.idict.core.support.ManagementTransactions;
import com.ifielsc.idict.core.support.QueuedTask;
import com.ifielsc.idict.infra.entity.MetaObjectRow;
import com.ifielsc.idict.infra.entity.SourceRow;
import com.ifielsc.idict.infra.entity.TaskRow;
import com.ifielsc.idict.infra.mapper.MetadataMapper;
import com.ifielsc.idict.infra.mapper.TaskMapper;
import com.ifielsc.idict.spi.CollectionException;
import com.ifielsc.idict.spi.DatabaseType;
import com.ifielsc.idict.spi.query.QueryControl;
import com.ifielsc.idict.spi.query.QueryPlan;
import com.ifielsc.idict.spi.query.ReadQueryExecutor;
import com.ifielsc.idict.spi.query.ReadQueryPlanner;

import jakarta.annotation.PreDestroy;

import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

@Service
public class SampleService {
    private record Work(
            MetaObjectRow object, SampleConfiguration.Selection selection, String hash) {}

    private final SourceService sources;
    private final SampleConfiguration config;
    private final SampleStorage storage;
    private final PermissionService permissions;
    private final MetadataMapper metadata;
    private final TaskMapper tasks;
    private final SourceLocks locks;
    private final ManagementTransactions transactions;
    private final IdAllocator ids;
    private final Clock clock;
    private final AuditService audit;
    private final ReadQueryPlanner planner;
    private final ReadQueryExecutor reader;
    private final ThreadPoolExecutor executor =
            new ThreadPoolExecutor(
                    2,
                    2,
                    0,
                    TimeUnit.SECONDS,
                    new ArrayBlockingQueue<>(8),
                    Thread.ofPlatform().name("idict-samples-", 0).factory(),
                    new ThreadPoolExecutor.AbortPolicy());
    private final Map<Long, QueryControl> running = new ConcurrentHashMap<>();

    public SampleService(
            SourceService sources,
            SampleConfiguration config,
            SampleStorage storage,
            PermissionService permissions,
            MetadataMapper metadata,
            TaskMapper tasks,
            SourceLocks locks,
            ManagementTransactions transactions,
            IdAllocator ids,
            Clock clock,
            AuditService audit,
            ReadQueryPlanner planner,
            ReadQueryExecutor reader) {
        this.sources = sources;
        this.config = config;
        this.storage = storage;
        this.permissions = permissions;
        this.metadata = metadata;
        this.tasks = tasks;
        this.locks = locks;
        this.transactions = transactions;
        this.ids = ids;
        this.clock = clock;
        this.audit = audit;
        this.planner = planner;
        this.reader = reader;
    }

    public SampleDTO read(long actor, long objectId) {
        // Never retain a platform transaction while waiting for Redis.
        var object = permissions.object(actor, objectId, "SAMPLE_READ");
        var selected = config.select(object);
        if (selected == null) return new SampleDTO("NOT_CONFIGURED", null, null, null);
        var source = sources.require(object.sourceId());
        String hash = config.fingerprint(source, object, selected);
        SampleDTO data = storage.read(object, hash);
        transactions.execute(
                () -> {
                    var current = permissions.object(actor, objectId, "SAMPLE_READ");
                    if (!hash.equals(
                            config.fingerprint(
                                    sources.require(object.sourceId()),
                                    current,
                                    config.select(current))))
                        throw new BusinessException(ErrorCode.QUERY_STALE);
                    return null;
                });
        return data;
    }

    public long synchronize(long actor, long source, String trigger) {
        permissions.require(actor, "SYNC_EXECUTE", source);
        AutoCloseable lock = locks.acquire(source);
        long task = 0;
        try {
            SourceRow src = sources.require(source);
            if (!src.enabled()) throw new BusinessException(ErrorCode.SOURCE_DISABLED);
            task =
                    transactions.execute(
                            () -> {
                                long id = ids.next("task");
                                tasks.insert(
                                        new TaskRow(
                                                id,
                                                source,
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
                                                "SAMPLE_SYNC",
                                                trigger));
                                return id;
                            });
            long taskId = task;
            executor.execute(
                    new QueuedTask(
                            () -> execute(actor, src, taskId, lock),
                            () -> {
                                try {
                                    finish(taskId, 0, 0, 0, "SERVICE_INTERRUPTED", null);
                                    audit.record(
                                            actor,
                                            "SAMPLE_SYNC",
                                            source,
                                            "SERVICE_INTERRUPTED",
                                            "taskId=" + taskId);
                                } finally {
                                    release(lock);
                                }
                            }));
            return task;
        } catch (RuntimeException e) {
            if (task != 0) finish(task, 0, 0, 0, "SOURCE_BUSY", null);
            release(lock);
            if (e instanceof RejectedExecutionException)
                throw new BusinessException(ErrorCode.SOURCE_BUSY);
            throw e;
        }
    }

    private List<Work> work(long actor, SourceRow source) {
        List<Work> list = new ArrayList<>();
        for (var object : metadata.all(source.id()))
            if (Set.of("TABLE", "VIEW").contains(object.objectType())
                    && permissions.allowed(actor, "RESOURCE_READ", permissions.target(object))) {
                var rule = config.select(object);
                if (rule != null)
                    list.add(new Work(object, rule, config.fingerprint(source, object, rule)));
            }
        if (list.size() > 500) throw new BusinessException(ErrorCode.SOURCE_LIMIT_EXCEEDED);
        return list;
    }

    private void execute(long actor, SourceRow source, long task, AutoCloseable lock) {
        int total = 0, success = 0, failure = 0;
        String lastError = null, warning = null;
        long started = System.nanoTime();
        try {
            var work = transactions.execute(() -> work(actor, source));
            total = work.size();
            int count = total;
            transactions.execute(() -> tasks.progress(task, count, 0, 0));
            for (var item : work) {
                var control = new QueryControl();
                running.put(task, control);
                try {
                    if (Thread.currentThread().isInterrupted()
                            || System.nanoTime() - started > TimeUnit.MINUTES.toNanos(10))
                        throw new BusinessException(ErrorCode.QUERY_TIMEOUT);
                    permissions.require(actor, "SYNC_EXECUTE", source.id());
                    permissions.object(actor, item.object().id(), "RESOURCE_READ");
                    var connection = config.connection(source);
                    var target = config.target(source, item.object(), connection, item.selection());
                    var action = item.selection().action();
                    List<QueryPlan.Parameter> parameters = new ArrayList<>();
                    String sql =
                            sampleSql(
                                    DatabaseType.valueOf(source.dbType()),
                                    item.object(),
                                    action,
                                    parameters);
                    var plan =
                            planner.plan(
                                    sql,
                                    parameters,
                                    DatabaseType.valueOf(source.dbType()),
                                    connection.type(),
                                    List.of(target));
                    if (!plan.resourceKeys().equals(Set.of(item.object().resourceKey())))
                        throw new BusinessException(ErrorCode.QUERY_REJECTED);
                    var data =
                            reader.execute(
                                    connection, plan, action.rowLimit(), 1048576, 30, control);
                    permissions.require(actor, "SYNC_EXECUTE", source.id());
                    permissions.object(actor, item.object().id(), "RESOURCE_READ");
                    if (!storage.replace(
                            item.object(),
                            item.hash(),
                            config.storeType(source.id()),
                            QueryService.result(data))) warning = "EXTERNAL_CLEANUP_FAILED";
                    success++;
                } catch (Exception e) {
                    lastError =
                            e instanceof CollectionException c
                                    ? c.code()
                                    : e instanceof BusinessException b
                                            ? b.code().name()
                                            : "QUERY_FAILED";
                    LoggerFactory.getLogger(SampleService.class)
                            .warn(
                                    "Sample collection failed sourceId={} taskId={} objectId={}"
                                            + " code={} failure={}",
                                    source.id(),
                                    task,
                                    item.object().id(),
                                    lastError,
                                    SafeDiagnostics.describe(e));
                    failure++;
                    storage.failed(
                            item.object(), item.hash(), config.storeType(source.id()), lastError);
                } finally {
                    running.remove(task);
                }
                int completed = success, failed = failure;
                transactions.execute(() -> tasks.progress(task, count, completed, failed));
            }
            if (total == 0) warning = "NO_SAMPLE_OBJECTS";
        } catch (Exception e) {
            lastError = e instanceof BusinessException b ? b.code().name() : "QUERY_FAILED";
            LoggerFactory.getLogger(SampleService.class)
                    .warn(
                            "Sample task failed sourceId={} taskId={} code={} failure={}",
                            source.id(),
                            task,
                            lastError,
                            SafeDiagnostics.describe(e));
            failure = Math.max(failure, total - success);
        } finally {
            try {
                finish(task, total, success, failure, lastError, warning);
            } finally {
                release(lock);
            }
            audit.record(
                    actor,
                    "SAMPLE_SYNC",
                    source.id(),
                    lastError == null ? "OK" : lastError,
                    "taskId="
                            + task
                            + ";total="
                            + total
                            + ";success="
                            + success
                            + ";failure="
                            + failure);
        }
    }

    public String sampleSql(
            DatabaseType type,
            MetaObjectRow object,
            SampleAction a,
            List<QueryPlan.Parameter> parameters) {
        if (a.method().equals("SQL")) {
            for (var p : a.parameters())
                parameters.add(new QueryPlan.Parameter(p.type(), p.value()));
            return a.customSql();
        }
        String columns =
                a.columns().isEmpty()
                        ? "*"
                        : String.join(
                                ",",
                                a.columns().stream().map(c -> planner.quote(type, c)).toList());
        String sql =
                "SELECT "
                        + columns
                        + " FROM "
                        + planner.quote(type, object.schemaName())
                        + "."
                        + planner.quote(type, object.objectName());
        List<String> filters = new ArrayList<>();
        Map<String, String> operators =
                Map.of(
                        "EQUALS",
                        "=",
                        "NOT_EQUALS",
                        "<>",
                        "GT",
                        ">",
                        "GTE",
                        ">=",
                        "LT",
                        "<",
                        "LTE",
                        "<=",
                        "IS_NULL",
                        "IS NULL",
                        "IS_NOT_NULL",
                        "IS NOT NULL");
        for (var f : a.filters()) {
            String condition = planner.quote(type, f.column()) + " " + operators.get(f.operator());
            if (f.value() != null) {
                condition += " ?";
                parameters.add(new QueryPlan.Parameter(f.value().type(), f.value().value()));
            }
            filters.add(condition);
        }
        if (!filters.isEmpty()) sql += " WHERE " + String.join(" AND ", filters);
        if (!a.orderBy().isEmpty())
            sql +=
                    " ORDER BY "
                            + String.join(
                                    ",",
                                    a.orderBy().stream()
                                            .map(
                                                    o ->
                                                            planner.quote(type, o.column())
                                                                    + (o.descending()
                                                                            ? " DESC"
                                                                            : " ASC"))
                                            .toList());
        return sql;
    }

    private void finish(
            long id, int total, int success, int failure, String error, String warning) {
        transactions.execute(
                () -> {
                    var row = tasks.find(id);
                    if (row == null) return null;
                    String status =
                            error != null && success == 0
                                    ? "FAILED"
                                    : failure > 0 || error != null ? "PARTIAL_SUCCESS" : "SUCCESS";
                    tasks.finish(
                            new TaskRow(
                                    id,
                                    row.sourceId(),
                                    row.requestedBy(),
                                    status,
                                    row.startedAt(),
                                    LocalDateTime.now(clock),
                                    total,
                                    success,
                                    failure,
                                    0,
                                    0,
                                    0,
                                    error,
                                    warning,
                                    null,
                                    row.taskType(),
                                    row.triggerType()));
                    return null;
                });
    }

    private void release(AutoCloseable lock) {
        try {
            lock.close();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @PreDestroy
    public void close() {
        for (var control : running.values()) control.cancel("QUERY_CANCELLED");
        QueuedTask.shutdown(executor);
    }
}
