// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.infra.mapper;

import com.ifielsc.idict.infra.entity.RoleRow;
import com.ifielsc.idict.infra.entity.UserRow;

import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface UserMapper {
    UserRow selectByLogin(@Param("login") String login);

    UserRow selectById(@Param("id") long id);

    UserRow selectCredentials(@Param("id") long id);

    long count(
            @Param("term") String term,
            @Param("enabled") Boolean enabled,
            @Param("role") Long role);

    List<UserRow> selectPage(
            @Param("term") String term,
            @Param("enabled") Boolean enabled,
            @Param("role") Long role,
            @Param("offset") int offset,
            @Param("limit") int limit);

    List<RoleRow> selectRoles(@Param("id") long id);

    int insert(UserRow row);

    int update(UserRow row);

    int updatePassword(
            @Param("id") long id,
            @Param("hash") String hash,
            @Param("revision") long revision,
            @Param("now") LocalDateTime now);

    int updateProfile(UserRow row);

    int delete(@Param("id") long id);

    int deleteRoles(@Param("id") long id);

    int insertRole(@Param("id") long id, @Param("roleId") long roleId);

    int updateLocale(
            @Param("id") long id, @Param("locale") String locale, @Param("now") LocalDateTime now);

    long countAdministrators();
}
