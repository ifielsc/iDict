// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.contract.source;

import java.util.Map;

public record DeleteSummary(
        String sourceId,
        String name,
        String revision,
        String confirmationToken,
        Map<String, Long> counts) {}
