// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.contract.permission;

import java.util.List;

/** One immutable resource target, a set of actions, and an optional complete group snapshot. */
public record GrantBatchRequest(
        List<String> actions,
        String effect,
        String scopeType,
        String sourceId,
        String schemaKey,
        String resourceKey,
        List<GrantVersion> originals) {}
