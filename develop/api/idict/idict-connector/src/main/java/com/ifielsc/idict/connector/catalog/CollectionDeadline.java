// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.connector.catalog;

import com.ifielsc.idict.spi.CollectionException;

import java.sql.Connection;
import java.time.Duration;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** One deadline covers both catalog snapshots, including blocked execution and row fetching. */
final class CollectionDeadline implements AutoCloseable {
    private static final ScheduledThreadPoolExecutor TIMER = timer();
    private final AtomicBoolean finished = new AtomicBoolean();
    private volatile boolean expired;
    private final ScheduledFuture<?> timer;

    private static ScheduledThreadPoolExecutor timer() {
        var executor =
                new ScheduledThreadPoolExecutor(
                        1, Thread.ofPlatform().daemon().name("idict-catalog-deadline").factory());
        executor.setRemoveOnCancelPolicy(true);
        return executor;
    }

    CollectionDeadline(Connection connection, Duration budget) {
        timer =
                TIMER.schedule(
                        () -> {
                            if (!finished.compareAndSet(false, true)) return;
                            expired = true;
                            // A stuck driver must not block the timer used by other collections.
                            Thread.startVirtualThread(
                                    () -> {
                                        try {
                                            connection.abort(Runnable::run);
                                        } catch (Exception ignored) {
                                            try {
                                                connection.close();
                                            } catch (Exception unavailable) {
                                                /* Query timeout remains active. */
                                            }
                                        }
                                    });
                        },
                        budget.toNanos(),
                        TimeUnit.NANOSECONDS);
    }

    void check() {
        if (expired) throw new CollectionException("SOURCE_LIMIT_EXCEEDED");
    }

    @Override
    public void close() {
        finished.set(true);
        timer.cancel(false);
    }
}
