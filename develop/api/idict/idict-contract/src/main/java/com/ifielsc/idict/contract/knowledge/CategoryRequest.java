// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.contract.knowledge;

public record CategoryRequest(String parentId, String name, Integer sortOrder, String revision) {}
