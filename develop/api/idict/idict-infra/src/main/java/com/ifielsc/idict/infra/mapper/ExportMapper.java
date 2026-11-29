// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.infra.mapper;

import com.ifielsc.idict.infra.entity.ExportRow;

import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface ExportMapper {
    ExportRow find(long id);

    List<ExportRow> forUser(long actor);

    List<ExportRow> forSource(long source);

    List<ExportRow> expired(LocalDateTime now);

    void insert(ExportRow row);

    void link(@Param("id") long id, @Param("source") long source);

    int finish(
            @Param("id") long id,
            @Param("status") String status,
            @Param("error") String error,
            @Param("now") LocalDateTime now);

    void removeLinks(long id);

    int finishSql(
            @Param("id") long id,
            @Param("status") String status,
            @Param("error") String error,
            @Param("manifest") String manifest,
            @Param("now") LocalDateTime now);

    int finishDocument(
            @Param("id") long id,
            @Param("manifest") String manifest,
            @Param("now") LocalDateTime now);

    void remove(long id);

    void interrupt(LocalDateTime now);
}
