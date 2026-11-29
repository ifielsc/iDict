// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.infra.mapper;

import com.ifielsc.idict.infra.entity.TaskRow;

import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface TaskMapper {
    TaskRow find(long id);

    List<TaskRow> page(
            @Param("sourceId") long sourceId,
            @Param("offset") int offset,
            @Param("limit") int limit);

    long count(long sourceId);

    int insert(TaskRow row);

    int finish(TaskRow row);

    int warning(
            @Param("id") long id, @Param("code") String code, @Param("reference") String reference);

    int interrupt(LocalDateTime now);

    int progress(
            @Param("id") long id,
            @Param("total") int total,
            @Param("success") int success,
            @Param("failure") int failure);
}
