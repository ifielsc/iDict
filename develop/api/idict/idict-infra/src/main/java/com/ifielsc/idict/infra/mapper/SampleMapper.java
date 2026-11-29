// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.infra.mapper;

import com.ifielsc.idict.infra.entity.ReadAccountRow;
import com.ifielsc.idict.infra.entity.SampleConfigRow;
import com.ifielsc.idict.infra.entity.SampleRow;
import com.ifielsc.idict.infra.entity.SampleRuleRow;

import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface SampleMapper {
    SampleConfigRow config(long source);

    int insertConfig(SampleConfigRow row);

    int updateConfig(SampleConfigRow row);

    ReadAccountRow account(long source);

    int insertAccount(ReadAccountRow row);

    int deleteAccount(long source);

    List<SampleRuleRow> rules(long source);

    SampleRuleRow rule(long id);

    int insertRule(SampleRuleRow row);

    int updateRule(SampleRuleRow row);

    int deleteRule(long id);

    List<SampleRow> samples(long source);

    SampleRow sample(@Param("source") long source, @Param("key") String key);

    int insertSample(SampleRow row);

    int updateSample(SampleRow row);

    int sampleFailure(
            @Param("source") long source, @Param("key") String key, @Param("code") String code);

    int invalidate(@Param("source") long source, @Param("key") String key);

    int clearPayload(@Param("id") long id, @Param("payload") String payload);

    int deleteSamples(long source);

    int deleteConfig(long source);
}
