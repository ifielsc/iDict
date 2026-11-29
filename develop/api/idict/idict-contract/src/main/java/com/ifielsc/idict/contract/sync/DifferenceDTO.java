// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.contract.sync;

import java.util.List;

public record DifferenceDTO(
        String resourceKey,
        String objectType,
        String objectName,
        String change,
        List<String> changedParts) {}
