// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.catalog;

import com.ifielsc.idict.common.BusinessException;
import com.ifielsc.idict.common.ErrorCode;
import com.ifielsc.idict.common.PageResult;
import com.ifielsc.idict.contract.catalog.ObjectDetail;
import com.ifielsc.idict.contract.catalog.ObjectSummary;
import com.ifielsc.idict.core.support.IdAllocator;
import com.ifielsc.idict.core.support.ManagementTransactions;
import com.ifielsc.idict.core.support.ManagementValues;
import com.ifielsc.idict.infra.entity.MetaObjectRow;
import com.ifielsc.idict.infra.mapper.MetadataMapper;
import com.ifielsc.idict.spi.MetadataSnapshot;
import com.ifielsc.idict.spi.ObjectIdentity;

import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class MetadataStore {
    private final MetadataMapper mapper;
    private final com.ifielsc.idict.infra.mapper.CatalogMapper catalogMapper;
    private final MetadataCodec codec;
    private final IdAllocator ids;
    private final ManagementTransactions transactions;

    public MetadataStore(
            MetadataMapper mapper,
            com.ifielsc.idict.infra.mapper.CatalogMapper catalogMapper,
            MetadataCodec codec,
            IdAllocator ids,
            ManagementTransactions transactions) {
        this.mapper = mapper;
        this.catalogMapper = catalogMapper;
        this.codec = codec;
        this.ids = ids;
        this.transactions = transactions;
    }

    public PageResult<ObjectSummary> queryPage(
            long sourceId, String kind, String keywords, int page, int size) {
        if (kind != null
                && !List.of(
                                "TABLE",
                                "VIEW",
                                "TRIGGER",
                                "FUNCTION",
                                "PROCEDURE",
                                "MATERIALIZED_VIEW",
                                "SEQUENCE",
                                "PACKAGE",
                                "PACKAGE_BODY",
                                "TYPE")
                        .contains(kind)) throw new BusinessException(ErrorCode.BAD_REQUEST);
        int offset = ManagementValues.offset(page, size);
        String term = ManagementValues.term(keywords);
        return transactions.execute(
                () ->
                        new PageResult<>(
                                mapper.page(sourceId, kind, term, offset, size).stream()
                                        .map(this::summary)
                                        .toList(),
                                mapper.count(sourceId, kind, term),
                                page,
                                size));
    }

    public ObjectDetail getDetail(long id) {
        return transactions.execute(
                () -> {
                    MetaObjectRow row = mapper.find(id);
                    if (row == null) throw new BusinessException(ErrorCode.NOT_FOUND);
                    return new ObjectDetail(
                            summary(row),
                            codec.read(codec.write(structure(row)), ObjectDetail.Definition.class));
                });
    }

    public MetadataSnapshot.DbObject structure(MetaObjectRow row) {
        return new MetadataSnapshot.DbObject(
                new ObjectIdentity(
                        row.catalogName(),
                        row.schemaName(),
                        row.objectType(),
                        row.objectName(),
                        row.routineSignature()),
                row.sourceComment(),
                row.definitionText(),
                row.definitionStatus(),
                codec.properties(row.propertiesJson()),
                mapper.columns(row.id()).stream()
                        .map(
                                c ->
                                        new MetadataSnapshot.Column(
                                                c.name(),
                                                c.ordinal(),
                                                c.rawType(),
                                                c.normalizedType(),
                                                c.length(),
                                                c.precision(),
                                                c.scale(),
                                                c.nullable(),
                                                c.defaultExpr(),
                                                c.identityExpr(),
                                                c.comment(),
                                                codec.properties(c.propertiesJson())))
                        .toList(),
                mapper.constraints(row.id()).stream()
                        .map(
                                c ->
                                        new MetadataSnapshot.Constraint(
                                                c.name(),
                                                c.kind(),
                                                c.expression(),
                                                codec.read(c.referenceJson(), ObjectIdentity.class),
                                                c.updateRule(),
                                                c.deleteRule(),
                                                mapper.constraintColumns(c.id())))
                        .toList(),
                mapper.indexes(row.id()).stream()
                        .map(
                                i ->
                                        new MetadataSnapshot.Index(
                                                i.name(),
                                                i.uniqueFlag(),
                                                i.method(),
                                                i.predicate(),
                                                codec.properties(i.propertiesJson()),
                                                mapper.indexColumns(i.id())))
                        .toList(),
                mapper.parameters(row.id()),
                mapper.dependencies(row.id()));
    }

    public void save(
            long sourceId,
            MetadataSnapshot.DbObject object,
            MetaObjectRow previous,
            LocalDateTime now) {
        long id = previous == null ? ids.next("object") : previous.id();
        var identity = object.identity();
        String key = codec.key(sourceId, identity);
        MetaObjectRow row =
                new MetaObjectRow(
                        id,
                        sourceId,
                        key,
                        codec.identity(sourceId, identity),
                        identity.catalog(),
                        identity.schema(),
                        identity.objectType(),
                        identity.objectName(),
                        identity.routineSignature(),
                        object.comment(),
                        object.definition(),
                        object.definitionStatus(),
                        codec.fingerprint(object),
                        codec.write(object.properties()),
                        now);
        if (previous == null) mapper.insert(row);
        else {
            mapper.update(row);
            mapper.deleteColumns(id);
            mapper.deleteConstraints(id);
            mapper.deleteIndexes(id);
            mapper.deleteParameters(id);
            mapper.deleteDependencies(id);
        }
        catalogMapper.schemaKey(
                id,
                codec.hash(
                        codec.write(
                                java.util.Arrays.asList(identity.catalog(), identity.schema()))));
        for (var c : object.columns())
            mapper.insertColumn(
                    ids.next("part"),
                    id,
                    codec.columnKey(key, c.name()),
                    c,
                    codec.write(c.properties()));
        for (var c : object.constraints()) {
            long parent = ids.next("part");
            mapper.insertConstraint(
                    parent, id, c, c.reference() == null ? null : codec.write(c.reference()));
            for (var p : c.columns()) mapper.insertConstraintColumn(ids.next("part"), parent, p);
        }
        for (var i : object.indexes()) {
            long parent = ids.next("part");
            mapper.insertIndex(parent, id, i, codec.write(i.properties()));
            for (var p : i.columns()) mapper.insertIndexColumn(ids.next("part"), parent, p);
        }
        for (var p : object.parameters()) mapper.insertParameter(ids.next("part"), id, p);
        for (var d : object.dependencies()) mapper.insertDependency(ids.next("part"), id, d);
    }

    public void initializeSchemaKeys() {
        transactions.execute(
                () -> {
                    for (var source : catalogMapper.allSources())
                        for (var row : mapper.all(source.id()))
                            catalogMapper.schemaKey(
                                    row.id(),
                                    codec.hash(
                                            codec.write(
                                                    java.util.Arrays.asList(
                                                            row.catalogName(), row.schemaName()))));
                    return null;
                });
    }

    private ObjectSummary summary(MetaObjectRow row) {
        return new ObjectSummary(
                row.id().toString(),
                row.sourceId().toString(),
                row.resourceKey(),
                row.catalogName(),
                row.schemaName(),
                row.objectType(),
                row.objectName(),
                row.routineSignature(),
                row.sourceComment(),
                row.definitionStatus(),
                ManagementValues.time(row.updatedAt()));
    }
}
