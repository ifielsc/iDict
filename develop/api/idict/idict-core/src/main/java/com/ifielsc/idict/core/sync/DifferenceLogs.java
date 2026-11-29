// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.sync;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ifielsc.idict.common.SafeDiagnostics;
import com.ifielsc.idict.contract.sync.DifferenceDTO;
import com.ifielsc.idict.core.support.OperationalSettings;

import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.List;

@Component
public class DifferenceLogs {
    private final Duration retention;
    private final Path root;
    private final ObjectMapper json;

    public DifferenceLogs(
            @Value("${idict.runtime-directory}") String runtime,
            ObjectMapper json,
            OperationalSettings settings) {
        this.retention = settings.differences().retention();
        this.root = Path.of(runtime, "differences");
        this.json = json;
    }

    private Path directory(long source) {
        if (source <= 0) throw new IllegalArgumentException();
        Path dir = root.resolve(Long.toString(source));
        if (Files.isSymbolicLink(root) || Files.isSymbolicLink(dir))
            throw new IllegalStateException("Unexpected linked log directory");
        return dir;
    }

    public String write(long source, long task, List<DifferenceDTO> changes)
            throws java.io.IOException {
        Path dir = directory(source);
        Files.createDirectories(dir);
        Path temp = Files.createTempFile(dir, "pending-", ".tmp");
        try {
            json.writeValue(temp.toFile(), changes);
            Files.move(temp, dir.resolve(task + ".json"), StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(temp);
        }
        int removed = 0;
        try (var stream = Files.list(dir)) {
            for (Path file : stream.toList()) {
                if (!file.getFileName().toString().matches("[0-9]+\\.json")
                        || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) continue;
                try {
                    if (Files.getLastModifiedTime(file, LinkOption.NOFOLLOW_LINKS).toMillis()
                            < System.currentTimeMillis() - retention.toMillis()) {
                        Files.delete(file);
                        removed++;
                    }
                } catch (java.io.IOException e) {
                    LoggerFactory.getLogger(DifferenceLogs.class)
                            .warn(
                                    "Difference retention cleanup deferred sourceId={} failure={}",
                                    source,
                                    SafeDiagnostics.describe(e));
                }
            }
        } catch (java.io.IOException e) {
            LoggerFactory.getLogger(DifferenceLogs.class)
                    .warn(
                            "Difference retention inventory unavailable sourceId={} failure={}",
                            source,
                            SafeDiagnostics.describe(e));
        }
        if (removed > 0)
            LoggerFactory.getLogger(DifferenceLogs.class)
                    .info("Difference retention cleanup sourceId={} removed={}", source, removed);
        return task + ".json";
    }

    public List<DifferenceDTO> read(long source, long task) throws java.io.IOException {
        Path file = directory(source).resolve(task + ".json");
        if (Files.isSymbolicLink(file) || Files.size(file) > 16 * 1024 * 1024)
            throw new java.io.IOException("Invalid log file");
        return json.readValue(file.toFile(), new TypeReference<List<DifferenceDTO>>() {});
    }

    public void delete(long source) throws java.io.IOException {
        Path dir = directory(source);
        if (!Files.exists(dir)) return;
        try (var stream = Files.list(dir)) {
            for (Path file : stream.toList()) {
                if (!file.getParent().equals(dir)
                        || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)
                        || !file.getFileName()
                                .toString()
                                .matches("([0-9]+\\.json|pending-[a-zA-Z0-9-]+\\.tmp)"))
                    throw new java.io.IOException("Unexpected source log entry");
                Files.delete(file);
            }
        }
        Files.delete(dir);
    }
}
