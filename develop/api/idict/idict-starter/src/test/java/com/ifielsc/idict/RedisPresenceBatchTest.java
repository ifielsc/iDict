// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ifielsc.idict.infra.sample.RedisSamplePayloads;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collection;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

class RedisPresenceBatchTest {
    @Test
    void countsOnlyOwnedKeysInBoundedRequestsWithoutReadingValues() throws Exception {
        var root = FoundationIntegrationTest.createRuntime();
        var template = mock(StringRedisTemplate.class);
        var payloads = new RedisSamplePayloads(template, root.toString());
        String namespace =
                "idict:" + Files.readString(root.resolve("sample-namespace")).trim() + ":sample:";
        var references = new ArrayList<RedisSamplePayloads.Reference>();
        for (int i = 0; i < 501; i++)
            references.add(
                    new RedisSamplePayloads.Reference(
                            7, namespace + "7:" + "a".repeat(64) + ":" + UUID.randomUUID()));
        references.add(new RedisSamplePayloads.Reference(8, references.getFirst().key()));
        references.add(new RedisSamplePayloads.Reference(7, "other-installation"));
        var calls = new AtomicInteger();
        when(template.countExistingKeys(anyCollection()))
                .thenAnswer(
                        call -> {
                            Collection<String> keys = call.getArgument(0);
                            assertThat(keys).hasSizeLessThanOrEqualTo(500);
                            assertThat(keys).allMatch(k -> k.startsWith(namespace + "7:"));
                            calls.incrementAndGet();
                            return (long) keys.size();
                        });
        assertThat(payloads.countExisting(references)).isEqualTo(501);
        assertThat(calls).hasValue(2);
        verify(template, never()).opsForValue();
    }
}
