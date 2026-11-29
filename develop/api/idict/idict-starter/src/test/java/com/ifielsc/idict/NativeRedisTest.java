// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ifielsc.idict.infra.sample.RedisSamplePayloads;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.concurrent.TimeUnit;

@EnabledIfSystemProperty(named = "idict.fixtureRoot", matches = ".+")
class NativeRedisTest {
    @Test
    void permanentPayloadsCorruptionAndExactNamespaceCleanup() throws Exception {
        var root = Path.of(System.getProperty("idict.fixtureRoot"));
        var properties = new Properties();
        try (var in = Files.newInputStream(root.resolve("secrets/redis.properties"))) {
            properties.load(in);
        }
        var cfg = new RedisStandaloneConfiguration("127.0.0.1", 16384);
        cfg.setPassword(properties.getProperty("spring.data.redis.password"));
        var connection = new LettuceConnectionFactory(cfg);
        connection.afterPropertiesSet();
        connection.start();
        try {
            var template = new StringRedisTemplate(connection);
            var first =
                    new RedisSamplePayloads(
                            template,
                            Files.createTempDirectory(
                                            Path.of(System.getProperty("idict.testRoot")),
                                            "redis-a-")
                                    .toString());
            var second =
                    new RedisSamplePayloads(
                            template,
                            Files.createTempDirectory(
                                            Path.of(System.getProperty("idict.testRoot")),
                                            "redis-b-")
                                    .toString());
            String a = first.write(701, "a".repeat(64), "[]"),
                    b = first.write(702, "b".repeat(64), "[]"),
                    c = second.write(701, "a".repeat(64), "[]");
            try {
                assertThat(first.read(701, a)).isEqualTo("[]");
                assertThatThrownBy(() -> first.delete(702, a))
                        .isInstanceOf(IllegalArgumentException.class);
                assertThatThrownBy(() -> first.delete(701, c))
                        .isInstanceOf(IllegalArgumentException.class);
                template.opsForValue().set(a, "broken", 10, TimeUnit.SECONDS);
                assertThat(first.read(701, a)).isEqualTo("broken");
                first.delete(701, a);
                assertThat(first.read(701, a)).isNull();
                assertThat(first.read(702, b)).isEqualTo("[]");
                assertThat(second.read(701, c)).isEqualTo("[]");
                assertThat(template.getExpire(b, TimeUnit.SECONDS)).isEqualTo(-1L);
                assertThat(template.getExpire(c, TimeUnit.SECONDS)).isEqualTo(-1L);
            } finally {
                first.delete(701, a);
                first.delete(702, b);
                second.delete(701, c);
            }
        } finally {
            connection.destroy();
        }
    }
}
