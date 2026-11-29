// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.spi.query;

import com.ifielsc.idict.spi.SourceConnection;

public interface ReadQueryExecutor {
    QueryData execute(
            SourceConnection connection,
            QueryPlan plan,
            int maxRows,
            int maxBytes,
            int timeoutSeconds,
            QueryControl control);
}
