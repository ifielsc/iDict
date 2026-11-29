// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.support;

import com.ifielsc.idict.common.SafeDiagnostics;

import org.slf4j.LoggerFactory;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** Exactly one owner runs or cancels a queued task and releases its source lease. */
public final class QueuedTask implements Runnable {
    private final AtomicBoolean claimed = new AtomicBoolean();
    private final Runnable work;
    private final Runnable cancel;

    public QueuedTask(Runnable work, Runnable cancel) {
        this.work = TaskTrace.link(work);
        this.cancel = TaskTrace.link(cancel);
    }

    @Override
    public void run() {
        if (claimed.compareAndSet(false, true)) work.run();
    }

    public void cancelBeforeStart() {
        if (claimed.compareAndSet(false, true)) cancel.run();
    }

    public static void shutdown(ExecutorService executor) {
        executor.shutdown();
        boolean interrupted = false;
        try {
            if (executor.awaitTermination(5, TimeUnit.SECONDS)) return;
        } catch (InterruptedException e) {
            interrupted = true;
        }
        for (var pending : executor.shutdownNow()) {
            try {
                if (pending instanceof QueuedTask task) task.cancelBeforeStart();
            } catch (RuntimeException failure) {
                LoggerFactory.getLogger(QueuedTask.class)
                        .warn(
                                "Queued task finalization failed failure={}",
                                SafeDiagnostics.describe(failure));
            }
        }
        try {
            if (!executor.awaitTermination(5, TimeUnit.SECONDS))
                LoggerFactory.getLogger(QueuedTask.class)
                        .warn("Active tasks did not stop within the shutdown budget");
        } catch (InterruptedException e) {
            interrupted = true;
        }
        if (interrupted) Thread.currentThread().interrupt();
    }
}
