// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.contract.auth;

import java.util.List;

public record CurrentUser(
        String id,
        String loginName,
        String displayName,
        String locale,
        boolean systemAdmin,
        List<String> roleCodes,
        String policyVersion,
        List<String> globalActions,
        List<String> managementActions) {}
