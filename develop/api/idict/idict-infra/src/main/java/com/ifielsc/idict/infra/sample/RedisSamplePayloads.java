// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.infra.sample;

import com.ifielsc.idict.common.SafeDiagnostics;

import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.UUID;

/** Only exact keys created by this installation are ever accessed; no global clear or key scan. */
@Component
public class RedisSamplePayloads {
    private final StringRedisTemplate redis;
    private final String namespace;

    public RedisSamplePayloads(
            StringRedisTemplate redis, @Value("${idict.runtime-directory}") String directory)
            throws java.io.IOException {
        this.redis = redis;
        Path root = Path.of(directory).toAbsolutePath().normalize();
        Files.createDirectories(root);
        Path path = root.resolve("sample-namespace");
        if (!Files.exists(path))
            Files.writeString(path, UUID.randomUUID().toString(), StandardOpenOption.CREATE_NEW);
        String value = Files.readString(path).trim();
        UUID.fromString(value);
        namespace = "idict:" + value + ":sample:";
    }

    public String write(long source, String key, String body) {
        String reference = namespace + source + ":" + key + ":" + UUID.randomUUID();
        redis.opsForValue().set(reference, body);
        return reference;
    }

    public String read(long source, String reference) {
        validate(source, reference);
        return redis.opsForValue().get(reference);
    }

    /** Presence only: overview must not fetch sample values. */
    public boolean exists(long source, String reference) {
        validate(source, reference);
        return Boolean.TRUE.equals(redis.hasKey(reference));
    }

    public record Reference(long source, String key) {}

    /**
     * Bounded EXISTS commands return counts only; invalid references cannot escape our namespace.
     */
    public long countExisting(java.util.List<Reference> references) {
        var keys = new ArrayList<String>();
        for (var reference : references) {
            try {
                validate(reference.source(), reference.key());
                keys.add(reference.key());
            } catch (IllegalArgumentException invalid) {
                /* Ignore one invalid owned-key reference. */
            }
        }
        long count = 0;
        for (int i = 0; i < keys.size(); i += 500) {
            try {
                Long found =
                        redis.countExistingKeys(keys.subList(i, Math.min(i + 500, keys.size())));
                if (found != null) count += found;
            } catch (RuntimeException unavailable) {
                // Preserve already observed batches and avoid repeated connection timeouts.
                LoggerFactory.getLogger(RedisSamplePayloads.class)
                        .warn(
                                "Sample presence check failed checkedKeys={} failure={}",
                                i,
                                SafeDiagnostics.describe(unavailable));
                break;
            }
        }
        return count;
    }

    public void delete(long source, String reference) {
        validate(source, reference);
        redis.delete(reference);
    }

    private void validate(long source, String reference) {
        if (reference == null
                || !reference.matches(
                        java.util.regex.Pattern.quote(namespace + source + ":")
                                + "[0-9a-f]{64}:[0-9a-f-]{36}"))
            throw new IllegalArgumentException("Invalid sample namespace");
    }
}
