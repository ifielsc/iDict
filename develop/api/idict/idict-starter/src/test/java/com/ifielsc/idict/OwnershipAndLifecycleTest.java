// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.ifielsc.idict.core.support.ManagementTransactions;
import com.ifielsc.idict.core.support.QueuedTask;
import com.ifielsc.idict.framework.SingleInstance;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.nio.file.Files;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

class OwnershipAndLifecycleTest {
    @Test
    void sameSqliteDatabaseRejectsAnotherRuntimeAndReleasesOwnership() throws Exception {
        var root = FoundationIntegrationTest.createRuntime();
        var dataSource = new DriverManagerDataSource("jdbc:sqlite:" + root.resolve("platform.db"));
        var first = new SingleInstance(root.resolve("first").toString());
        try (var second = new SingleInstance(root.resolve("second").toString())) {
            first.acquirePlatform(dataSource, "sqlite", false);
            first.check();
            assertThatThrownBy(() -> second.acquirePlatform(dataSource, "sqlite", false))
                    .isInstanceOf(IllegalStateException.class);
            first.check();
            first.close();
            assertThatThrownBy(first::check).isInstanceOf(IllegalStateException.class);
            second.acquirePlatform(dataSource, "sqlite", false);
            second.check();
        } finally {
            first.close();
        }
        assertThat(Files.exists(root.resolve("platform.db"))).isTrue();
    }

    @Test
    void concurrentReadSnapshotsStillExcludeAtomicWritesAndRejectUpgrades() throws Exception {
        var manager = mock(PlatformTransactionManager.class);
        when(manager.getTransaction(any())).thenAnswer(call -> new SimpleTransactionStatus());
        var tx = new ManagementTransactions(manager, () -> {});
        var reading = new CountDownLatch(2);
        var release = new CountDownLatch(1);
        var wrote = new CountDownLatch(1);
        try (var threads = Executors.newFixedThreadPool(3)) {
            for (int i = 0; i < 2; i++)
                threads.submit(
                        () ->
                                tx.read(
                                        () -> {
                                            reading.countDown();
                                            await(release);
                                            return null;
                                        }));
            assertThat(reading.await(2, TimeUnit.SECONDS)).isTrue();
            var writer =
                    threads.submit(
                            () ->
                                    tx.execute(
                                            () -> {
                                                wrote.countDown();
                                                return null;
                                            }));
            assertThat(wrote.await(100, TimeUnit.MILLISECONDS)).isFalse();
            release.countDown();
            writer.get(2, TimeUnit.SECONDS);
            assertThat(wrote.getCount()).isZero();
            assertThatThrownBy(() -> tx.read(() -> tx.execute(() -> 1)))
                    .isInstanceOf(IllegalStateException.class);
            assertThat(tx.execute(() -> tx.read(() -> 1))).isEqualTo(1);
        } finally {
            release.countDown();
        }
        assertThat(tx.timing().calls()).isGreaterThanOrEqualTo(5);
        assertThat(tx.timing().waitNanos()).isPositive();
    }

    @Test
    void shutdownFinalizesUnstartedTasksExactlyOnceAndPreservesInterrupt() throws Exception {
        var executor = Executors.newSingleThreadExecutor();
        var running = new CountDownLatch(1);
        var finished = new CountDownLatch(1);
        executor.execute(
                () -> {
                    running.countDown();
                    try {
                        new CountDownLatch(1).await();
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    } finally {
                        finished.countDown();
                    }
                });
        assertThat(running.await(2, TimeUnit.SECONDS)).isTrue();
        var calls = new AtomicInteger();
        var cancelled = new AtomicInteger();
        var task = new QueuedTask(calls::incrementAndGet, cancelled::incrementAndGet);
        executor.execute(task);
        Thread.currentThread().interrupt();
        try {
            QueuedTask.shutdown(executor);
            assertThat(Thread.currentThread().isInterrupted()).isTrue();
        } finally {
            Thread.interrupted();
            executor.shutdownNow();
        }
        task.cancelBeforeStart();
        task.run();
        assertThat(cancelled).hasValue(1);
        assertThat(calls).hasValue(0);
        assertThat(finished.await(2, TimeUnit.SECONDS)).isTrue();
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(3, TimeUnit.SECONDS))
                throw new IllegalStateException("Fixture timed out");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
