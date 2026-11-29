// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.spi.query;

import com.ifielsc.idict.spi.CollectionException;

import java.util.concurrent.atomic.AtomicBoolean;

public final class QueryControl {
    private final AtomicBoolean cancelled = new AtomicBoolean();
    private volatile Runnable cancellation = () -> {};
    private volatile String reason = "QUERY_CANCELLED";

    public void cancel(String code) {
        reason = code;
        cancelled.set(true);
        cancellation.run();
    }

    public void register(Runnable action) {
        cancellation = action;
        if (cancelled.get()) action.run();
    }

    public void clear() {
        cancellation = () -> {};
    }

    public void check() {
        if (cancelled.get()) throw new CollectionException(reason);
    }
}
