// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.support;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/** Optional operational budgets; permission and product limits remain code contracts. */
@ConfigurationProperties("idict")
public record OperationalSettings(
        @DefaultValue Source source,
        @DefaultValue Metadata metadata,
        @DefaultValue Export export,
        @DefaultValue Differences differences) {
    public record Source(
            @DefaultValue("5s") Duration connectTimeout,
            @DefaultValue("30s") Duration readTimeout) {
        public Source {
            range(
                    "idict.source.connect-timeout",
                    connectTimeout,
                    Duration.ofSeconds(1),
                    Duration.ofMinutes(1));
            range(
                    "idict.source.read-timeout",
                    readTimeout,
                    Duration.ofSeconds(1),
                    Duration.ofMinutes(5));
        }
    }

    public record Metadata(@DefaultValue("3m") Duration collectionTimeout) {
        public Metadata {
            range(
                    "idict.metadata.collection-timeout",
                    collectionTimeout,
                    Duration.ofSeconds(30),
                    Duration.ofMinutes(30));
        }
    }

    public record Export(
            @DefaultValue("24h") Duration retention, @DefaultValue("3m") Duration wordTimeout) {
        public Export {
            range("idict.export.retention", retention, Duration.ofHours(1), Duration.ofDays(30));
            range(
                    "idict.export.word-timeout",
                    wordTimeout,
                    Duration.ofSeconds(30),
                    Duration.ofMinutes(15));
        }
    }

    public record Differences(@DefaultValue("30d") Duration retention) {
        public Differences {
            range(
                    "idict.differences.retention",
                    retention,
                    Duration.ofDays(1),
                    Duration.ofDays(365));
        }
    }

    private static void range(String key, Duration value, Duration min, Duration max) {
        if (value == null || value.compareTo(min) < 0 || value.compareTo(max) > 0)
            throw new IllegalArgumentException(key + " must be between " + min + " and " + max);
    }
}
