// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ifielsc.idict.contract.source.SourceRequest;
import com.ifielsc.idict.core.catalog.CatalogService;
import com.ifielsc.idict.core.catalog.MetadataStore;
import com.ifielsc.idict.core.catalog.PortalCatalogService;
import com.ifielsc.idict.core.source.SourceService;
import com.ifielsc.idict.core.support.ManagementTransactions;
import com.ifielsc.idict.spi.MetadataSnapshot;
import com.ifielsc.idict.spi.ObjectIdentity;

import org.apache.ibatis.executor.statement.StatementHandler;
import org.apache.ibatis.plugin.Interceptor;
import org.apache.ibatis.plugin.Intercepts;
import org.apache.ibatis.plugin.Invocation;
import org.apache.ibatis.plugin.Signature;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

@SpringBootTest
class CatalogPerformanceTest {
    static final Path RUNTIME = MetadataIntegrationTest.runtime();
    static final String PASSWORD = UUID.randomUUID().toString();
    @Autowired SourceService sources;
    @Autowired MetadataStore store;
    @Autowired CatalogService catalog;
    @Autowired PortalCatalogService portal;
    @Autowired ManagementTransactions transactions;
    @Autowired SqlSessionFactory sessions;
    @Autowired ObjectMapper json;
    @Autowired com.ifielsc.idict.core.sample.QueryService queries;

    @org.springframework.test.context.bean.override.mockito.MockitoBean
    com.ifielsc.idict.spi.query.ReadQueryExecutor executor;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", () -> "jdbc:sqlite:" + RUNTIME.resolve("platform.db"));
        r.add("idict.runtime-directory", RUNTIME::toString);
        r.add("idict.bootstrap.enabled", () -> true);
        r.add("idict.bootstrap.username", () -> "administrator");
        r.add("idict.bootstrap.password", () -> PASSWORD);
    }

    @Intercepts(
            @Signature(
                    type = StatementHandler.class,
                    method = "prepare",
                    args = {Connection.class, Integer.class}))
    static final class SqlCounter implements Interceptor {
        final ThreadLocal<AtomicInteger> active = new ThreadLocal<>();

        @Override
        public Object intercept(Invocation invocation) throws Throwable {
            var counter = active.get();
            if (counter != null) counter.incrementAndGet();
            return invocation.proceed();
        }
    }

    @Test
    void recordsSearchAndCategoryScalingWithoutSourceReads() throws Exception {
        org.mockito.Mockito.when(
                        executor.execute(
                                org.mockito.ArgumentMatchers.any(),
                                org.mockito.ArgumentMatchers.any(),
                                org.mockito.ArgumentMatchers.anyInt(),
                                org.mockito.ArgumentMatchers.anyInt(),
                                org.mockito.ArgumentMatchers.anyInt(),
                                org.mockito.ArgumentMatchers.any()))
                .thenReturn(
                        new com.ifielsc.idict.spi.query.QueryData(
                                List.of(), List.of(), false, null, 0));
        var counter = new SqlCounter();
        sessions.getConfiguration().addInterceptor(counter);
        List<Map<String, Object>> measurements = new ArrayList<>();
        for (int count : List.of(10, 80, 520)) {
            long source =
                    sources.create(
                            new SourceRequest(
                                    "Campus performance " + count,
                                    true,
                                    "POSTGRESQL",
                                    "127.0.0.1",
                                    9,
                                    "campus",
                                    "campus",
                                    "reader",
                                    "CLEAR",
                                    null,
                                    false,
                                    null),
                            1);
            transactions.execute(
                    () -> {
                        for (int n = 0; n < count; n++) {
                            List<MetadataSnapshot.Column> columns = new ArrayList<>();
                            for (int c = 1; c <= 25; c++)
                                columns.add(
                                        new MetadataSnapshot.Column(
                                                "field_" + c,
                                                c,
                                                "varchar(64)",
                                                "STRING",
                                                64L,
                                                null,
                                                null,
                                                true,
                                                null,
                                                null,
                                                c == 25 ? "campusneedle" : "Campus field",
                                                Map.of()));
                            store.save(
                                    source,
                                    new MetadataSnapshot.DbObject(
                                            new ObjectIdentity(
                                                    "campus", "campus", "TABLE", "room_" + n, null),
                                            "Campus room",
                                            null,
                                            "NOT_APPLICABLE",
                                            Map.of(),
                                            columns,
                                            List.of(),
                                            List.of(),
                                            List.of(),
                                            List.of()),
                                    null,
                                    LocalDateTime.now());
                        }
                        return null;
                    });
            for (String operation : List.of("search", "categories", "query")) {
                for (int attempt = 0; attempt < 4; attempt++) {
                    var sql = new AtomicInteger();
                    counter.active.set(sql);
                    long started = System.nanoTime();
                    try {
                        if (operation.equals("search")) {
                            var result =
                                    catalog.queryPage(
                                            1, source, null, "campusneedle", null, false, 1, 20);
                            assertThat(result.total()).isEqualTo(count);
                        } else if (operation.equals("query")) {
                            queries.execute(
                                    1,
                                    source,
                                    new com.ifielsc.idict.contract.sample.QueryRequest(
                                            UUID.randomUUID().toString(),
                                            "SELECT field_1 FROM room_0",
                                            List.of(),
                                            10,
                                            5));
                        } else {
                            var result = portal.categories(1, source);
                            assertThat(result.getFirst().objectCount()).isEqualTo(count);
                        }
                    } finally {
                        counter.active.remove();
                    }
                    assertThat(sql.get()).isLessThan(operation.equals("query") ? 35 : 20);
                    if (attempt > 0)
                        measurements.add(
                                Map.of(
                                        "objects",
                                        count,
                                        "fields",
                                        count * 25,
                                        "operation",
                                        operation,
                                        "sql",
                                        sql.get(),
                                        "elapsedMs",
                                        (System.nanoTime() - started) / 1_000_000.0));
                }
            }
        }
        Path report =
                Path.of(System.getProperty("idict.reportRoot")).resolve("catalog-performance.json");
        Files.createDirectories(report.getParent());
        json.writerWithDefaultPrettyPrinter().writeValue(report.toFile(), measurements);
    }
}
