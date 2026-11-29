// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.export;

import com.ifielsc.idict.common.BusinessException;
import com.ifielsc.idict.common.ErrorCode;
import com.ifielsc.idict.common.SafeDiagnostics;

import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;

@Component
public class ExportFiles {
    public static final int MAX_BYTES = 50 * 1024 * 1024;
    private final Path root;
    private final java.util.Set<Path> pendingCleanup =
            java.util.concurrent.ConcurrentHashMap.newKeySet();

    public ExportFiles(@Value("${idict.runtime-directory}") String runtime) {
        root = Path.of(runtime).toAbsolutePath().normalize().resolve("exports");
    }

    private Path path(String key) {
        if (key == null || !key.matches("[a-f0-9]{32}"))
            throw new BusinessException(ErrorCode.EXPORT_FAILED);
        Path file = root.resolve(key);
        for (Path p = file; p != null; p = p.getParent()) {
            if (Files.isSymbolicLink(p)) throw new BusinessException(ErrorCode.EXPORT_FAILED);
            try {
                if (Files.exists(p, LinkOption.NOFOLLOW_LINKS)
                        && !p.toRealPath().equals(p.toAbsolutePath().normalize()))
                    throw new BusinessException(ErrorCode.EXPORT_FAILED);
            } catch (java.io.IOException e) {
                throw new BusinessException(ErrorCode.EXPORT_FAILED);
            }
        }
        return file;
    }

    public void write(String key, byte[] bytes) {
        if (bytes.length > MAX_BYTES) throw new BusinessException(ErrorCode.EXPORT_INVALID);
        Path file = path(key),
                temp =
                        root.resolve(
                                "pending-"
                                        + java.util.UUID.randomUUID().toString().replace("-", ""));
        try {
            Files.createDirectories(root);
            path(key);
            Files.write(temp, bytes, StandardOpenOption.CREATE_NEW);
            Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE);
        } catch (Exception e) {
            try {
                Files.deleteIfExists(temp);
            } catch (Exception cleanup) {
                pendingCleanup.add(temp);
                LoggerFactory.getLogger(ExportFiles.class)
                        .warn(
                                "Export temporary cleanup deferred failure={}",
                                SafeDiagnostics.describe(cleanup));
            }
            throw new BusinessException(ErrorCode.EXPORT_FAILED);
        }
    }

    public byte[] read(String key) {
        try {
            Path file = path(key);
            if (Files.size(file) > MAX_BYTES) throw new BusinessException(ErrorCode.EXPORT_STALE);
            return Files.readAllBytes(file);
        } catch (java.nio.file.NoSuchFileException e) {
            throw new BusinessException(ErrorCode.EXPORT_STALE);
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            // A temporarily unreadable file is not evidence that the artifact is obsolete.
            throw new BusinessException(ErrorCode.EXPORT_FAILED);
        }
    }

    public void remove(String key) {
        try {
            Files.deleteIfExists(path(key));
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.EXPORT_FAILED);
        }
    }

    /** Startup only, before export workers are accepting tasks; final artifacts never match. */
    public void cleanupInterrupted() {
        path("0".repeat(32));
        if (!Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS)) return;
        int removed = 0;
        try (var entries = Files.list(root)) {
            for (var file : entries.toList()) {
                if (!file.getFileName().toString().matches("pending-[a-f0-9]{32}")
                        || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) continue;
                try {
                    Files.delete(file);
                    pendingCleanup.remove(file);
                    removed++;
                } catch (Exception failure) {
                    pendingCleanup.add(file);
                    LoggerFactory.getLogger(ExportFiles.class)
                            .warn(
                                    "Export temporary cleanup deferred failure={}",
                                    SafeDiagnostics.describe(failure));
                }
            }
        } catch (Exception failure) {
            LoggerFactory.getLogger(ExportFiles.class)
                    .warn(
                            "Export temporary inventory unavailable failure={}",
                            SafeDiagnostics.describe(failure));
        }
        if (removed > 0)
            LoggerFactory.getLogger(ExportFiles.class)
                    .info("Interrupted export temporary files removed={}", removed);
    }

    public void retryTemporaryCleanup() {
        path("0".repeat(32));
        for (var file : pendingCleanup) {
            try {
                Files.deleteIfExists(file);
                pendingCleanup.remove(file);
            } catch (java.io.IOException failure) {
                LoggerFactory.getLogger(ExportFiles.class)
                        .warn(
                                "Export temporary cleanup deferred failure={}",
                                SafeDiagnostics.describe(failure));
            }
        }
    }
}
