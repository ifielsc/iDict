// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.infra.mapper;

import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

public interface IdMapper {
    @Update("UPDATE ifd_id_alloc SET next_value = next_value + 1 WHERE entity_key = #{key}")
    int increment(@Param("key") String key);

    @Select("SELECT next_value - 1 FROM ifd_id_alloc WHERE entity_key = #{key}")
    Long current(@Param("key") String key);
}
