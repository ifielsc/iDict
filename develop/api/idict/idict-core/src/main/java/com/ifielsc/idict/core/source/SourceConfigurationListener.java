// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.source;

/** Applies dependent invalidation inside the same configuration transaction. */
public interface SourceConfigurationListener {
    void sourceUpdated(long sourceId);
}
