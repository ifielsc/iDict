// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.infra.mapper;

import com.ifielsc.idict.infra.entity.RoleRow;

import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface RoleMapper {
    RoleRow selectById(@Param("id") long id);

    RoleRow selectByCode(@Param("code") String code);

    long count(@Param("term") String term);

    List<RoleRow> selectPage(
            @Param("term") String term, @Param("offset") int offset, @Param("limit") int limit);

    int insert(RoleRow row);

    int update(RoleRow row);

    int delete(@Param("id") long id);

    long countReferences(@Param("id") long id);
}
