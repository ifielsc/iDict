// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.infra.mapper;

import com.ifielsc.idict.infra.entity.AuditRow;

import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface AuditMapper {
    record Filter(
            LocalDateTime from,
            LocalDateTime until,
            String actor,
            String action,
            String result,
            Long source,
            String target,
            List<String> actions,
            boolean otherAction,
            List<String> results,
            boolean otherResult) {}

    record Target(Long sourceId, String targetName) {}

    int insert(AuditRow row);

    AuditRow find(@Param("id") long id);

    List<AuditRow> page(
            @Param("filter") Filter filter, @Param("offset") int offset, @Param("limit") int limit);

    long count(@Param("filter") Filter filter);

    String actorName(@Param("id") long id);

    String sourceName(@Param("id") long id);

    Target target(@Param("type") String type, @Param("id") long id);
}
