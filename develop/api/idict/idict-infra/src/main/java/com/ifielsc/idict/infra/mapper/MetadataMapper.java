// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.infra.mapper;

import com.ifielsc.idict.infra.entity.ColumnRow;
import com.ifielsc.idict.infra.entity.ConstraintRow;
import com.ifielsc.idict.infra.entity.IndexRow;
import com.ifielsc.idict.infra.entity.MetaObjectRow;
import com.ifielsc.idict.spi.MetadataSnapshot;

import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface MetadataMapper {
    List<MetaObjectRow> all(long sourceId);

    MetaObjectRow find(long id);

    MetaObjectRow findResource(@Param("source") long source, @Param("key") String key);

    List<MetaObjectRow> byIds(@Param("ids") List<Long> ids);

    long count(
            @Param("sourceId") long sourceId,
            @Param("kind") String kind,
            @Param("term") String term);

    List<MetaObjectRow> page(
            @Param("sourceId") long sourceId,
            @Param("kind") String kind,
            @Param("term") String term,
            @Param("offset") int offset,
            @Param("limit") int limit);

    int insert(MetaObjectRow row);

    int update(MetaObjectRow row);

    int delete(long id);

    List<ColumnRow> columns(long objectId);

    List<ConstraintRow> constraints(long objectId);

    List<MetadataSnapshot.ConstraintColumn> constraintColumns(long parentId);

    List<IndexRow> indexes(long objectId);

    List<MetadataSnapshot.IndexColumn> indexColumns(long parentId);

    List<MetadataSnapshot.Parameter> parameters(long objectId);

    List<MetadataSnapshot.Dependency> dependencies(long objectId);

    void insertColumn(
            @Param("id") long id,
            @Param("objectId") long objectId,
            @Param("key") String key,
            @Param("row") MetadataSnapshot.Column row,
            @Param("properties") String properties);

    void insertConstraint(
            @Param("id") long id,
            @Param("objectId") long objectId,
            @Param("row") MetadataSnapshot.Constraint row,
            @Param("reference") String reference);

    void insertConstraintColumn(
            @Param("id") long id,
            @Param("parentId") long parentId,
            @Param("row") MetadataSnapshot.ConstraintColumn row);

    void insertIndex(
            @Param("id") long id,
            @Param("objectId") long objectId,
            @Param("row") MetadataSnapshot.Index row,
            @Param("properties") String properties);

    void insertIndexColumn(
            @Param("id") long id,
            @Param("parentId") long parentId,
            @Param("row") MetadataSnapshot.IndexColumn row);

    void insertParameter(
            @Param("id") long id,
            @Param("objectId") long objectId,
            @Param("row") MetadataSnapshot.Parameter row);

    void insertDependency(
            @Param("id") long id,
            @Param("objectId") long objectId,
            @Param("row") MetadataSnapshot.Dependency row);

    void deleteColumns(long objectId);

    void deleteConstraints(long objectId);

    void deleteIndexes(long objectId);

    void deleteParameters(long objectId);

    void deleteDependencies(long objectId);

    long columnCount(long sourceId);
}
