// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.framework;

import com.ifielsc.idict.common.PlatformOwnership;

import jakarta.annotation.PreDestroy;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

@Component
public final class SingleInstance implements PlatformOwnership, AutoCloseable {
    private final PlatformDatabaseLock platform = new PlatformDatabaseLock();
    private boolean platformAcquired;
    private final FileChannel channel;
    private final FileLock lock;

    public SingleInstance(@Value("${idict.runtime-directory}") String directory)
            throws IOException {
        Path runtime = Path.of(directory);
        if (!runtime.isAbsolute())
            throw new IllegalStateException("Runtime directory must be absolute");
        Files.createDirectories(runtime);
        channel =
                FileChannel.open(
                        runtime.resolve("instance.lock"),
                        StandardOpenOption.CREATE,
                        StandardOpenOption.WRITE);
        FileLock acquired;
        try {
            acquired = channel.tryLock();
        } catch (RuntimeException | IOException ex) {
            channel.close();
            throw new IllegalStateException("Another instance owns this runtime directory", ex);
        }
        if (acquired == null) {
            channel.close();
            throw new IllegalStateException("Another instance owns this runtime directory");
        }
        lock = acquired;
    }

    public void acquirePlatform(
            javax.sql.DataSource physical, String vendor, boolean allowUnmigrated) {
        if (!platformAcquired)
            platformAcquired = platform.acquire(physical, vendor, allowUnmigrated);
    }

    @Override
    public void check() {
        if (!platformAcquired)
            throw new IllegalStateException("Platform database ownership has not been acquired");
        platform.check();
    }

    @PreDestroy
    public void close() throws IOException {
        try {
            platform.close();
        } catch (java.sql.SQLException failure) {
            throw new IOException("Platform ownership connection could not be closed");
        } finally {
            if (lock.isValid()) lock.release();
            channel.close();
        }
    }
}
