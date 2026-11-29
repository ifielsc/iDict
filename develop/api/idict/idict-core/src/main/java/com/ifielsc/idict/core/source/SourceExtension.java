// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.source;

import java.util.Map;
import java.util.Set;

/**
 * Later notes, grants, samples and exports participate in the SAME source transaction and deletion
 * preview.
 */
public interface SourceExtension {
    default Map<String, Long> deletionCounts(long sourceId) {
        return Map.of();
    }

    default void deleteInTransaction(long sourceId) {}

    default void invalidateInTransaction(long sourceId, Set<String> changedKeys) {}

    default void cleanupExternal(long sourceId) {}
}
