// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.catalog;

import com.ifielsc.idict.common.SafeDiagnostics;
import com.ifielsc.idict.contract.catalog.OverviewDTO;
import com.ifielsc.idict.core.permission.PermissionService;
import com.ifielsc.idict.core.sample.SampleConfiguration;
import com.ifielsc.idict.core.source.SourceService;
import com.ifielsc.idict.core.support.ManagementTransactions;
import com.ifielsc.idict.core.support.ManagementValues;
import com.ifielsc.idict.infra.entity.MetaObjectRow;
import com.ifielsc.idict.infra.mapper.MetadataMapper;
import com.ifielsc.idict.infra.mapper.OverviewMapper;
import com.ifielsc.idict.infra.sample.RedisSamplePayloads;

import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;

/** Administrative summary of current platform records; never queries a source or sample values. */
@Service
public class OverviewService {
    private final OverviewMapper mapper;
    private final MetadataMapper metadata;
    private final SourceService sources;
    private final SampleConfiguration samples;
    private final RedisSamplePayloads redis;
    private final PermissionService permissions;
    private final ManagementTransactions transactions;

    public OverviewService(
            OverviewMapper mapper,
            MetadataMapper metadata,
            SourceService sources,
            SampleConfiguration samples,
            RedisSamplePayloads redis,
            PermissionService permissions,
            ManagementTransactions transactions) {
        this.mapper = mapper;
        this.metadata = metadata;
        this.sources = sources;
        this.samples = samples;
        this.redis = redis;
        this.permissions = permissions;
        this.transactions = transactions;
    }

    private record Snapshot(
            OverviewMapper.Counts counts,
            List<OverviewDTO.Source> sources,
            List<OverviewDTO.Task> recent,
            List<OverviewDTO.Task> attention,
            List<OverviewMapper.Sample> samples,
            long eligible) {}

    public OverviewDTO read(long actor) {
        var snapshot =
                transactions.read(
                        () -> {
                            // The management workspace is reserved for enabled built-in system
                            // administrators.
                            permissions.require(actor, "SYSTEM_MANAGE", null);
                            var counts = mapper.counts();
                            var sourceRows =
                                    mapper.sources().stream()
                                            .map(
                                                    s ->
                                                            new OverviewDTO.Source(
                                                                    s.id().toString(),
                                                                    s.name(),
                                                                    s.uncategorizedCount()))
                                            .toList();
                            var stored = mapper.samples();
                            var objects = new HashMap<Long, MetaObjectRow>();
                            for (int i = 0; i < stored.size(); i += 500)
                                for (var object :
                                        metadata.byIds(
                                                stored
                                                        .subList(
                                                                i, Math.min(i + 500, stored.size()))
                                                        .stream()
                                                        .map(OverviewMapper.Sample::objectId)
                                                        .toList()))
                                    objects.put(object.id(), object);
                            var rules = new HashMap<Long, SampleConfiguration.RuleSnapshot>();
                            var candidates =
                                    stored.stream()
                                            .filter(
                                                    s -> {
                                                        var object = objects.get(s.objectId());
                                                        if (object == null) return false;
                                                        var ruleSnapshot =
                                                                rules.computeIfAbsent(
                                                                        s.sourceId(),
                                                                        id ->
                                                                                samples.snapshot(
                                                                                        sources
                                                                                                .require(
                                                                                                        id)));
                                                        var selected = ruleSnapshot.select(object);
                                                        return selected != null
                                                                && s.ruleHash()
                                                                        .equals(
                                                                                ruleSnapshot
                                                                                        .fingerprint(
                                                                                                object,
                                                                                                selected));
                                                    })
                                            .toList();
                            // Materialized views are counted as views but are not currently
                            // sample-collection targets.
                            long eligible = counts.tableCount() + mapper.sampleViewCount();
                            return new Snapshot(
                                    counts,
                                    sourceRows,
                                    mapper.recentTasks().stream().map(this::task).toList(),
                                    mapper.attentionTasks().stream().map(this::task).toList(),
                                    candidates,
                                    eligible);
                        });
        long collected =
                snapshot.samples().stream().filter(s -> !"REDIS".equals(s.storeType())).count();
        var references =
                snapshot.samples().stream()
                        .filter(s -> "REDIS".equals(s.storeType()))
                        .map(s -> new RedisSamplePayloads.Reference(s.sourceId(), s.reference()))
                        .toList();
        if (!references.isEmpty()) {
            try {
                collected += redis.countExisting(references);
            } catch (RuntimeException unavailable) {
                LoggerFactory.getLogger(OverviewService.class)
                        .warn(
                                "Sample coverage unavailable failure={}",
                                SafeDiagnostics.describe(unavailable));
            }
        }
        // Do not retain the single-instance transaction while waiting for a sample store.
        permissions.require(actor, "SYSTEM_MANAGE", null);
        var c = snapshot.counts();
        return new OverviewDTO(
                snapshot.sources().size(),
                c.tableCount(),
                c.viewCount(),
                c.fieldCount(),
                collected,
                snapshot.eligible(),
                snapshot.sources().stream().mapToLong(OverviewDTO.Source::uncategorizedCount).sum(),
                snapshot.sources(),
                snapshot.recent(),
                snapshot.attention());
    }

    private OverviewDTO.Task task(OverviewMapper.Task row) {
        return new OverviewDTO.Task(
                row.id().toString(),
                row.sourceId().toString(),
                row.sourceName(),
                row.taskType(),
                row.status(),
                row.finishedAt() == null ? null : ManagementValues.time(row.finishedAt()));
    }
}
