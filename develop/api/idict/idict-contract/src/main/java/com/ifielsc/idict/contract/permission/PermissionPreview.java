// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.contract.permission;

import java.util.List;

public record PermissionPreview(
        boolean allowed, String reason, List<GrantDTO> matching, List<GrantDTO> readMatching) {}
