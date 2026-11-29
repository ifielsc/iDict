// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.support;

import com.ifielsc.idict.common.PlatformOwnership;

import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.concurrent.atomic.LongAdder;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.function.Supplier;

/** Writes retain the commit boundary; read snapshots never upgrade to the write lock. */
@Component
public class ManagementTransactions {
    private final PlatformOwnership ownership;
    private final TransactionTemplate transaction;
    private final TransactionTemplate readTransaction;
    private final ReentrantReadWriteLock lock = new ReentrantReadWriteLock(true);
    private final LongAdder calls = new LongAdder();
    private final LongAdder waitNanos = new LongAdder();
    private final LongAdder holdNanos = new LongAdder();

    public ManagementTransactions(PlatformTransactionManager manager, PlatformOwnership ownership) {
        this.ownership = ownership;
        transaction = new TransactionTemplate(manager);
        readTransaction = new TransactionTemplate(manager);
        readTransaction.setReadOnly(true);
    }

    public <T> T execute(Supplier<T> work) {
        if (lock.getReadHoldCount() > 0 && !lock.isWriteLockedByCurrentThread())
            throw new IllegalStateException(
                    "A read snapshot cannot acquire the management write lock");
        return run(lock.writeLock(), transaction, work);
    }

    public <T> T read(Supplier<T> work) {
        return run(lock.readLock(), readTransaction, work);
    }

    private <T> T run(Lock selected, TransactionTemplate template, Supplier<T> work) {
        long start = System.nanoTime();
        selected.lock();
        long acquired = System.nanoTime();
        try {
            ownership.check();
            return template.execute(status -> work.get());
        } finally {
            selected.unlock();
            calls.increment();
            waitNanos.add(acquired - start);
            holdNanos.add(System.nanoTime() - acquired);
        }
    }

    public record Timing(long calls, long waitNanos, long holdNanos) {}

    /** Aggregate diagnostics only; no actor, SQL or business values are retained. */
    public Timing timing() {
        return new Timing(calls.sum(), waitNanos.sum(), holdNanos.sum());
    }
}
