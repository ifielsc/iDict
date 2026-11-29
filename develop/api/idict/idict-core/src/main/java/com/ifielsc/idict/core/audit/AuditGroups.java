// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.audit;

import com.ifielsc.idict.common.BusinessException;
import com.ifielsc.idict.common.ErrorCode;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/** Group filters use bound code lists before database count and pagination. */
public final class AuditGroups {
    private AuditGroups() {}

    private static final Map<String, List<String>> ACTIONS =
            Map.of(
                    "SECURITY",
                            List.of(
                                    "LOGIN_SUCCESS",
                                    "LOGIN_FAILURE",
                                    "LOGIN_THROTTLED",
                                    "LOGOUT",
                                    "ACCESS_DENIED"),
                    "IDENTITY",
                            List.of(
                                    "USER_CREATE",
                                    "USER_UPDATE",
                                    "USER_DELETE",
                                    "USER_PROFILE_UPDATE",
                                    "USER_PASSWORD_SET",
                                    "USER_PASSWORD_CHANGE",
                                    "ROLE_CREATE",
                                    "ROLE_UPDATE",
                                    "ROLE_DELETE",
                                    "GRANT_CREATE",
                                    "GRANT_UPDATE",
                                    "GRANT_DELETE",
                                    "GRANT_BATCH_CREATE",
                                    "GRANT_BATCH_UPDATE",
                                    "GRANT_BATCH_DELETE"),
                    "SOURCE",
                            List.of(
                                    "SOURCE_CREATE",
                                    "SOURCE_UPDATE",
                                    "SOURCE_DELETE",
                                    "SOURCE_DELETE_CLEANUP_FAILED"),
                    "COLLECTION",
                            List.of(
                                    "METADATA_SYNC_START",
                                    "METADATA_SYNC_FINISH",
                                    "SAMPLE_SYNC",
                                    "SAMPLE_CONFIG_UPDATE",
                                    "SAMPLE_RULE_CREATE",
                                    "SAMPLE_RULE_UPDATE",
                                    "SAMPLE_RULE_DELETE",
                                    "SCHEDULE_CREATE",
                                    "SCHEDULE_UPDATE",
                                    "SCHEDULE_DELETE"),
                    "OUTPUT",
                            List.of(
                                    "QUERY_EXECUTE",
                                    "EXPORT_CREATE",
                                    "EXPORT_FINISH",
                                    "EXPORT_DOWNLOAD"));
    private static final Map<String, List<String>> RESULTS =
            Map.of(
                    "SUCCESS", List.of("OK", "SUCCESS"),
                    "ATTENTION", List.of("PARTIAL_SUCCESS", "SUCCESS_WITH_WARNINGS"),
                    "FAILED",
                            Stream.concat(
                                            Stream.of("FAILED", "CANCELLED", "INTERRUPTED"),
                                            Arrays.stream(ErrorCode.values()).map(Enum::name))
                                    .distinct()
                                    .toList());

    public static List<String> actions(String group) {
        return codes(ACTIONS, group);
    }

    public static List<String> results(String group) {
        return codes(RESULTS, group);
    }

    private static List<String> codes(Map<String, List<String>> groups, String group) {
        if (group == null || group.isBlank()) return List.of();
        if ("OTHER".equals(group))
            return groups.values().stream().flatMap(List::stream).sorted().toList();
        var values = groups.get(group);
        if (values == null) throw new BusinessException(ErrorCode.BAD_REQUEST);
        return values;
    }

    public static String resultGroup(String code) {
        return RESULTS.entrySet().stream()
                .filter(e -> e.getValue().contains(code))
                .map(Map.Entry::getKey)
                .findFirst()
                .orElse("OTHER");
    }
}
