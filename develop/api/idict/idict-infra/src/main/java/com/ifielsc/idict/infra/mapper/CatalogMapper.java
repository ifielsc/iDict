// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.infra.mapper;

import com.ifielsc.idict.infra.entity.MetaObjectRow;
import com.ifielsc.idict.infra.entity.SourceRow;

import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface CatalogMapper {
    record Query(
            long actor,
            Long source,
            String kind,
            String term,
            Long category,
            boolean uncategorized,
            int offset,
            int limit,
            boolean portal,
            boolean includeDescendants) {
        public Query(
                long actor,
                Long source,
                String kind,
                String term,
                Long category,
                boolean uncategorized,
                int offset,
                int limit,
                boolean portal) {
            this(actor, source, kind, term, category, uncategorized, offset, limit, portal, false);
        }

        public Query(
                long actor,
                Long source,
                String kind,
                String term,
                Long category,
                boolean uncategorized,
                int offset,
                int limit) {
            this(actor, source, kind, term, category, uncategorized, offset, limit, false);
        }
    }

    record ExportQuery(
            long actor,
            long source,
            String kind,
            String term,
            String action,
            boolean includeHidden,
            int offset,
            int limit) {}

    List<MetaObjectRow> exportPage(ExportQuery query);

    List<MetaObjectRow> exportVisible(ExportQuery query);

    long exportCount(ExportQuery query);

    List<MetaObjectRow> page(Query query);

    List<MetaObjectRow> visible(Query query);

    long count(Query query);

    record KindCount(String objectType, long objectCount) {}

    List<KindCount> countByKind(Query query);

    List<SourceRow> managedSources(@Param("actor") long actor, @Param("term") String term);

    List<MetaObjectRow> queryable(@Param("actor") long actor, @Param("source") long source);

    long queryableCount(@Param("actor") long actor, @Param("source") long source);

    long exportableCount(
            @Param("actor") long actor,
            @Param("source") long source,
            @Param("action") String action);

    List<SourceRow> publicSources(long actor);

    List<SourceRow> allSources();

    void schemaKey(@Param("id") long id, @Param("key") String key);
}
