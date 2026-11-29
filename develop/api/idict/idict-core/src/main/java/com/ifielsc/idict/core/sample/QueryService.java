// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.sample;

import com.ifielsc.idict.common.BusinessException;
import com.ifielsc.idict.common.ErrorCode;
import com.ifielsc.idict.common.SafeDiagnostics;
import com.ifielsc.idict.contract.sample.QueryRequest;
import com.ifielsc.idict.contract.sample.QueryResult;
import com.ifielsc.idict.core.audit.AuditService;
import com.ifielsc.idict.core.catalog.MetadataCodec;
import com.ifielsc.idict.core.knowledge.NoteService;
import com.ifielsc.idict.core.permission.PermissionService;
import com.ifielsc.idict.core.source.SourceLocks;
import com.ifielsc.idict.core.source.SourceService;
import com.ifielsc.idict.core.support.ManagementTransactions;
import com.ifielsc.idict.infra.entity.MetaObjectRow;
import com.ifielsc.idict.infra.entity.SourceRow;
import com.ifielsc.idict.infra.mapper.CatalogMapper;
import com.ifielsc.idict.infra.mapper.MetadataMapper;
import com.ifielsc.idict.spi.CollectionException;
import com.ifielsc.idict.spi.DatabaseType;
import com.ifielsc.idict.spi.SourceConnection;
import com.ifielsc.idict.spi.query.QueryControl;
import com.ifielsc.idict.spi.query.QueryData;
import com.ifielsc.idict.spi.query.QueryPlan;
import com.ifielsc.idict.spi.query.QueryTable;
import com.ifielsc.idict.spi.query.ReadQueryExecutor;
import com.ifielsc.idict.spi.query.ReadQueryPlanner;

import jakarta.annotation.PreDestroy;

import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Service
public class QueryService {
    private record Operation(long actor, long source, QueryControl control) {}

    private record Snapshot(
            SourceRow source,
            SourceConnection connection,
            List<QueryTable> tables,
            Map<String, MetaObjectRow> objects,
            Map<String, String> fingerprints) {}

    private final Map<String, Operation> active = new ConcurrentHashMap<>();
    private final SourceService sources;
    private final SampleConfiguration config;
    private final MetadataMapper metadata;
    private final CatalogMapper catalog;
    private final PermissionService permissions;
    private final ReadQueryPlanner planner;
    private final ReadQueryExecutor executor;
    private final SourceLocks locks;
    private final ManagementTransactions transactions;
    private final AuditService audit;
    private final MetadataCodec codec;
    private final NoteService notes;

    public QueryService(
            SourceService sources,
            SampleConfiguration config,
            MetadataMapper metadata,
            CatalogMapper catalog,
            PermissionService permissions,
            ReadQueryPlanner planner,
            ReadQueryExecutor executor,
            SourceLocks locks,
            ManagementTransactions transactions,
            AuditService audit,
            MetadataCodec codec,
            NoteService notes) {
        this.sources = sources;
        this.config = config;
        this.metadata = metadata;
        this.catalog = catalog;
        this.permissions = permissions;
        this.planner = planner;
        this.executor = executor;
        this.locks = locks;
        this.transactions = transactions;
        this.audit = audit;
        this.codec = codec;
        this.notes = notes;
    }

    private synchronized Operation register(long actor, long source, String id) {
        try {
            if (!UUID.fromString(id).toString().equals(id)) throw new IllegalArgumentException();
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.BAD_REQUEST);
        }
        if (active.size() >= 8
                || active.values().stream().filter(o -> o.actor() == actor).count() >= 2
                || active.values().stream().filter(o -> o.source() == source).count() >= 4)
            throw new BusinessException(ErrorCode.QUERY_BUSY);
        var operation = new Operation(actor, source, new QueryControl());
        if (active.putIfAbsent(id, operation) != null)
            throw new BusinessException(ErrorCode.CONFLICT);
        return operation;
    }

    public void cancel(long actor, long source, String id) {
        var operation = active.get(id);
        if (operation == null || operation.actor() != actor || operation.source() != source)
            throw new BusinessException(ErrorCode.NOT_FOUND);
        operation.control().cancel("QUERY_CANCELLED");
    }

    public QueryResult execute(long actor, long source, QueryRequest request) {
        if (request == null
                || request.maxRows() == null
                || request.maxRows() < 1
                || request.maxRows() > 1000
                || request.timeoutSeconds() == null
                || request.timeoutSeconds() < 1
                || request.timeoutSeconds() > 30
                || request.parameters() == null
                || request.parameters().stream().anyMatch(java.util.Objects::isNull))
            throw new BusinessException(ErrorCode.BAD_REQUEST);
        var op = register(actor, source, request.requestId());
        String outcome = "QUERY_FAILED";
        int rows = 0;
        long started = System.nanoTime();
        try (var lease = locks.acquireQuery(source)) {
            var snapshot = transactions.read(() -> snapshot(actor, source));
            QueryPlan plan =
                    planner.planLazy(
                            QuerySql.withoutTerminator(
                                    request.sql(),
                                    DatabaseType.valueOf(snapshot.source().dbType())),
                            request.parameters().stream()
                                    .map(p -> new QueryPlan.Parameter(p.type(), p.value()))
                                    .toList(),
                            DatabaseType.valueOf(snapshot.source().dbType()),
                            snapshot.connection().type(),
                            snapshot.tables(),
                            identity -> materialize(actor, snapshot, identity));
            var data =
                    executor.execute(
                            snapshot.connection(),
                            plan,
                            request.maxRows(),
                            1048576,
                            request.timeoutSeconds(),
                            op.control());
            var response =
                    transactions.read(
                            () -> {
                                var current = sources.require(source);
                                if (!current.enabled()
                                        || !current.rowRevision()
                                                .equals(snapshot.source().rowRevision()))
                                    throw new BusinessException(ErrorCode.QUERY_STALE);
                                for (String key : plan.resourceKeys()) {
                                    var before = snapshot.objects().get(key);
                                    var object =
                                            permissions.object(actor, before.id(), "QUERY_EXECUTE");
                                    if (!key.equals(object.resourceKey())
                                            || !snapshot.fingerprints()
                                                    .get(key)
                                                    .equals(
                                                            config.fingerprint(
                                                                    current,
                                                                    object,
                                                                    config.select(object))))
                                        throw new BusinessException(ErrorCode.QUERY_STALE);
                                }
                                op.control().check();
                                return labeledResult(data, plan, snapshot);
                            });
            rows = data.rows().size();
            outcome = "OK";
            return response;
        } catch (CollectionException e) {
            outcome = e.code();
            throw SourceService.failure(e);
        } catch (BusinessException e) {
            outcome = e.code().name();
            throw e;
        } catch (Exception e) {
            LoggerFactory.getLogger(QueryService.class)
                    .warn(
                            "Query execution failed sourceId={} requestId={} failure={}",
                            source,
                            request.requestId(),
                            SafeDiagnostics.describe(e));
            throw new BusinessException(ErrorCode.QUERY_FAILED);
        } finally {
            active.remove(request.requestId(), op);
            String fingerprint = request.sql() == null ? "none" : codec.hash(request.sql());
            audit.record(
                    actor,
                    "QUERY_EXECUTE",
                    source,
                    outcome,
                    "fingerprint="
                            + fingerprint
                            + ";rows="
                            + rows
                            + ";durationMs="
                            + (System.nanoTime() - started) / 1000000);
        }
    }

    private Snapshot snapshot(long actor, long source) {
        var src = sources.require(source);
        if (!src.enabled()) throw new BusinessException(ErrorCode.SOURCE_DISABLED);
        var connection = config.connection(src);
        List<QueryTable> tables = new ArrayList<>();
        Map<String, MetaObjectRow> objects = new LinkedHashMap<>();
        Map<String, String> fingerprints = new LinkedHashMap<>();
        for (var object : catalog.queryable(actor, source)) {
            tables.add(
                    new QueryTable(
                            object.resourceKey(),
                            object.catalogName(),
                            object.schemaName(),
                            object.objectName(),
                            object.catalogName(),
                            object.schemaName(),
                            object.objectName(),
                            List.of()));
            objects.put(object.resourceKey(), object);
        }
        if (tables.isEmpty()) throw new BusinessException(ErrorCode.FORBIDDEN);
        return new Snapshot(
                src, connection, List.copyOf(tables), Map.copyOf(objects), fingerprints);
    }

    private QueryTable materialize(long actor, Snapshot snapshot, QueryTable identity) {
        try {
            return transactions.read(
                    () -> {
                        var source = sources.require(snapshot.source().id());
                        var object =
                                permissions.object(
                                        actor,
                                        snapshot.objects().get(identity.resourceKey()).id(),
                                        "QUERY_EXECUTE");
                        // Each lazy read and the final response are checked; no permission/rule
                        // cache crosses requests.
                        if (!source.enabled()
                                || !source.rowRevision().equals(snapshot.source().rowRevision())
                                || !object.structureHash()
                                        .equals(
                                                snapshot.objects()
                                                        .get(identity.resourceKey())
                                                        .structureHash()))
                            throw new BusinessException(ErrorCode.QUERY_STALE);
                        var selected = config.select(object);
                        var table = config.target(source, object, snapshot.connection(), selected);
                        snapshot.fingerprints()
                                .put(
                                        object.resourceKey(),
                                        config.fingerprint(source, object, selected));
                        return table;
                    });
        } catch (BusinessException e) {
            throw new CollectionException(e.code().name());
        }
    }

    public static QueryResult result(QueryData d) {
        return new QueryResult(
                d.columns().stream().map(c -> new QueryResult.Column(c.name(), c.type())).toList(),
                d.rows().stream()
                        .map(
                                r ->
                                        r.stream()
                                                .map(
                                                        c ->
                                                                new QueryResult.Cell(
                                                                        c.type(),
                                                                        c.value(),
                                                                        c.truncated()))
                                                .toList())
                        .toList(),
                d.truncated(),
                d.reason(),
                d.elapsedMillis());
    }

    private QueryResult labeledResult(QueryData data, QueryPlan plan, Snapshot snapshot) {
        var plain = result(data);
        if (plan.columnOrigins().size() != data.columns().size()) return plain;
        Map<String, Map<String, String>> labels = new LinkedHashMap<>();
        List<QueryResult.Column> columns = new ArrayList<>();
        for (int i = 0; i < data.columns().size(); i++) {
            var origin = plan.columnOrigins().get(i);
            String label = null;
            if (origin.resourceKey() != null
                    && plan.resourceKeys().contains(origin.resourceKey())) {
                var object = snapshot.objects().get(origin.resourceKey());
                var values =
                        labels.computeIfAbsent(
                                origin.resourceKey(),
                                key -> {
                                    Map<String, String> fields = new LinkedHashMap<>();
                                    var requested =
                                            plan.columnOrigins().stream()
                                                    .filter(o -> key.equals(o.resourceKey()))
                                                    .map(QueryPlan.ColumnOrigin::columnName)
                                                    .collect(Collectors.toSet());
                                    for (var column : metadata.columns(object.id()))
                                        if (requested.contains(column.name()))
                                            fields.put(
                                                    column.name(),
                                                    notes.dto(
                                                                    object,
                                                                    codec.columnKey(
                                                                            key, column.name()),
                                                                    column.comment())
                                                            .fieldLabel());
                                    return fields;
                                });
                label = values.get(origin.columnName());
            }
            var column = data.columns().get(i);
            columns.add(new QueryResult.Column(column.name(), column.type(), label));
        }
        return new QueryResult(
                List.copyOf(columns),
                plain.rows(),
                plain.truncated(),
                plain.truncationReason(),
                plain.elapsedMillis());
    }

    @PreDestroy
    public void close() {
        for (var operation : active.values()) operation.control().cancel("QUERY_CANCELLED");
    }
}
