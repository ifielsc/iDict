// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.sample;

import com.ifielsc.idict.common.BusinessException;
import com.ifielsc.idict.common.ErrorCode;
import com.ifielsc.idict.contract.knowledge.RuleCondition;
import com.ifielsc.idict.contract.sample.ReadAccountTestResult;
import com.ifielsc.idict.contract.sample.SampleAction;
import com.ifielsc.idict.contract.sample.SampleConfigDTO;
import com.ifielsc.idict.contract.sample.SampleConfigRequest;
import com.ifielsc.idict.contract.sample.SamplePreview;
import com.ifielsc.idict.contract.sample.SampleRuleDTO;
import com.ifielsc.idict.contract.sample.SampleRuleRequest;
import com.ifielsc.idict.core.audit.AuditService;
import com.ifielsc.idict.core.catalog.MetadataCodec;
import com.ifielsc.idict.core.knowledge.NoteService;
import com.ifielsc.idict.core.knowledge.RuleService;
import com.ifielsc.idict.core.permission.PermissionService;
import com.ifielsc.idict.core.source.SourceLocks;
import com.ifielsc.idict.core.source.SourceService;
import com.ifielsc.idict.core.support.IdAllocator;
import com.ifielsc.idict.core.support.ManagementTransactions;
import com.ifielsc.idict.infra.entity.MetaObjectRow;
import com.ifielsc.idict.infra.entity.ReadAccountRow;
import com.ifielsc.idict.infra.entity.SampleConfigRow;
import com.ifielsc.idict.infra.entity.SampleRuleRow;
import com.ifielsc.idict.infra.entity.SourceRow;
import com.ifielsc.idict.infra.mapper.KnowledgeMapper;
import com.ifielsc.idict.infra.mapper.MetadataMapper;
import com.ifielsc.idict.infra.mapper.SampleMapper;
import com.ifielsc.idict.infra.security.CredentialCipher;
import com.ifielsc.idict.spi.CollectionException;
import com.ifielsc.idict.spi.DatabaseType;
import com.ifielsc.idict.spi.SourceConnection;
import com.ifielsc.idict.spi.query.QueryControl;
import com.ifielsc.idict.spi.query.QueryPlan;
import com.ifielsc.idict.spi.query.QueryTable;
import com.ifielsc.idict.spi.query.ReadQueryExecutor;

import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class SampleConfiguration {
    public record Selection(SampleRuleRow row, SampleAction action) {}

    private final SampleMapper mapper;
    private final SourceService sources;
    private final MetadataMapper metadata;
    private final KnowledgeMapper knowledge;
    private final SampleStorage storage;
    private final RuleService conditions;
    private final PermissionService permissions;
    private final MetadataCodec codec;
    private final CredentialCipher cipher;
    private final SourceLocks locks;
    private final ManagementTransactions transactions;
    private final IdAllocator ids;
    private final Clock clock;
    private final AuditService audit;
    private final ReadQueryExecutor reader;

    public SampleConfiguration(
            SampleMapper mapper,
            SourceService sources,
            MetadataMapper metadata,
            KnowledgeMapper knowledge,
            SampleStorage storage,
            RuleService conditions,
            PermissionService permissions,
            MetadataCodec codec,
            CredentialCipher cipher,
            SourceLocks locks,
            ManagementTransactions transactions,
            IdAllocator ids,
            Clock clock,
            AuditService audit,
            ReadQueryExecutor reader) {
        this.mapper = mapper;
        this.sources = sources;
        this.metadata = metadata;
        this.knowledge = knowledge;
        this.storage = storage;
        this.conditions = conditions;
        this.permissions = permissions;
        this.codec = codec;
        this.cipher = cipher;
        this.locks = locks;
        this.transactions = transactions;
        this.ids = ids;
        this.clock = clock;
        this.audit = audit;
        this.reader = reader;
    }

    public SampleConfigDTO getDetail(long actor, long source) {
        permissions.require(actor, "DATASOURCE_MANAGE", source);
        var src = sources.require(source);
        var c = mapper.config(source);
        var account = mapper.account(source);
        return new SampleConfigDTO(
                c == null ? "INHERIT" : c.accountMode(),
                c == null ? "PLATFORM" : c.storeType(),
                src.dbType(),
                src.host(),
                src.port(),
                src.databaseName(),
                src.schemaName(),
                src.username(),
                account == null ? null : account.username(),
                src.tls(),
                account != null && account.credentialCipher() != null,
                c == null ? null : c.rowRevision().toString(),
                src.rowRevision().toString());
    }

    private BusinessException bad() {
        return new BusinessException(ErrorCode.BAD_REQUEST);
    }

    private SourceConnection draft(long actor, SourceRow src, SampleConfigRequest r) {
        permissions.require(actor, "DATASOURCE_MANAGE", src.id());
        if (r == null
                || r.accountMode() == null
                || !Set.of("INHERIT", "SEPARATE").contains(r.accountMode())
                || r.storeType() == null
                || !Set.of("PLATFORM", "REDIS").contains(r.storeType())) throw bad();
        NoteService.revision(src.rowRevision(), r.sourceRevision());
        var old = mapper.config(src.id());
        NoteService.revision(old == null ? null : old.rowRevision(), r.revision());
        if (r.accountMode().equals("INHERIT")) {
            if (r.username() != null || r.credentialAction() != null || r.password() != null)
                throw bad();
            return sources.connection(src);
        }
        if (r.username() == null
                || r.username().isBlank()
                || r.username().length() > 128
                || r.credentialAction() == null
                || !Set.of("KEEP", "REPLACE", "CLEAR").contains(r.credentialAction())) throw bad();
        if (r.credentialAction().equals("REPLACE")
                ? r.password() == null || r.password().isEmpty() || r.password().length() > 1024
                : r.password() != null) throw bad();
        String password =
                switch (r.credentialAction()) {
                    case "KEEP" -> {
                        var saved = mapper.account(src.id());
                        if (saved == null) throw bad();
                        yield cipher.decrypt(src.id(), saved.credentialCipher());
                    }
                    case "REPLACE" -> r.password();
                    case "CLEAR" -> "";
                    default -> throw bad();
                };
        return withAccount(src, r.username(), password);
    }

    private SourceConnection withAccount(SourceRow src, String username, String password) {
        return sources.connection(src, username, password);
    }

    private ReadAccountTestResult probe(long actor, SourceRow src, SourceConnection connection) {
        // Zero-row schema checks: no source rows are returned or stored by this operation.
        var objects =
                metadata.all(src.id()).stream()
                        .filter(o -> Set.of("TABLE", "VIEW").contains(o.objectType()))
                        .filter(
                                o ->
                                        permissions.allowed(
                                                actor, "RESOURCE_READ", permissions.target(o)))
                        .toList();
        var tables =
                objects.stream().limit(20).map(o -> target(src, o, connection, select(o))).toList();
        try {
            reader.execute(
                    connection,
                    new QueryPlan(
                            connection.type() == DatabaseType.ORACLE
                                    ? "SELECT 1 FROM DUAL"
                                    : "SELECT 1",
                            List.of(),
                            Set.of(),
                            tables),
                    1,
                    1024,
                    5,
                    new QueryControl());
        } catch (CollectionException e) {
            throw SourceService.failure(e);
        }
        return new ReadAccountTestResult(tables.size(), objects.size());
    }

    public ReadAccountTestResult test(long actor, long source, SampleConfigRequest request) {
        permissions.require(actor, "DATASOURCE_MANAGE", source);
        return locks.with(
                source,
                () -> {
                    var src = sources.require(source);
                    return probe(actor, src, draft(actor, src, request));
                });
    }

    public boolean update(long actor, long source, SampleConfigRequest request) {
        permissions.require(actor, "DATASOURCE_MANAGE", source);
        boolean result =
                locks.with(
                        source,
                        () -> {
                            var src = sources.require(source);
                            var connection = draft(actor, src, request);
                            // Validate a changed reading account before replacing the working
                            // configuration.
                            var old = mapper.config(source);
                            var previous = mapper.account(source);
                            if (old != null && old.accountMode().equals("RECONFIGURE")
                                    || request.accountMode().equals("SEPARATE")
                                            && (previous == null
                                                    || !previous.username()
                                                            .equals(request.username())
                                                    || !request.credentialAction().equals("KEEP")))
                                probe(actor, src, connection);
                            transactions.execute(
                                    () -> {
                                        var row =
                                                new SampleConfigRow(
                                                        source,
                                                        request.accountMode(),
                                                        request.storeType(),
                                                        old == null ? 1L : old.rowRevision(),
                                                        LocalDateTime.now(clock));
                                        if (old == null) mapper.insertConfig(row);
                                        else if (mapper.updateConfig(row) != 1)
                                            throw new BusinessException(ErrorCode.CONFLICT);
                                        mapper.deleteAccount(source);
                                        if (request.accountMode().equals("SEPARATE")) {
                                            String encrypted =
                                                    request.credentialAction().equals("KEEP")
                                                            ? previous.credentialCipher()
                                                            : request.credentialAction()
                                                                            .equals("CLEAR")
                                                                    ? null
                                                                    : cipher.encrypt(
                                                                            source,
                                                                            connection.password());
                                            mapper.insertAccount(
                                                    new ReadAccountRow(
                                                            source,
                                                            connection.username(),
                                                            encrypted));
                                        }
                                        storage.invalidate(source);
                                        knowledge.touch(source);
                                        return null;
                                    });
                            return storage.cleanupInvalid(source);
                        });
        audit.record(actor, "SAMPLE_CONFIG_UPDATE", source);
        return result;
    }

    public String storeType(long source) {
        var c = mapper.config(source);
        return c == null ? "PLATFORM" : c.storeType();
    }

    public SourceConnection connection(SourceRow source) {
        var config = mapper.config(source.id());
        if (config == null || config.accountMode().equals("INHERIT"))
            return sources.connection(source);
        if (!config.accountMode().equals("SEPARATE"))
            throw new BusinessException(ErrorCode.READ_ACCOUNT_REQUIRED);
        var account = mapper.account(source.id());
        if (account == null) throw new BusinessException(ErrorCode.READ_ACCOUNT_REQUIRED);
        return withAccount(
                source,
                account.username(),
                cipher.decrypt(source.id(), account.credentialCipher()));
    }

    public List<SampleRuleDTO> rules(long actor, long source) {
        permissions.require(actor, "RULE_MANAGE", source);
        sources.require(source);
        return mapper.rules(source).stream().map(this::dto).toList();
    }

    public SampleRuleDTO rule(long actor, long source, long id) {
        permissions.require(actor, "RULE_MANAGE", source);
        return dto(requireRule(source, id));
    }

    private SampleRuleRow requireRule(long source, long id) {
        var row = mapper.rule(id);
        if (row == null || row.sourceId() != source)
            throw new BusinessException(ErrorCode.NOT_FOUND);
        return row;
    }

    private SampleRuleDTO dto(SampleRuleRow row) {
        return new SampleRuleDTO(
                row.id().toString(),
                row.name(),
                row.priority(),
                row.enabled(),
                codec.read(row.conditionJson(), RuleCondition.class),
                codec.read(row.actionJson(), SampleAction.class),
                row.rowRevision().toString());
    }

    public long saveRule(long actor, long source, Long id, SampleRuleRequest r) {
        long value =
                locks.with(
                        source,
                        () ->
                                transactions.execute(
                                        () -> {
                                            permissions.require(actor, "RULE_MANAGE", source);
                                            sources.require(source);
                                            if (r.name() == null || r.name().isBlank())
                                                throw new BusinessException(
                                                        ErrorCode.RULE_NAME_REQUIRED);
                                            if (r.name().length() > 128)
                                                throw new BusinessException(
                                                        ErrorCode.RULE_NAME_INVALID);
                                            if (r.priority() == null
                                                    || r.priority() < 0
                                                    || r.priority() > 1000000
                                                    || r.enabled() == null
                                                    || id == null
                                                            && mapper.rules(source).size() >= 200)
                                                throw new BusinessException(ErrorCode.RULE_INVALID);
                                            if (r.condition() != null)
                                                conditions.validate(
                                                        r.condition(), 0, new int[] {0});
                                            validateAction(r.action());
                                            var old = id == null ? null : requireRule(source, id);
                                            NoteService.revision(
                                                    old == null ? null : old.rowRevision(),
                                                    r.revision());
                                            var now = LocalDateTime.now(clock);
                                            long ruleId = id == null ? ids.next("rule") : id;
                                            var row =
                                                    new SampleRuleRow(
                                                            ruleId,
                                                            source,
                                                            r.name().trim(),
                                                            r.priority(),
                                                            r.enabled(),
                                                            codec.write(r.condition()),
                                                            codec.write(r.action()),
                                                            old == null ? 1L : old.rowRevision(),
                                                            old == null ? now : old.createdAt(),
                                                            now);
                                            if (old == null) mapper.insertRule(row);
                                            else if (mapper.updateRule(row) != 1)
                                                throw new BusinessException(ErrorCode.CONFLICT);
                                            storage.invalidate(source);
                                            knowledge.touch(source);
                                            return ruleId;
                                        }));
        storage.cleanupInvalid(source);
        audit.record(actor, id == null ? "SAMPLE_RULE_CREATE" : "SAMPLE_RULE_UPDATE", value);
        return value;
    }

    public void deleteRule(long actor, long source, long id, String revision) {
        var auditContext = audit.capture("SAMPLE_RULE_DELETE", id);
        locks.with(
                source,
                () ->
                        transactions.execute(
                                () -> {
                                    permissions.require(actor, "RULE_MANAGE", source);
                                    NoteService.revision(
                                            requireRule(source, id).rowRevision(), revision);
                                    mapper.deleteRule(id);
                                    storage.invalidate(source);
                                    knowledge.touch(source);
                                    return null;
                                }));
        storage.cleanupInvalid(source);
        audit.record(actor, "SAMPLE_RULE_DELETE", id, "OK", null, auditContext);
    }

    private void identifier(String s) {
        if (s == null
                || s.isBlank()
                || s.length() > 128
                || s.chars().anyMatch(c -> c < 32)
                || s.contains("@")) throw bad();
    }

    private void validateAction(SampleAction a) {
        if (a == null
                || a.rowLimit() == null
                || a.rowLimit() < 1
                || a.rowLimit() > 1000
                || a.columns() == null
                || a.columns().size() > 200
                || a.filters() == null
                || a.filters().size() > 32
                || a.orderBy() == null
                || a.orderBy().size() > 16
                || a.masks() == null
                || a.masks().size() > 200
                || a.parameters() == null
                || a.parameters().size() > 100
                || a.method() == null
                || !Set.of("FIRST", "ORDERED", "SQL").contains(a.method()))
            throw new BusinessException(ErrorCode.RULE_INVALID);
        if (a.method().equals("SQL")) {
            if (a.customSql() == null
                    || a.customSql().isBlank()
                    || a.customSql().length() > 16384
                    || !a.columns().isEmpty()
                    || !a.filters().isEmpty()
                    || !a.orderBy().isEmpty()) throw new BusinessException(ErrorCode.RULE_INVALID);
        } else if (a.customSql() != null
                || !a.parameters().isEmpty()
                || a.method().equals("ORDERED") && a.orderBy().isEmpty()
                || a.method().equals("FIRST") && !a.orderBy().isEmpty())
            throw new BusinessException(ErrorCode.RULE_INVALID);
        if (a.columns().stream().distinct().count() != a.columns().size())
            throw new BusinessException(ErrorCode.RULE_INVALID);
        a.columns().forEach(this::identifier);
        for (var f : a.filters()) {
            if (f == null
                    || f.operator() == null
                    || !Set.of(
                                    "EQUALS",
                                    "NOT_EQUALS",
                                    "GT",
                                    "GTE",
                                    "LT",
                                    "LTE",
                                    "IS_NULL",
                                    "IS_NOT_NULL")
                            .contains(f.operator())) throw bad();
            identifier(f.column());
            if (f.operator().startsWith("IS_") ? f.value() != null : f.value() == null) throw bad();
        }
        for (var o : a.orderBy()) {
            if (o == null || o.descending() == null) throw bad();
            identifier(o.column());
        }
        a.masks()
                .forEach(
                        (k, v) -> {
                            identifier(k);
                            if (v == null || !Set.of("DENY", "REDACT").contains(v)) throw bad();
                        });
    }

    public Selection select(MetaObjectRow object) {
        for (var rule : mapper.rules(object.sourceId()))
            if (rule.enabled()) {
                var condition = codec.read(rule.conditionJson(), RuleCondition.class);
                if (condition == null || conditions.matches(condition, object))
                    return new Selection(rule, codec.read(rule.actionJson(), SampleAction.class));
            }
        return null;
    }

    /** Immutable rule/config inputs for one platform snapshot, never retained across requests. */
    public final class RuleSnapshot {
        private final SourceRow source;
        private final Long revision;
        private final List<Selection> selections;
        private final List<RuleCondition> predicates;

        private RuleSnapshot(SourceRow source) {
            this.source = source;
            var config = mapper.config(source.id());
            this.revision = config == null ? null : config.rowRevision();
            var rules = mapper.rules(source.id()).stream().filter(r -> r.enabled()).toList();
            this.selections =
                    rules.stream()
                            .map(
                                    r ->
                                            new Selection(
                                                    r,
                                                    codec.read(r.actionJson(), SampleAction.class)))
                            .toList();
            this.predicates =
                    rules.stream()
                            .map(r -> codec.read(r.conditionJson(), RuleCondition.class))
                            .toList();
        }

        public Selection select(MetaObjectRow object) {
            for (int i = 0; i < selections.size(); i++)
                if (predicates.get(i) == null || conditions.matches(predicates.get(i), object))
                    return selections.get(i);
            return null;
        }

        public String fingerprint(MetaObjectRow object, Selection selection) {
            return fingerprintValues(source, object, selection, revision);
        }
    }

    public RuleSnapshot snapshot(SourceRow source) {
        return new RuleSnapshot(source);
    }

    public String fingerprint(SourceRow source, MetaObjectRow object, Selection rule) {
        var config = mapper.config(source.id());
        return fingerprintValues(
                source, object, rule, config == null ? null : config.rowRevision());
    }

    private String fingerprintValues(
            SourceRow source, MetaObjectRow object, Selection rule, Long revision) {
        return codec.hash(
                codec.write(
                        Arrays.asList(
                                source.rowRevision(),
                                object.structureHash(),
                                revision,
                                rule == null ? null : rule.row().id(),
                                rule == null ? null : rule.row().rowRevision(),
                                rule == null ? null : rule.action())));
    }

    public QueryTable target(
            SourceRow source,
            MetaObjectRow object,
            SourceConnection connection,
            Selection selected) {
        table(object);
        String catalog = object.catalogName(),
                schema = object.schemaName(),
                name = object.objectName();
        if (schema == null
                || catalog != null && !catalog.equals(connection.database())
                || connection.type() == DatabaseType.MYSQL && !schema.equals(connection.database()))
            throw new BusinessException(ErrorCode.SAMPLE_SCHEMA_MISMATCH);
        var columns = metadata.columns(object.id());
        Map<String, String> masks = selected == null ? Map.of() : selected.action().masks();
        if (masks.keySet().stream()
                .anyMatch(k -> columns.stream().noneMatch(c -> c.name().equals(k))))
            throw new BusinessException(ErrorCode.SAMPLE_SCHEMA_MISMATCH);
        return new QueryTable(
                object.resourceKey(),
                object.catalogName(),
                object.schemaName(),
                object.objectName(),
                catalog,
                schema,
                name,
                columns.stream()
                        .map(
                                c ->
                                        new QueryTable.Column(
                                                c.name(),
                                                c.normalizedType(),
                                                masks.getOrDefault(c.name(), "NONE")))
                        .toList());
    }

    private void table(MetaObjectRow row) {
        if (!Set.of("TABLE", "VIEW").contains(row.objectType()))
            throw new BusinessException(ErrorCode.BAD_REQUEST);
    }

    public SamplePreview preview(long actor, long source) {
        return transactions.execute(
                () -> {
                    permissions.require(actor, "RULE_MANAGE", source);
                    SourceRow src = sources.require(source);
                    List<SamplePreview.Match> matches = new ArrayList<>();
                    for (var object : metadata.all(source))
                        if (Set.of("TABLE", "VIEW").contains(object.objectType())
                                && permissions.allowed(
                                        actor, "RESOURCE_READ", permissions.target(object))) {
                            var selected = select(object);
                            String state = "NOT_CONFIGURED";
                            if (selected != null) {
                                try {
                                    target(src, object, connection(src), selected);
                                    state = "CONFIGURED";
                                } catch (BusinessException e) {
                                    state = e.code().name();
                                }
                            }
                            matches.add(
                                    new SamplePreview.Match(
                                            object.id().toString(),
                                            object.objectName(),
                                            selected == null
                                                    ? null
                                                    : selected.row().id().toString(),
                                            selected == null ? null : selected.row().name(),
                                            state));
                        }
                    return new SamplePreview(src.contentRevision().toString(), matches);
                });
    }
}
