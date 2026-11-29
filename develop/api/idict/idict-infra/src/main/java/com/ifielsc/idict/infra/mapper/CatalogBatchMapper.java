// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.infra.mapper;

import com.ifielsc.idict.infra.entity.AssignmentRow;
import com.ifielsc.idict.infra.entity.NoteRow;
import com.ifielsc.idict.infra.entity.SearchFieldRow;

import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface CatalogBatchMapper {
    List<NoteRow> objectNotes(
            @Param("ids") List<Long> ids, @Param("descriptions") boolean descriptions);

    List<AssignmentRow> assignments(@Param("ids") List<Long> ids);

    List<SearchFieldRow> searchFields(@Param("ids") List<Long> ids);
}
