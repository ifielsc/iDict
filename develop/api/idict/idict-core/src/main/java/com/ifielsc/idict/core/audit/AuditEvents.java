// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.audit;

import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Persist stable event identifiers; target types describe the actual ID used by each event. */
public final class AuditEvents {
    private AuditEvents() {}

    private static final Map<String, Set<String>> TARGETS =
            Map.ofEntries(
                    Map.entry("ACTION", Set.of("ACCESS_DENIED")),
                    Map.entry("AUTH", Set.of("LOGIN_FAILURE", "LOGIN_THROTTLED")),
                    Map.entry(
                            "USER",
                            Set.of(
                                    "LOGIN_SUCCESS",
                                    "LOGOUT",
                                    "USER_CREATE",
                                    "USER_UPDATE",
                                    "USER_DELETE",
                                    "USER_PROFILE_UPDATE",
                                    "USER_PASSWORD_SET",
                                    "USER_PASSWORD_CHANGE")),
                    Map.entry(
                            "ROLE",
                            Set.of(
                                    "ROLE_CREATE",
                                    "ROLE_UPDATE",
                                    "ROLE_DELETE",
                                    "GRANT_BATCH_CREATE",
                                    "GRANT_BATCH_UPDATE",
                                    "GRANT_BATCH_DELETE")),
                    Map.entry("GRANT", Set.of("GRANT_CREATE", "GRANT_UPDATE", "GRANT_DELETE")),
                    Map.entry(
                            "SOURCE",
                            Set.of(
                                    "SOURCE_CREATE",
                                    "SOURCE_UPDATE",
                                    "SOURCE_DELETE",
                                    "SOURCE_DELETE_CLEANUP_FAILED",
                                    "RULE_APPLY",
                                    "COMMENT_POLICY_UPDATE",
                                    "SAMPLE_CONFIG_UPDATE",
                                    "SAMPLE_SYNC",
                                    "QUERY_EXECUTE")),
                    Map.entry(
                            "OBJECT",
                            Set.of(
                                    "OBJECT_NOTE_UPDATE",
                                    "COLUMN_NOTE_UPDATE",
                                    "CATEGORY_ASSIGN",
                                    "ATTACHMENT_CREATE")),
                    Map.entry(
                            "ATTACHMENT",
                            Set.of("ATTACHMENT_DELETE", "ATTACHMENT_DELETE_CLEANUP_FAILED")),
                    Map.entry(
                            "CATEGORY",
                            Set.of("CATEGORY_CREATE", "CATEGORY_UPDATE", "CATEGORY_DELETE")),
                    Map.entry(
                            "RULE",
                            Set.of(
                                    "RULE_CREATE",
                                    "RULE_UPDATE",
                                    "RULE_DELETE",
                                    "SAMPLE_RULE_CREATE",
                                    "SAMPLE_RULE_UPDATE",
                                    "SAMPLE_RULE_DELETE")),
                    Map.entry(
                            "SCHEDULE",
                            Set.of("SCHEDULE_CREATE", "SCHEDULE_UPDATE", "SCHEDULE_DELETE")),
                    Map.entry("TASK", Set.of("METADATA_SYNC_START", "METADATA_SYNC_FINISH")),
                    Map.entry(
                            "EXPORT", Set.of("EXPORT_CREATE", "EXPORT_FINISH", "EXPORT_DOWNLOAD")));

    public static String targetType(String action) {
        return TARGETS.entrySet().stream()
                .filter(e -> e.getValue().contains(action))
                .map(Map.Entry::getKey)
                .findFirst()
                .orElse("UNKNOWN");
    }

    public static Set<String> actions() {
        return TARGETS.values().stream()
                .flatMap(Set::stream)
                .collect(Collectors.toUnmodifiableSet());
    }
}
