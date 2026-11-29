// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.contract.catalog;

import java.util.List;

/** A readable dictionary object; paths only describe this authorized object's assignment. */
public record PortalObject(
        ObjectSummary summary,
        String sourceName,
        String categoryId,
        List<String> categoryPath,
        String description) {}
