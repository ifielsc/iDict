// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.sample;

import com.ifielsc.idict.common.BusinessException;
import com.ifielsc.idict.common.ErrorCode;
import com.ifielsc.idict.contract.sample.QueryResult;
import com.ifielsc.idict.contract.sample.SampleDTO;
import com.ifielsc.idict.core.catalog.MetadataCodec;
import com.ifielsc.idict.core.source.SourceExtension;
import com.ifielsc.idict.core.support.IdAllocator;
import com.ifielsc.idict.core.support.ManagementTransactions;
import com.ifielsc.idict.core.support.ManagementValues;
import com.ifielsc.idict.infra.entity.MetaObjectRow;
import com.ifielsc.idict.infra.entity.SampleRow;
import com.ifielsc.idict.infra.mapper.SampleMapper;
import com.ifielsc.idict.infra.sample.RedisSamplePayloads;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class SampleStorage
        implements SourceExtension, com.ifielsc.idict.core.source.SourceConfigurationListener {
    @Override
    public void sourceUpdated(long sourceId) {
        invalidate(sourceId);
    }

    private final SampleMapper mapper;
    private final RedisSamplePayloads redis;
    private final MetadataCodec codec;
    private final Clock clock;
    private final ManagementTransactions transactions;
    private final IdAllocator ids;
    private final Map<Long, List<String>> deletedKeys = new ConcurrentHashMap<>();

    public SampleStorage(
            SampleMapper mapper,
            RedisSamplePayloads redis,
            MetadataCodec codec,
            Clock clock,
            ManagementTransactions transactions,
            IdAllocator ids) {
        this.mapper = mapper;
        this.redis = redis;
        this.codec = codec;
        this.clock = clock;
        this.transactions = transactions;
        this.ids = ids;
    }

    public SampleDTO read(MetaObjectRow object, String hash) {
        SampleRow row = mapper.sample(object.sourceId(), object.resourceKey());
        if (row == null) return new SampleDTO("NOT_COLLECTED", null, null, null);
        String sampled = ManagementValues.time(row.sampledAt());
        if (row.status().equals("FAILED"))
            return new SampleDTO("FAILED", null, row.errorCode(), null);
        if (!row.status().equals("VALID")
                || !row.schemaHash().equals(object.structureHash())
                || !row.ruleHash().equals(hash))
            return new SampleDTO("INVALID", sampled, row.errorCode(), null);
        String payload;
        try {
            payload =
                    row.storeType().equals("REDIS")
                            ? redis.read(object.sourceId(), row.payload())
                            : row.payload();
        } catch (Exception e) {
            return new SampleDTO("UNAVAILABLE", sampled, "SAMPLE_STORAGE_UNAVAILABLE", null);
        }
        if (payload == null)
            return new SampleDTO("UNAVAILABLE", sampled, "SAMPLE_STORAGE_UNAVAILABLE", null);
        try {
            if (payload.length() > 2 * 1024 * 1024) throw new IllegalArgumentException();
            QueryResult value = codec.read(payload, QueryResult.class);
            if (value == null
                    || value.rows() == null
                    || value.columns() == null
                    || value.columns().size() > 200
                    || value.rows().size() > 1000
                    || value.rows().size() != row.rowCount()
                    || value.columns().stream()
                            .anyMatch(c -> c == null || c.name() == null || c.type() == null)
                    || value.rows().stream()
                            .anyMatch(
                                    r ->
                                            r == null
                                                    || r.size() != value.columns().size()
                                                    || r.stream()
                                                            .anyMatch(
                                                                    c ->
                                                                            c == null
                                                                                    || c.type()
                                                                                            == null
                                                                                    || !c.type()
                                                                                                    .equals(
                                                                                                            "NULL")
                                                                                            && c
                                                                                                            .value()
                                                                                                    == null)))
                throw new IllegalArgumentException();
            return new SampleDTO(
                    row.errorCode() == null ? "READY" : "STALE", sampled, row.errorCode(), value);
        } catch (Exception e) {
            return new SampleDTO("INVALID", sampled, "SAMPLE_STORAGE_UNAVAILABLE", null);
        }
    }

    public boolean replace(MetaObjectRow object, String hash, String store, QueryResult result) {
        String body = codec.write(result), payload = body;
        SampleRow old = mapper.sample(object.sourceId(), object.resourceKey());
        try {
            if (store.equals("REDIS"))
                payload = redis.write(object.sourceId(), object.resourceKey(), body);
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.SAMPLE_STORAGE_UNAVAILABLE);
        }
        String reference = payload;
        try {
            transactions.execute(
                    () -> {
                        var now = LocalDateTime.now(clock);
                        SampleRow row =
                                new SampleRow(
                                        old == null ? ids.next("sample") : old.id(),
                                        object.sourceId(),
                                        object.resourceKey(),
                                        store,
                                        object.structureHash(),
                                        hash,
                                        now,
                                        result.rows().size(),
                                        "VALID",
                                        reference,
                                        null);
                        if (old == null) mapper.insertSample(row);
                        else mapper.updateSample(row);
                        return null;
                    });
        } catch (RuntimeException e) {
            if (store.equals("REDIS")) cleanup(object.sourceId(), reference);
            throw e;
        }
        return old == null
                || !old.storeType().equals("REDIS")
                || old.payload() == null
                || cleanup(old.sourceId(), old.payload());
    }

    public boolean cleanupInvalid(long source) {
        boolean complete = true;
        for (var row : mapper.samples(source))
            if (row.status().equals("INVALID")
                    && row.storeType().equals("REDIS")
                    && row.payload() != null) {
                if (cleanup(source, row.payload()))
                    transactions.execute(() -> mapper.clearPayload(row.id(), row.payload()));
                else complete = false;
            }
        return complete;
    }

    private boolean cleanup(long source, String key) {
        try {
            redis.delete(source, key);
            return true;
        } catch (Exception e) {
            org.slf4j.LoggerFactory.getLogger(SampleStorage.class)
                    .warn(
                            "Sample cleanup incomplete sourceId={} ownedKey={} causeType={}",
                            source,
                            key,
                            e.getClass().getSimpleName());
            return false;
        }
    }

    public void failed(MetaObjectRow object, String hash, String store, String error) {
        transactions.execute(
                () -> {
                    var old = mapper.sample(object.sourceId(), object.resourceKey());
                    if (old == null) {
                        var now = LocalDateTime.now(clock);
                        mapper.insertSample(
                                new SampleRow(
                                        ids.next("sample"),
                                        object.sourceId(),
                                        object.resourceKey(),
                                        store,
                                        object.structureHash(),
                                        hash,
                                        now,
                                        0,
                                        "FAILED",
                                        null,
                                        error));
                    } else {
                        if (!old.schemaHash().equals(object.structureHash())
                                || !old.ruleHash().equals(hash))
                            mapper.invalidate(object.sourceId(), object.resourceKey());
                        mapper.sampleFailure(object.sourceId(), object.resourceKey(), error);
                    }
                    return null;
                });
    }

    public void invalidate(long source) {
        mapper.invalidate(source, null);
    }

    @Override
    public void invalidateInTransaction(long source, Set<String> keys) {
        for (String key : keys) mapper.invalidate(source, key);
    }

    @Override
    public Map<String, Long> deletionCounts(long source) {
        return Map.of(
                "samples",
                (long) mapper.samples(source).size(),
                "sampleConfigurations",
                mapper.config(source) == null ? 0L : 1L,
                "connections",
                mapper.account(source) == null ? 0L : 1L);
    }

    @Override
    public void deleteInTransaction(long source) {
        deletedKeys.put(
                source,
                mapper.samples(source).stream()
                        .filter(r -> r.storeType().equals("REDIS") && r.payload() != null)
                        .map(SampleRow::payload)
                        .toList());
        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {
                    @Override
                    public void afterCompletion(int status) {
                        if (status != STATUS_COMMITTED) deletedKeys.remove(source);
                    }
                });
        mapper.deleteSamples(source);
        mapper.deleteConfig(source);
        mapper.deleteAccount(source);
    }

    @Override
    public void cleanupExternal(long source) {
        var keys = deletedKeys.remove(source);
        boolean complete = true;
        if (keys != null) for (var key : keys) if (!cleanup(source, key)) complete = false;
        if (!complete) throw new BusinessException(ErrorCode.SAMPLE_STORAGE_UNAVAILABLE);
    }
}
