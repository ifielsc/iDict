// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.infra.mapper;

import com.ifielsc.idict.infra.entity.ScheduleRow;

import java.util.List;

public interface ScheduleMapper {
    List<ScheduleRow> all();

    List<ScheduleRow> source(long source);

    ScheduleRow find(long id);

    int insert(ScheduleRow row);

    int update(ScheduleRow row);

    int delete(long id);

    int deleteSource(long source);
}
