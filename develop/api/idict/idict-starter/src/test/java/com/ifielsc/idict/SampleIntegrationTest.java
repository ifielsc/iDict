// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ifielsc.idict.common.BusinessException;
import com.ifielsc.idict.contract.knowledge.RuleCondition;
import com.ifielsc.idict.contract.permission.GrantRequest;
import com.ifielsc.idict.contract.role.RoleRequest;
import com.ifielsc.idict.contract.sample.QueryRequest;
import com.ifielsc.idict.contract.sample.SampleAction;
import com.ifielsc.idict.contract.sample.SampleConfigRequest;
import com.ifielsc.idict.contract.sample.SampleRuleRequest;
import com.ifielsc.idict.contract.sample.ScheduleRequest;
import com.ifielsc.idict.contract.source.SourceRequest;
import com.ifielsc.idict.contract.user.UserRequest;
import com.ifielsc.idict.core.catalog.MetadataStore;
import com.ifielsc.idict.core.permission.GrantService;
import com.ifielsc.idict.core.role.RoleService;
import com.ifielsc.idict.core.sample.QueryService;
import com.ifielsc.idict.core.sample.SampleConfiguration;
import com.ifielsc.idict.core.sample.SampleService;
import com.ifielsc.idict.core.sample.SampleStorage;
import com.ifielsc.idict.core.sample.ScheduleService;
import com.ifielsc.idict.core.sample.SimpleScheduler;
import com.ifielsc.idict.core.source.SourceDeletionService;
import com.ifielsc.idict.core.source.SourceLocks;
import com.ifielsc.idict.core.source.SourceService;
import com.ifielsc.idict.core.support.ManagementTransactions;
import com.ifielsc.idict.core.sync.SyncService;
import com.ifielsc.idict.core.user.UserService;
import com.ifielsc.idict.infra.mapper.MetadataMapper;
import com.ifielsc.idict.infra.mapper.SampleMapper;
import com.ifielsc.idict.infra.sample.RedisSamplePayloads;
import com.ifielsc.idict.spi.CollectionException;
import com.ifielsc.idict.spi.MetadataSnapshot;
import com.ifielsc.idict.spi.ObjectIdentity;
import com.ifielsc.idict.spi.query.QueryControl;
import com.ifielsc.idict.spi.query.QueryData;
import com.ifielsc.idict.spi.query.QueryPlan;
import com.ifielsc.idict.spi.query.ReadQueryExecutor;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

@SpringBootTest
@AutoConfigureMockMvc
class SampleIntegrationTest {
    static final Path RUNTIME = MetadataIntegrationTest.runtime();
    static final String PASSWORD = UUID.randomUUID().toString();

    static class TestClock extends Clock {
        volatile Instant now = Instant.parse("2026-11-06T12:00:00Z");

        public ZoneId getZone() {
            return ZoneId.systemDefault();
        }

        public Clock withZone(ZoneId zone) {
            return this;
        }

        public Instant instant() {
            return now;
        }

        void advance(int seconds) {
            now = now.plusSeconds(seconds);
        }
    }

    @TestConfiguration
    static class TimeConfig {
        @Bean
        @Primary
        TestClock testClock() {
            return new TestClock();
        }
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", () -> "jdbc:sqlite:" + RUNTIME.resolve("platform.db"));
        r.add("idict.runtime-directory", RUNTIME::toString);
        r.add("idict.bootstrap.enabled", () -> true);
        r.add("idict.bootstrap.username", () -> "administrator");
        r.add("idict.bootstrap.password", () -> PASSWORD);
        r.add("idict.scheduler.enabled", () -> false);
    }

    @Autowired SourceService sources;
    @Autowired MetadataStore store;
    @Autowired MetadataMapper metadata;
    @Autowired ManagementTransactions transactions;
    @Autowired SampleConfiguration config;
    @Autowired SampleService samples;
    @Autowired SampleStorage storage;
    @Autowired SampleMapper mapper;
    @Autowired QueryService queries;
    @Autowired ScheduleService schedules;
    @Autowired SimpleScheduler scheduler;
    @Autowired SourceDeletionService deletion;
    @Autowired SourceLocks locks;
    @Autowired SyncService sync;
    @Autowired RoleService roles;
    @Autowired UserService users;
    @Autowired GrantService grants;
    @Autowired TestClock clock;
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired com.ifielsc.idict.core.catalog.CatalogService catalog;
    @Autowired com.ifielsc.idict.core.catalog.MetadataCodec codec;

    @Test
    void queryLabelsUseResolvedOriginsAndEffectiveManualValues() {
        long source = source("orders", "parent"),
                object = id(source, "orders"),
                parent = id(source, "parent");
        jdbc.update(
                "UPDATE ifd_meta_column SET source_comment=? WHERE object_id=? AND name='id'",
                "源编号",
                object);
        jdbc.update(
                "UPDATE ifd_meta_column SET source_comment=? WHERE object_id=? AND name='amount'",
                "金额",
                object);
        jdbc.update(
                "UPDATE ifd_meta_column SET source_comment=? WHERE object_id=? AND name='id'",
                "主体编号",
                parent);
        String key = codec.columnKey(metadata.find(object).resourceKey(), "id");
        notes.update(
                1,
                object,
                key,
                new com.ifielsc.idict.contract.knowledge.NoteRequest(
                        "OVERRIDE", null, "", null, null, null, "人工编号", "人工备注"));
        for (String sql :
                List.of(
                        "SELECT id, amount FROM orders",
                        "select id, amount from `fixture`.`orders`;",
                        "select o.id as first_value, o.amount as second_value from orders o where"
                                + " o.id > 0 order by o.amount")) {
            assertThat(queries.execute(1, source, request(sql)).columns())
                    .extracting(com.ifielsc.idict.contract.sample.QueryResult.Column::fieldLabel)
                    .containsExactly("人工编号", "金额");
        }
        assertThat(
                        queries.execute(
                                        1,
                                        source,
                                        request(
                                                "select p.id as id, o.id as amount from orders o"
                                                        + " join parent p on o.id=p.id"))
                                .columns())
                .extracting(com.ifielsc.idict.contract.sample.QueryResult.Column::fieldLabel)
                .containsExactly("主体编号", "人工编号");
        assertThat(
                        queries.execute(
                                        1,
                                        source,
                                        request(
                                                "select count(*) as id, sum(amount) as amount from"
                                                        + " orders"))
                                .columns())
                .extracting(com.ifielsc.idict.contract.sample.QueryResult.Column::fieldLabel)
                .containsExactly(null, null);
        notes.update(
                1,
                object,
                key,
                new com.ifielsc.idict.contract.knowledge.NoteRequest(
                        "OVERRIDE", null, "", null, null, "1", "", ""));
        assertThat(
                        queries.execute(1, source, request("select id, amount from orders"))
                                .columns()
                                .getFirst()
                                .fieldLabel())
                .isEmpty();
        notes.update(
                1,
                object,
                key,
                new com.ifielsc.idict.contract.knowledge.NoteRequest(
                        "INHERIT", null, "", null, null, "2"));
        assertThat(
                        queries.execute(1, source, request("select id, amount from orders"))
                                .columns()
                                .getFirst()
                                .fieldLabel())
                .isEqualTo("源编号");
    }

    @Test
    void inconsistentDriverColumnCountDoesNotMislabelResults() {
        long source = source("orders");
        jdbc.update(
                "UPDATE ifd_meta_column SET source_comment=? WHERE object_id=? AND name='id'",
                "源编号",
                id(source, "orders"));
        // The mock returns two columns, while this plan projects one. Never attach by guessed name.
        assertThat(queries.execute(1, source, request("select id from orders")).columns())
                .extracting(com.ifielsc.idict.contract.sample.QueryResult.Column::fieldLabel)
                .containsExactly(null, null);
    }

    @MockitoBean(name = "readQueryExecutor")
    ReadQueryExecutor reader;

    @MockitoBean RedisSamplePayloads redis;

    @BeforeEach
    void returnsRows() {
        org.mockito.Mockito.reset(reader);
        when(reader.execute(any(), any(), anyInt(), anyInt(), anyInt(), any())).thenReturn(data());
    }

    QueryData data() {
        return new QueryData(
                List.of(
                        new QueryData.Column("id", "INTEGER"),
                        new QueryData.Column("amount", "DECIMAL")),
                List.of(
                        List.of(
                                new QueryData.Cell("INTEGER", "9007199254740993", false),
                                new QueryData.Cell(
                                        "DECIMAL", "12345678901234567890.123456789", false))),
                false,
                null,
                1);
    }

    long source(String... names) {
        long id =
                sources.create(
                        new SourceRequest(
                                "P4 fixture",
                                true,
                                "MYSQL",
                                "127.0.0.1",
                                13362,
                                "fixture",
                                "fixture",
                                "reader",
                                "CLEAR",
                                null,
                                false,
                                null),
                        1);
        transactions.execute(
                () -> {
                    for (String name : names)
                        store.save(id, object(name, "source"), null, LocalDateTime.now(clock));
                    return null;
                });
        return id;
    }

    MetadataSnapshot.DbObject object(String name, String comment) {
        return new MetadataSnapshot.DbObject(
                new ObjectIdentity("fixture", "fixture", "TABLE", name, null),
                comment,
                null,
                "NOT_APPLICABLE",
                Map.of(),
                List.of(
                        new MetadataSnapshot.Column(
                                "id", 1, "bigint", "INTEGER", null, 19, 0, false, null, null, null,
                                Map.of()),
                        new MetadataSnapshot.Column(
                                "amount",
                                2,
                                "decimal(38,9)",
                                "DECIMAL",
                                null,
                                38,
                                9,
                                true,
                                null,
                                null,
                                null,
                                Map.of()),
                        new MetadataSnapshot.Column(
                                "secret",
                                3,
                                "varchar(64)",
                                "STRING",
                                64L,
                                null,
                                null,
                                true,
                                null,
                                null,
                                null,
                                Map.of())),
                List.of(),
                List.of(),
                List.of(),
                List.of());
    }

    long id(long source, String name) {
        return metadata.all(source).stream()
                .filter(o -> o.objectName().equals(name))
                .findFirst()
                .orElseThrow()
                .id();
    }

    SampleAction action(Map<String, String> masks) {
        return new SampleAction(
                100,
                List.of("id", "amount"),
                List.of(),
                List.of(),
                "FIRST",
                null,
                List.of(),
                masks);
    }

    long rule(long source, RuleCondition condition, int priority, SampleAction action) {
        return config.saveRule(
                1,
                source,
                null,
                new SampleRuleRequest("sample rule", priority, true, condition, action, null));
    }

    RuleCondition name(String name) {
        return new RuleCondition(null, null, null, "NAME", "EQUALS", name);
    }

    void collect(long source, String expected) throws Exception {
        long task = samples.synchronize(1, source, "MANUAL");
        await(source, task);
        assertThat(sync.getDetail(task).status()).isEqualTo(expected);
        assertThat(sync.getDetail(task).taskType()).isEqualTo("SAMPLE_SYNC");
    }

    void await(long source, long task) throws Exception {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < end) {
            if (!sync.getDetail(task).status().equals("RUNNING")) {
                try (var ignored = locks.acquire(source)) {
                    return;
                } catch (BusinessException e) {
                }
            }
            Thread.sleep(10);
        }
        throw new AssertionError("Task did not finish");
    }

    QueryRequest request(String sql) {
        return new QueryRequest(UUID.randomUUID().toString(), sql, List.of(), 100, 10);
    }

    @Test
    void sampleRulesShareSuffixAndRelationMatchingAndKeepDefaultFallback() {
        long source =
                source(
                        "tbnd_eval",
                        "TBND_FINAL_EVAL",
                        "tbnd_tmp_eval",
                        "tbnd_tmp_reval",
                        "other_eval",
                        "tbnd_quote");
        long fallback = rule(source, null, 100, action(Map.of()));
        var include =
                new RuleCondition(
                        List.of(
                                new RuleCondition(null, null, null, "NAME", "STARTS_WITH", "tbnd"),
                                new RuleCondition(null, null, null, "NAME", "ENDS_WITH", "eval")),
                        null,
                        null,
                        null,
                        null,
                        null);
        var exclude =
                new RuleCondition(
                        List.of(
                                new RuleCondition(
                                        null, null, null, "NAME", "STARTS_WITH", "tbnd_tmp"),
                                new RuleCondition(null, null, null, "NAME", "ENDS_WITH", "_eval")),
                        null,
                        null,
                        null,
                        null,
                        null);
        var condition =
                new RuleCondition(
                        List.of(include, new RuleCondition(null, null, exclude, null, null, null)),
                        null,
                        null,
                        null,
                        null,
                        null);
        long filtered = rule(source, condition, 5, action(Map.of()));
        for (var object : metadata.all(source)) {
            boolean expected =
                    java.util.Set.of("tbnd_eval", "TBND_FINAL_EVAL", "tbnd_tmp_reval")
                            .contains(object.objectName());
            assertThat(config.select(object).row().id()).isEqualTo(expected ? filtered : fallback);
        }
        assertThatThrownBy(
                        () ->
                                config.saveRule(
                                        1,
                                        source,
                                        null,
                                        new SampleRuleRequest(
                                                " ", 10, true, null, action(Map.of()), null)))
                .hasMessage("RULE_NAME_REQUIRED");
    }

    @Test
    void currentTypedSamplesZeroRowsAndFailurePreserveOnlyMatchingFingerprint() throws Exception {
        long source = source("orders"), object = id(source, "orders");
        assertThat(samples.read(1, object).status()).isEqualTo("NOT_CONFIGURED");
        long rule = rule(source, null, 10, action(Map.of()));
        collect(source, "SUCCESS");
        var sample = samples.read(1, object);
        assertThat(sample.status()).isEqualTo("READY");
        assertThat(sample.result().rows().getFirst().getFirst().value())
                .isEqualTo("9007199254740993");
        assertThat(
                        jdbc.queryForObject(
                                "SELECT payload FROM ifd_sample WHERE source_id=?",
                                String.class,
                                source))
                .contains("12345678901234567890.123456789");
        String sampledAt = sample.sampledAt();
        org.mockito.Mockito.reset(reader);
        when(reader.execute(any(), any(), anyInt(), anyInt(), anyInt(), any()))
                .thenThrow(new CollectionException("QUERY_FAILED"));
        collect(source, "FAILED");
        sample = samples.read(1, object);
        assertThat(sample.status()).isEqualTo("STALE");
        assertThat(sample.sampledAt()).isEqualTo(sampledAt);
        var existing = config.rule(1, source, rule);
        config.saveRule(
                1,
                source,
                rule,
                new SampleRuleRequest(
                        "changed",
                        10,
                        true,
                        null,
                        action(Map.of("secret", "DENY")),
                        existing.revision()));
        assertThat(samples.read(1, object).status()).isEqualTo("INVALID");
        org.mockito.Mockito.reset(reader);
        when(reader.execute(any(), any(), anyInt(), anyInt(), anyInt(), any()))
                .thenReturn(new QueryData(data().columns(), List.of(), false, null, 1));
        collect(source, "SUCCESS");
        assertThat(samples.read(1, object).result().rows()).isEmpty();
        assertThat(samples.read(1, object).status()).isEqualTo("READY");
        clock.advance(366 * 86400);
        assertThat(samples.read(1, object).status()).isEqualTo("READY");
    }

    @Test
    void taskCountsCoverPartialFailureAllFailureAndNoConfiguredObjects() throws Exception {
        long source = source("orders", "parent");
        rule(source, null, 50, action(Map.of()));
        org.mockito.Mockito.reset(reader);
        when(reader.execute(any(), any(), anyInt(), anyInt(), anyInt(), any()))
                .thenAnswer(
                        i -> {
                            if (((QueryPlan) i.getArgument(1)).sql().contains("`parent`"))
                                throw new CollectionException("QUERY_FAILED");
                            return data();
                        });
        collect(source, "PARTIAL_SUCCESS");
        var task = sync.queryPage(source, 1, 20).list().getFirst();
        assertThat(task.totalCount()).isEqualTo(2);
        assertThat(task.successCount()).isEqualTo(1);
        assertThat(task.failureCount()).isEqualTo(1);
        assertThat(samples.read(1, id(source, "parent")).status()).isEqualTo("FAILED");
        org.mockito.Mockito.reset(reader);
        when(reader.execute(any(), any(), anyInt(), anyInt(), anyInt(), any()))
                .thenThrow(new CollectionException("QUERY_FAILED"));
        collect(source, "FAILED");
        long empty = source("orders");
        collect(empty, "SUCCESS");
        task = sync.queryPage(empty, 1, 20).list().getFirst();
        assertThat(task.totalCount()).isZero();
        assertThat(task.warningCode()).isEqualTo("NO_SAMPLE_OBJECTS");
    }

    @Test
    void separateAccountUsesTheSameObjectsAndPreservesRulePriority() throws Exception {
        long source = source("orders");
        long fallback = rule(source, null, 100, action(Map.of()));
        long specific = rule(source, name("orders"), 1, action(Map.of("secret", "DENY")));
        assertThat(config.preview(1, source).matches().getFirst().ruleId())
                .isEqualTo(Long.toString(specific));
        var request =
                new SampleConfigRequest(
                        "SEPARATE",
                        "PLATFORM",
                        "data_reader",
                        "REPLACE",
                        "synthetic-connection-only",
                        null,
                        sources.require(source).rowRevision().toString());
        config.update(1, source, request);
        assertThat(config.getDetail(1, source).credentialConfigured()).isTrue();
        assertThat(json.writeValueAsString(config.getDetail(1, source)))
                .doesNotContain(
                        "synthetic-connection-only", "connectionMode", "defaultTargetSchema");
        when(reader.execute(any(), any(), anyInt(), anyInt(), anyInt(), any()))
                .thenAnswer(
                        i -> {
                            var connection =
                                    (com.ifielsc.idict.spi.SourceConnection) i.getArgument(0);
                            assertThat(connection.database()).isEqualTo("fixture");
                            assertThat(connection.port()).isEqualTo(13362);
                            assertThat(connection.username()).isEqualTo("data_reader");
                            assertThat(connection.password())
                                    .isEqualTo("synthetic-connection-only");
                            assertThat(((QueryPlan) i.getArgument(1)).sql())
                                    .contains("`fixture`.`orders`");
                            return data();
                        });
        collect(source, "SUCCESS");
        queries.execute(1, source, request("SELECT id FROM fixture.orders"));
        config.deleteRule(1, source, specific, "1");
        assertThat(config.preview(1, source).matches().getFirst().ruleId())
                .isEqualTo(Long.toString(fallback));
        assertThat(samples.read(1, id(source, "orders")).status()).isEqualTo("INVALID");
        config.update(
                1,
                source,
                new SampleConfigRequest(
                        "INHERIT",
                        "PLATFORM",
                        null,
                        null,
                        null,
                        "1",
                        sources.require(source).rowRevision().toString()));
        assertThat(mapper.account(source)).isNull();
        assertThat(config.connection(sources.require(source)).username()).isEqualTo("reader");
    }

    @Test
    void separateAccountsKeepSourceAddressesAcrossAllFourDialects() throws Exception {
        for (String engine : List.of("MYSQL", "POSTGRESQL", "ORACLE", "SQLSERVER")) {
            long source = source("orders", "customers");
            jdbc.update(
                    "UPDATE ifd_connection SET db_type=? WHERE source_id=? AND purpose='METADATA'",
                    engine,
                    source);
            var src = sources.require(source);
            config.update(
                    1,
                    source,
                    new SampleConfigRequest(
                            "SEPARATE",
                            "PLATFORM",
                            "data_reader",
                            "CLEAR",
                            null,
                            null,
                            src.rowRevision().toString()));
            var connection = config.connection(src);
            assertThat(connection.type().name()).isEqualTo(engine);
            assertThat(connection.host()).isEqualTo(src.host());
            assertThat(connection.database()).isEqualTo(src.databaseName());
            assertThat(connection.tls()).isEqualTo(src.tls());
            var object = metadata.find(id(source, "orders"));
            var table = config.target(src, object, connection, null);
            assertThat(table.targetCatalog()).isEqualTo(object.catalogName());
            assertThat(table.targetSchema()).isEqualTo(object.schemaName());
            assertThat(table.targetName()).isEqualTo(object.objectName());
            var tested =
                    config.test(
                            1,
                            source,
                            new SampleConfigRequest(
                                    "SEPARATE",
                                    "PLATFORM",
                                    "data_reader",
                                    "KEEP",
                                    null,
                                    "1",
                                    src.rowRevision().toString()));
            assertThat(tested.checkedObjects()).isEqualTo(2);
        }
    }

    @Test
    void failedAccountsNeverFallbackAndReconfigurationRequiresValidation() throws Exception {
        long source = source("orders");
        rule(source, null, 1, action(Map.of()));
        String revision = sources.require(source).rowRevision().toString();
        config.update(
                1,
                source,
                new SampleConfigRequest(
                        "SEPARATE", "PLATFORM", "data_reader", "CLEAR", null, null, revision));
        org.mockito.Mockito.reset(reader);
        when(reader.execute(any(), any(), anyInt(), anyInt(), anyInt(), any()))
                .thenAnswer(
                        i -> {
                            assertThat(
                                            ((com.ifielsc.idict.spi.SourceConnection)
                                                            i.getArgument(0))
                                                    .username())
                                    .isEqualTo("data_reader");
                            throw new CollectionException("QUERY_FAILED");
                        });
        collect(source, "FAILED");
        assertThat(samples.read(1, id(source, "orders")).errorCode()).isEqualTo("QUERY_FAILED");
        org.mockito.Mockito.verify(reader, org.mockito.Mockito.times(1))
                .execute(any(), any(), anyInt(), anyInt(), anyInt(), any());
        assertThatThrownBy(
                        () ->
                                config.update(
                                        1,
                                        source,
                                        new SampleConfigRequest(
                                                "SEPARATE",
                                                "PLATFORM",
                                                "other",
                                                "CLEAR",
                                                null,
                                                "1",
                                                "999")))
                .hasMessage("CONFLICT");
        jdbc.update(
                "UPDATE ifd_sample_config SET account_mode='RECONFIGURE' WHERE source_id=?",
                source);
        jdbc.update("DELETE FROM ifd_read_account WHERE source_id=?", source);
        assertThatThrownBy(() -> config.connection(sources.require(source)))
                .hasMessage("READ_ACCOUNT_REQUIRED");
        org.mockito.Mockito.reset(reader);
        when(reader.execute(any(), any(), anyInt(), anyInt(), anyInt(), any()))
                .thenThrow(new CollectionException("QUERY_FAILED"));
        assertThatThrownBy(
                        () ->
                                config.update(
                                        1,
                                        source,
                                        new SampleConfigRequest(
                                                "INHERIT",
                                                "PLATFORM",
                                                null,
                                                null,
                                                null,
                                                "1",
                                                revision)))
                .hasMessage("QUERY_FAILED");
        assertThat(config.getDetail(1, source).accountMode()).isEqualTo("RECONFIGURE");
        org.mockito.Mockito.reset(reader);
        when(reader.execute(any(), any(), anyInt(), anyInt(), anyInt(), any())).thenReturn(data());
        config.update(
                1,
                source,
                new SampleConfigRequest("INHERIT", "PLATFORM", null, null, null, "1", revision));
        assertThat(config.connection(sources.require(source)).username()).isEqualTo("reader");
        assertThatThrownBy(
                        () ->
                                json.readValue(
                                        "{\"accountMode\":\"INHERIT\",\"host\":\"other-host\"}",
                                        SampleConfigRequest.class))
                .isInstanceOf(com.fasterxml.jackson.core.JsonProcessingException.class);
    }

    @Test
    void redisMissingUnavailableCorruptAndDeletionFailureNeverBecomeEmptySuccess()
            throws Exception {
        long source = source("orders");
        rule(source, null, 1, action(Map.of()));
        config.update(
                1,
                source,
                new SampleConfigRequest(
                        "INHERIT",
                        "REDIS",
                        null,
                        null,
                        null,
                        null,
                        sources.require(source).rowRevision().toString()));
        String key = "fixture-owned-key";
        when(redis.write(anyLong(), anyString(), anyString())).thenReturn(key);
        collect(source, "SUCCESS");
        when(redis.read(source, key)).thenReturn(null);
        assertThat(samples.read(1, id(source, "orders")).status()).isEqualTo("UNAVAILABLE");
        when(redis.read(source, key)).thenThrow(new IllegalStateException());
        assertThat(samples.read(1, id(source, "orders")).status()).isEqualTo("UNAVAILABLE");
        org.mockito.Mockito.doReturn("not JSON").when(redis).read(source, key);
        assertThat(samples.read(1, id(source, "orders")).status()).isEqualTo("INVALID");
        schedules.save(
                1, source, null, new ScheduleRequest("SAMPLE_SYNC", "0 * * * * *", true, null));
        storage.invalidate(source);
        // Collect after invalidation so this deletion owns a current Redis key.
        collect(source, "SUCCESS");
        doThrow(new IllegalStateException()).when(redis).delete(source, key);
        var preview = deletion.preview(source, 1);
        assertThat(preview.counts()).containsEntry("schedules", 1L).containsEntry("samples", 1L);
        long object = id(source, "orders");
        assertThat(deletion.delete(source, 1, preview.confirmationToken())).isFalse();
        assertThatThrownBy(() -> samples.read(1, object)).isInstanceOf(BusinessException.class);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT COUNT(*) FROM ifd_sample WHERE source_id=?",
                                Long.class,
                                source))
                .isZero();
    }

    @Test
    void activeQueriesBlockDeletionAndCanBeCancelledWithoutPersistentCancelRecords()
            throws Exception {
        long source = source("orders");
        CountDownLatch entered = new CountDownLatch(1);
        org.mockito.Mockito.reset(reader);
        when(reader.execute(any(), any(), anyInt(), anyInt(), anyInt(), any()))
                .thenAnswer(
                        i -> {
                            entered.countDown();
                            QueryControl c = i.getArgument(5);
                            for (int n = 0; n < 200; n++) {
                                c.check();
                                Thread.sleep(10);
                            }
                            throw new AssertionError("Not cancelled");
                        });
        var request = request("SELECT id FROM orders");
        var future = CompletableFuture.runAsync(() -> queries.execute(1, source, request));
        assertThat(entered.await(5, TimeUnit.SECONDS)).isTrue();
        var preview = deletion.preview(source, 1);
        assertThatThrownBy(() -> deletion.delete(source, 1, preview.confirmationToken()))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("SOURCE_BUSY");
        assertThatThrownBy(() -> queries.cancel(999, source, request.requestId()))
                .isInstanceOf(BusinessException.class);
        queries.cancel(1, source, request.requestId());
        assertThatThrownBy(() -> future.get(5, TimeUnit.SECONDS))
                .hasRootCauseMessage("QUERY_CANCELLED");
        assertThat(deletion.delete(source, 1, preview.confirmationToken())).isTrue();
    }

    @Test
    void queryResultsAreRejectedAfterStructureChangesAndAuditsContainNoSql() throws Exception {
        long source = source("orders");
        CountDownLatch entered = new CountDownLatch(1), release = new CountDownLatch(1);
        org.mockito.Mockito.reset(reader);
        when(reader.execute(any(), any(), anyInt(), anyInt(), anyInt(), any()))
                .thenAnswer(
                        i -> {
                            entered.countDown();
                            release.await(5, TimeUnit.SECONDS);
                            return data();
                        });
        var future =
                CompletableFuture.supplyAsync(
                        () ->
                                queries.execute(
                                        1,
                                        source,
                                        request("SELECT id FROM orders WHERE id = 987654321")));
        assertThat(entered.await(5, TimeUnit.SECONDS)).isTrue();
        transactions.execute(
                () -> {
                    store.save(
                            source,
                            object("orders", "changed"),
                            metadata.find(id(source, "orders")),
                            LocalDateTime.now(clock));
                    return null;
                });
        release.countDown();
        assertThatThrownBy(() -> future.get(5, TimeUnit.SECONDS))
                .hasRootCauseMessage("QUERY_STALE");
        var summary =
                jdbc.queryForObject(
                        "SELECT summary FROM ifd_audit_log WHERE action='QUERY_EXECUTE' AND"
                                + " target_id=?",
                        String.class,
                        source);
        assertThat(summary).contains("fingerprint=").doesNotContain("SELECT", "987654321");
    }

    @Test
    void sampleAndQueryPermissionsRequireReadAndRevokeImmediately() throws Exception {
        long source = source("orders"), object = id(source, "orders");
        rule(source, null, 1, action(Map.of("secret", "DENY")));
        collect(source, "SUCCESS");
        long role =
                roles.create(
                        new RoleRequest(
                                "P4_" + UUID.randomUUID().toString().replace("-", "").toUpperCase(),
                                "Reader",
                                true,
                                null),
                        1);
        long user =
                users.create(
                        new UserRequest(
                                "p4_" + UUID.randomUUID().toString().replace("-", ""),
                                UUID.randomUUID().toString(),
                                true,
                                "zh-CN",
                                List.of(Long.toString(role)),
                                null),
                        1);
        grants.create(
                role,
                new GrantRequest(
                        "SAMPLE_READ",
                        "ALLOW",
                        "DATASOURCE",
                        Long.toString(source),
                        null,
                        null,
                        null),
                1);
        grants.create(
                role,
                new GrantRequest(
                        "QUERY_EXECUTE",
                        "ALLOW",
                        "DATASOURCE",
                        Long.toString(source),
                        null,
                        null,
                        null),
                1);
        assertThatThrownBy(() -> samples.read(user, object)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> queries.execute(user, source, request("select id from orders")))
                .isInstanceOf(BusinessException.class);
        long read =
                grants.create(
                        role,
                        new GrantRequest(
                                "RESOURCE_READ",
                                "ALLOW",
                                "DATASOURCE",
                                Long.toString(source),
                                null,
                                null,
                                null),
                        1);
        assertThat(samples.read(user, object).status()).isEqualTo("READY");
        assertThat(
                        catalog.sources(user).stream()
                                .filter(s -> s.id().equals(Long.toString(source)))
                                .findFirst()
                                .orElseThrow()
                                .actions())
                .contains("QUERY_EXECUTE");
        assertThat(queries.execute(user, source, request("select id from orders")).rows())
                .hasSize(1);
        assertThat(queries.execute(user, source, request("select id from orders; \r\n")).rows())
                .hasSize(1);
        assertThat(queries.execute(1, source, request("select id from orders;\t")).rows())
                .hasSize(1);
        assertThatThrownBy(
                        () ->
                                queries.execute(
                                        user,
                                        source,
                                        request("select id from orders; delete from orders;")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("QUERY_REJECTED");
        assertThatThrownBy(
                        () -> queries.execute(user, source, request("select secret from orders")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("QUERY_REJECTED");
        grants.delete(role, read, "1", 1);
        assertThatThrownBy(() -> samples.read(user, object)).isInstanceOf(BusinessException.class);
        assertThat(catalog.sources(user).stream().filter(s -> s.id().equals(Long.toString(source))))
                .isEmpty();
    }

    @Test
    void queryConcurrencyIsBoundedAndPermissionRevocationRejectsInflightResult() throws Exception {
        long source = source("orders");
        CountDownLatch entered = new CountDownLatch(2), release = new CountDownLatch(1);
        org.mockito.Mockito.reset(reader);
        when(reader.execute(any(), any(), anyInt(), anyInt(), anyInt(), any()))
                .thenAnswer(
                        i -> {
                            entered.countDown();
                            release.await(5, TimeUnit.SECONDS);
                            return data();
                        });
        var first =
                CompletableFuture.supplyAsync(
                        () -> queries.execute(1, source, request("select id from orders")));
        var second =
                CompletableFuture.supplyAsync(
                        () -> queries.execute(1, source, request("select id from orders")));
        try {
            assertThat(entered.await(5, TimeUnit.SECONDS)).isTrue();
            assertThatThrownBy(() -> queries.execute(1, source, request("select id from orders")))
                    .hasMessageContaining("QUERY_BUSY");
        } finally {
            release.countDown();
        }
        assertThat(first.get(5, TimeUnit.SECONDS).rows()).hasSize(1);
        assertThat(second.get(5, TimeUnit.SECONDS).rows()).hasSize(1);
        long role =
                roles.create(
                        new RoleRequest(
                                "P4_" + UUID.randomUUID().toString().replace("-", "").toUpperCase(),
                                "Query role",
                                true,
                                null),
                        1);
        long user =
                users.create(
                        new UserRequest(
                                "p4_" + UUID.randomUUID().toString().replace("-", ""),
                                UUID.randomUUID().toString(),
                                true,
                                "en",
                                List.of(Long.toString(role)),
                                null),
                        1);
        long read =
                grants.create(
                        role,
                        new GrantRequest(
                                "RESOURCE_READ",
                                "ALLOW",
                                "DATASOURCE",
                                Long.toString(source),
                                null,
                                null,
                                null),
                        1);
        grants.create(
                role,
                new GrantRequest(
                        "QUERY_EXECUTE",
                        "ALLOW",
                        "DATASOURCE",
                        Long.toString(source),
                        null,
                        null,
                        null),
                1);
        CountDownLatch started = new CountDownLatch(1), finish = new CountDownLatch(1);
        org.mockito.Mockito.reset(reader);
        when(reader.execute(any(), any(), anyInt(), anyInt(), anyInt(), any()))
                .thenAnswer(
                        i -> {
                            started.countDown();
                            finish.await(5, TimeUnit.SECONDS);
                            return data();
                        });
        var inflight =
                CompletableFuture.supplyAsync(
                        () -> queries.execute(user, source, request("select id from orders")));
        try {
            assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
            grants.delete(role, read, "1", 1);
        } finally {
            finish.countDown();
        }
        assertThatThrownBy(() -> inflight.get(5, TimeUnit.SECONDS))
                .hasRootCauseMessage("NOT_FOUND");
    }

    @Test
    void storageSwitchFailsClosedAndInterruptedSampleRunNeverResumes() throws Exception {
        long source = source("orders");
        rule(source, null, 1, action(Map.of()));
        config.update(
                1,
                source,
                new SampleConfigRequest(
                        "INHERIT",
                        "REDIS",
                        null,
                        null,
                        null,
                        null,
                        sources.require(source).rowRevision().toString()));
        when(redis.write(anyLong(), anyString(), anyString())).thenReturn("owned-key");
        collect(source, "SUCCESS");
        doThrow(new IllegalStateException()).when(redis).delete(source, "owned-key");
        assertThat(
                        config.update(
                                1,
                                source,
                                new SampleConfigRequest(
                                        "INHERIT",
                                        "PLATFORM",
                                        null,
                                        null,
                                        null,
                                        "1",
                                        sources.require(source).rowRevision().toString())))
                .isFalse();
        assertThat(samples.read(1, id(source, "orders")).status()).isEqualTo("INVALID");
        org.mockito.Mockito.verify(redis, org.mockito.Mockito.never()).read(anyLong(), anyString());
        collect(source, "SUCCESS");
        assertThat(samples.read(1, id(source, "orders")).status()).isEqualTo("READY");
        jdbc.update(
                "INSERT INTO"
                    + " ifd_task_run(id,source_id,requested_by,task_type,trigger_type,status,started_at,total_count,success_count,failure_count,added_count,changed_count,deleted_count)"
                    + " VALUES(899999,?,1,'SAMPLE_SYNC','SCHEDULED','RUNNING','2026-11-06"
                    + " 01:00:00',4,1,1,0,0,0)",
                source);
        sync.markInterrupted();
        assertThat(sync.getDetail(899999).status()).isEqualTo("FAILED");
        assertThat(sync.getDetail(899999).errorCode()).isEqualTo("SERVICE_INTERRUPTED");
        assertThat(sync.getDetail(899999).taskType()).isEqualTo("SAMPLE_SYNC");
        assertThat(sync.getDetail(899999).successCount()).isEqualTo(1);
    }

    @Test
    void cronFutureOnlyBusySkipUpdateAndNoCatchup() throws Exception {
        long source = source("orders");
        rule(source, null, 1, action(Map.of()));
        long schedule =
                schedules.save(
                        1,
                        source,
                        null,
                        new ScheduleRequest("SAMPLE_SYNC", "* * * * * *", true, null));
        assertThat(schedules.preview(1, source, "0 */5 * * * *")).hasSize(5);
        assertThatThrownBy(
                        () ->
                                schedules.save(
                                        1,
                                        source,
                                        null,
                                        new ScheduleRequest(
                                                "SAMPLE_SYNC", "* * * * * *", true, null)))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> schedules.preview(1, source, "@hourly"))
                .isInstanceOf(BusinessException.class);
        scheduler.tick();
        assertThat(sync.queryPage(source, 1, 20).total()).isZero();
        clock.advance(1);
        scheduler.tick();
        long task =
                sync.queryPage(source, 1, 20).list().getFirst().id().isEmpty()
                        ? 0
                        : Long.parseLong(sync.queryPage(source, 1, 20).list().getFirst().id());
        await(source, task);
        assertThat(sync.getDetail(task).triggerType()).isEqualTo("SCHEDULED");
        try (var ignored = locks.acquire(source)) {
            clock.advance(1);
            scheduler.tick();
            var skipped = sync.queryPage(source, 1, 20).list().getFirst();
            assertThat(skipped.warningCode()).isEqualTo("SCHEDULE_SKIPPED");
            assertThat(skipped.errorCode()).isEqualTo("SOURCE_BUSY");
        }
        long count = sync.queryPage(source, 1, 20).total();
        clock.advance(60);
        scheduler.tick();
        assertThat(sync.queryPage(source, 1, 20).total()).isEqualTo(count);
        schedules.save(
                1, source, schedule, new ScheduleRequest("SAMPLE_SYNC", "0 0 0 * * *", true, "1"));
        clock.advance(1);
        scheduler.tick();
        assertThat(sync.queryPage(source, 1, 20).total()).isEqualTo(count);
        schedules.delete(1, source, schedule, "2");
    }

    @Test
    void apiContractsRejectUnknownModesNumericRevisionsAndMissingCsrf() throws Exception {
        long source = source("orders");
        MockHttpSession session =
                (MockHttpSession)
                        mvc.perform(get("/api/auth/session")).andReturn().getRequest().getSession();
        String csrf =
                json.readTree(
                                mvc.perform(get("/api/auth/session").session(session))
                                        .andReturn()
                                        .getResponse()
                                        .getContentAsString())
                        .path("data")
                        .path("csrfToken")
                        .asText();
        var login =
                mvc.perform(
                                post("/api/auth/login")
                                        .session(session)
                                        .header("X-Idict-CSRF", csrf)
                                        .contentType("application/json")
                                        .content(
                                                json.writeValueAsString(
                                                        Map.of(
                                                                "loginName",
                                                                "administrator",
                                                                "password",
                                                                PASSWORD))))
                        .andReturn();
        session = (MockHttpSession) login.getRequest().getSession();
        csrf =
                json.readTree(login.getResponse().getContentAsString())
                        .path("data")
                        .path("csrfToken")
                        .asText();
        assertThat(
                        mvc.perform(
                                        post("/api/datasources/" + source + "/samples/sync")
                                                .session(session)
                                                .header("X-Idict-CSRF", csrf)
                                                .contentType("application/json")
                                                .content("{\"full\":true}"))
                                .andReturn()
                                .getResponse()
                                .getStatus())
                .isEqualTo(400);
        assertThat(
                        mvc.perform(
                                        post("/api/datasources/" + source + "/schedules")
                                                .session(session)
                                                .header("X-Idict-CSRF", csrf)
                                                .contentType("application/json")
                                                .content(
                                                        "{\"taskType\":\"SAMPLE_SYNC\",\"cron\":\"0"
                                                            + " * * * *"
                                                            + " *\",\"enabled\":true,\"timezone\":\"UTC\"}"))
                                .andReturn()
                                .getResponse()
                                .getStatus())
                .isEqualTo(400);
        assertThat(
                        mvc.perform(
                                        put("/api/datasources/" + source + "/sample-config")
                                                .session(session)
                                                .header("X-Idict-CSRF", csrf)
                                                .contentType("application/json")
                                                .content(
                                                        "{\"accountMode\":\"INHERIT\",\"storeType\":\"PLATFORM\",\"revision\":1}"))
                                .andReturn()
                                .getResponse()
                                .getStatus())
                .isEqualTo(400);
        assertThat(
                        mvc.perform(
                                        post("/api/datasources/" + source + "/queries")
                                                .session(session)
                                                .contentType("application/json")
                                                .content(
                                                        json.writeValueAsString(
                                                                request("select id from orders"))))
                                .andReturn()
                                .getResponse()
                                .getStatus())
                .isEqualTo(403);
    }

    @Autowired com.ifielsc.idict.core.knowledge.NoteService notes;

    @Test
    void hiddenObjectsRejectSampleReadsAndQueryPlanning() throws Exception {
        long source = source("orders");
        rule(source, null, 1, action(Map.of()));
        collect(source, "SUCCESS");
        long role =
                roles.create(
                        new RoleRequest(
                                "HIDDEN"
                                        + UUID.randomUUID()
                                                .toString()
                                                .replace("-", "")
                                                .toUpperCase(java.util.Locale.ROOT),
                                "hidden fixture",
                                true,
                                null),
                        1);
        long user =
                users.create(
                        new UserRequest(
                                "u" + UUID.randomUUID().toString().replace("-", ""),
                                PASSWORD,
                                true,
                                "en",
                                List.of(Long.toString(role)),
                                null),
                        1);
        for (String action : List.of("RESOURCE_READ", "SAMPLE_READ", "QUERY_EXECUTE"))
            grants.create(
                    role,
                    new GrantRequest(
                            action, "ALLOW", "DATASOURCE", Long.toString(source), null, null, null),
                    1);
        long object = id(source, "orders");
        assertThat(samples.read(user, object).status()).isEqualTo("READY");
        notes.update(
                1,
                object,
                null,
                new com.ifielsc.idict.contract.knowledge.NoteRequest(
                        "INHERIT", null, "", null, null, null, null, null, false));
        assertThatThrownBy(() -> samples.read(user, object)).hasMessage("NOT_FOUND");
        org.mockito.Mockito.clearInvocations(reader);
        assertThatThrownBy(
                        () ->
                                queries.execute(
                                        user, source, request("select id from fixture.orders")))
                .isInstanceOf(BusinessException.class);
        org.mockito.Mockito.verifyNoInteractions(reader);
    }
}
