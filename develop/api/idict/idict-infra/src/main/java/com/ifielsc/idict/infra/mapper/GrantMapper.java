// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.infra.mapper;

import com.ifielsc.idict.infra.entity.GrantRow;

import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface GrantMapper {
    List<GrantRow> forUser(long userId);

    List<GrantRow> forRole(long roleId);

    GrantRow find(long id);

    int insert(GrantRow row);

    int update(GrantRow row);

    int delete(long id);

    void touchRole(@Param("id") long id, @Param("now") LocalDateTime now);

    void touchSource(long id);

    void deleteRole(long id);

    void touchSourceRoles(long id);

    void touchRoleSources(long id);

    long countSource(long id);

    void deleteSource(long id);
}
