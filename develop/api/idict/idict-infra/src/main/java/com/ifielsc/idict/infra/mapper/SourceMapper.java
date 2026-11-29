// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.infra.mapper;

import com.ifielsc.idict.infra.entity.SourceRow;

import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface SourceMapper {
    SourceRow find(long id);

    List<SourceRow> page(
            @Param("term") String term, @Param("offset") int offset, @Param("limit") int limit);

    long count(@Param("term") String term);

    int insert(SourceRow row);

    int insertConnection(@Param("row") SourceRow row, @Param("connectionId") long connectionId);

    int update(SourceRow row);

    int updateConnection(SourceRow row);

    int touch(@Param("id") long id, @Param("now") LocalDateTime now);

    int delete(long id);
}
