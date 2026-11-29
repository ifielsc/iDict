// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.source;

import com.ifielsc.idict.common.BusinessException;
import com.ifielsc.idict.common.ErrorCode;
import com.ifielsc.idict.common.PageResult;
import com.ifielsc.idict.common.SafeDiagnostics;
import com.ifielsc.idict.common.Validation;
import com.ifielsc.idict.contract.source.SourceDTO;
import com.ifielsc.idict.contract.source.SourceRequest;
import com.ifielsc.idict.core.audit.AuditService;
import com.ifielsc.idict.core.support.IdAllocator;
import com.ifielsc.idict.core.support.ManagementTransactions;
import com.ifielsc.idict.core.support.ManagementValues;
import com.ifielsc.idict.core.support.OperationalSettings;
import com.ifielsc.idict.infra.entity.SourceRow;
import com.ifielsc.idict.infra.mapper.CatalogMapper;
import com.ifielsc.idict.infra.mapper.MetadataMapper;
import com.ifielsc.idict.infra.mapper.SourceMapper;
import com.ifielsc.idict.infra.security.CredentialCipher;
import com.ifielsc.idict.spi.CollectionException;
import com.ifielsc.idict.spi.DatabaseType;
import com.ifielsc.idict.spi.ReadScope;
import com.ifielsc.idict.spi.SourceConnection;
import com.ifielsc.idict.spi.SourceConnector;

import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class SourceService {
    private final com.ifielsc.idict.core.permission.PermissionService permissions;
    private final OperationalSettings settings;
    private final SourceMapper sources;
    private final CatalogMapper catalogMapper;
    private final MetadataMapper metadata;
    private final IdAllocator ids;
    private final ManagementTransactions transactions;
    private final CredentialCipher cipher;
    private final SourceLocks locks;
    private final Clock clock;
    private final AuditService audit;
    private final List<SourceConnector> connectors;
    private final List<SourceConfigurationListener> configurationListeners;

    public SourceService(
            SourceMapper sources,
            com.ifielsc.idict.core.permission.PermissionService permissions,
            CatalogMapper catalogMapper,
            MetadataMapper metadata,
            IdAllocator ids,
            ManagementTransactions transactions,
            CredentialCipher cipher,
            SourceLocks locks,
            Clock clock,
            AuditService audit,
            List<SourceConnector> connectors,
            List<SourceConfigurationListener> configurationListeners,
            OperationalSettings settings) {
        this.settings = settings;
        this.sources = sources;
        this.permissions = permissions;
        this.catalogMapper = catalogMapper;
        this.metadata = metadata;
        this.ids = ids;
        this.transactions = transactions;
        this.cipher = cipher;
        this.locks = locks;
        this.clock = clock;
        this.audit = audit;
        this.connectors = connectors;
        this.configurationListeners = configurationListeners;
    }

    public PageResult<SourceDTO> queryPage(int page, int size, String keywords) {
        int offset = ManagementValues.offset(page, size);
        String term = ManagementValues.term(keywords);
        return new PageResult<>(
                sources.page(term, offset, size).stream().map(this::dto).toList(),
                sources.count(term),
                page,
                size);
    }

    public PageResult<SourceDTO> queryPage(long actor, int page, int size, String keywords) {
        int offset = ManagementValues.offset(page, size);
        return transactions.execute(
                () -> {
                    var rows = catalogMapper.managedSources(actor, ManagementValues.term(keywords));
                    return new PageResult<>(
                            rows.stream()
                                    .skip(offset)
                                    .limit(size)
                                    .map(row -> dto(row, actor))
                                    .toList(),
                            rows.size(),
                            page,
                            size);
                });
    }

    public SourceDTO getDetail(long id) {
        return dto(require(id));
    }

    public SourceRow require(long id) {
        var row = sources.find(id);
        if (row == null) throw new BusinessException(ErrorCode.NOT_FOUND);
        return row;
    }

    public long create(SourceRequest request, long actor) {
        validate(request);
        long id =
                transactions.execute(
                        () -> {
                            long value = ids.next("source");
                            var row = row(value, request, null);
                            sources.insert(row);
                            sources.insertConnection(row, ids.next("connection"));
                            return value;
                        });
        audit.record(actor, "SOURCE_CREATE", id);
        return id;
    }

    public void update(long id, SourceRequest request, long actor) {
        validate(request);
        locks.with(
                id,
                () ->
                        transactions.execute(
                                () -> {
                                    var old = require(id);
                                    if (!old.dbType().equals(request.databaseType())
                                            || !old.databaseName().equals(request.databaseName()))
                                        throw new BusinessException(ErrorCode.BAD_REQUEST);
                                    var row = row(id, request, old);
                                    if (sources.update(row) != 1)
                                        throw new BusinessException(ErrorCode.CONFLICT);
                                    sources.updateConnection(row);
                                    configurationListeners.forEach(
                                            listener -> listener.sourceUpdated(id));
                                    return null;
                                }));
        audit.record(actor, "SOURCE_UPDATE", id);
    }

    public void test(long id) {
        locks.with(
                id,
                () -> {
                    SourceRow row = require(id);
                    try {
                        connector(row).test(connection(row), scope(row));
                    } catch (CollectionException ex) {
                        throw failure(ex);
                    }
                    return null;
                });
    }

    public SourceConnector connector(SourceRow row) {
        return connector(row.dbType());
    }

    private SourceConnector connector(String databaseType) {
        return connectors.stream()
                .filter(c -> c.type().name().equals(databaseType))
                .findFirst()
                .orElseThrow(() -> new BusinessException(ErrorCode.SOURCE_UNSUPPORTED));
    }

    /**
     * Tests the submitted draft without allocating IDs, storing credentials or merging metadata.
     */
    public void testDraft(Long id, SourceRequest request, long actor) {
        permissions.require(actor, "DATASOURCE_MANAGE", id);
        validate(request);
        if (id == null) {
            testDraftConnection(request, null);
            return;
        }
        locks.with(
                id,
                () -> {
                    var old = require(id);
                    if (!old.rowRevision().equals(Validation.id(request.revision())))
                        throw new BusinessException(ErrorCode.CONFLICT);
                    if (!old.dbType().equals(request.databaseType())
                            || !old.databaseName().equals(request.databaseName()))
                        throw new BusinessException(ErrorCode.BAD_REQUEST);
                    testDraftConnection(request, old);
                    return null;
                });
    }

    private void testDraftConnection(SourceRequest request, SourceRow old) {
        String password =
                switch (request.credentialAction()) {
                    case "KEEP" -> {
                        if (old == null) throw new BusinessException(ErrorCode.BAD_REQUEST);
                        yield cipher.decrypt(old.id(), old.credentialCipher());
                    }
                    case "REPLACE" -> request.password();
                    case "CLEAR" -> "";
                    default -> throw new BusinessException(ErrorCode.BAD_REQUEST);
                };
        var connection =
                new SourceConnection(
                        DatabaseType.valueOf(request.databaseType()),
                        request.host(),
                        request.port(),
                        request.databaseName(),
                        request.username(),
                        password,
                        request.tls(),
                        settings.source().connectTimeout(),
                        settings.source().readTimeout());
        try {
            connector(request.databaseType())
                    .test(connection, scope(request.databaseName(), request.schemaName()));
        } catch (CollectionException ex) {
            throw failure(ex);
        }
    }

    public SourceConnection connection(SourceRow row) {
        return connection(row, row.username(), cipher.decrypt(row.id(), row.credentialCipher()));
    }

    public SourceConnection connection(SourceRow row, String username, String password) {
        return new SourceConnection(
                DatabaseType.valueOf(row.dbType()),
                row.host(),
                row.port(),
                row.databaseName(),
                username,
                password,
                row.tls(),
                settings.source().connectTimeout(),
                settings.source().readTimeout());
    }

    public ReadScope scope(SourceRow row) {
        return scope(row.databaseName(), row.schemaName());
    }

    private ReadScope scope(String database, String schema) {
        return new ReadScope(
                database,
                schema,
                10000,
                200000,
                32L * 1024 * 1024,
                30,
                settings.metadata().collectionTimeout());
    }

    public static BusinessException failure(CollectionException ex) {
        LoggerFactory.getLogger(SourceService.class)
                .warn(
                        "Source operation failed traceId={} code={} failure={}",
                        org.slf4j.MDC.get("traceId"),
                        ex.code(),
                        SafeDiagnostics.describe(ex));
        try {
            return new BusinessException(ErrorCode.valueOf(ex.code()));
        } catch (IllegalArgumentException invalid) {
            return new BusinessException(ErrorCode.SOURCE_CONNECTION_FAILED);
        }
    }

    private SourceRow row(long id, SourceRequest r, SourceRow old) {
        String secret =
                switch (r.credentialAction()) {
                    case "KEEP" -> {
                        if (old == null) throw new BusinessException(ErrorCode.BAD_REQUEST);
                        yield old.credentialCipher();
                    }
                    case "CLEAR" -> null;
                    case "REPLACE" -> cipher.encrypt(id, r.password());
                    default -> throw new BusinessException(ErrorCode.BAD_REQUEST);
                };
        LocalDateTime now = LocalDateTime.now(clock);
        return new SourceRow(
                id,
                r.name().trim(),
                r.enabled(),
                r.schemaName(),
                r.databaseType(),
                r.host(),
                r.port(),
                r.databaseName(),
                r.username(),
                secret,
                r.tls(),
                old == null ? 1L : Validation.id(r.revision()),
                old == null ? 1L : old.contentRevision(),
                old == null ? now : old.createdAt(),
                now,
                old == null ? null : old.lastSyncAt());
    }

    private void validate(SourceRequest r) {
        try {
            DatabaseType.valueOf(r.databaseType());
        } catch (Exception ex) {
            throw new BusinessException(ErrorCode.BAD_REQUEST);
        }
        if (r.name() == null
                || r.name().isBlank()
                || r.name().length() > 128
                || r.enabled() == null
                || r.tls() == null
                || r.port() == null
                || r.port() < 1
                || r.port() > 65535
                || r.host() == null
                || r.host().length() > 253
                || !r.host().matches("[A-Za-z0-9][A-Za-z0-9.:-]*")
                || r.databaseName() == null
                || !r.databaseName().matches("[\\p{L}\\p{N}_.$-]{1,128}")
                || r.schemaName() == null
                || r.schemaName().isBlank()
                || r.schemaName().length() > 128
                || r.schemaName().indexOf(0) >= 0
                || r.username() == null
                || r.username().isBlank()
                || r.username().length() > 128) throw new BusinessException(ErrorCode.BAD_REQUEST);
        if (r.credentialAction() == null
                || !List.of("KEEP", "CLEAR", "REPLACE").contains(r.credentialAction())
                || ("REPLACE".equals(r.credentialAction())
                        ? r.password() == null
                                || r.password().isEmpty()
                                || r.password().length() > 1024
                        : r.password() != null)) throw new BusinessException(ErrorCode.BAD_REQUEST);
        if (r.databaseType().equals("MYSQL") && !r.databaseName().equals(r.schemaName()))
            throw new BusinessException(ErrorCode.BAD_REQUEST);
    }

    public SourceDTO getDetail(long id, long actor) {
        return dto(require(id), actor);
    }

    private SourceDTO dto(SourceRow row) {
        return dto(row, 0);
    }

    private SourceDTO dto(SourceRow row, long actor) {
        return new SourceDTO(
                row.id().toString(),
                row.name(),
                row.enabled(),
                row.dbType(),
                row.host(),
                row.port(),
                row.databaseName(),
                row.schemaName(),
                row.username(),
                row.credentialCipher() != null,
                row.tls(),
                row.rowRevision().toString(),
                ManagementValues.time(row.createdAt()),
                ManagementValues.time(row.updatedAt()),
                row.lastSyncAt() == null ? null : ManagementValues.time(row.lastSyncAt()),
                metadata.count(row.id(), null, null),
                List.of("SYSTEM_MANAGE").stream()
                        .filter(
                                a ->
                                        permissions.allowed(
                                                actor,
                                                a,
                                                new com.ifielsc.idict.core.permission
                                                        .PermissionService.Target(
                                                        row.id(), null, null)))
                        .toList());
    }
}
