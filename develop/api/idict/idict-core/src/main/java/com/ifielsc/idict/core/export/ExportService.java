// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.export;

import com.ifielsc.idict.common.BusinessException;
import com.ifielsc.idict.common.ErrorCode;
import com.ifielsc.idict.common.PageResult;
import com.ifielsc.idict.common.SafeDiagnostics;
import com.ifielsc.idict.common.Validation;
import com.ifielsc.idict.contract.export.DdlReport;
import com.ifielsc.idict.contract.export.ExportDTO;
import com.ifielsc.idict.contract.export.ExportObject;
import com.ifielsc.idict.contract.export.ExportPreview;
import com.ifielsc.idict.contract.export.ExportRequest;
import com.ifielsc.idict.core.audit.AuditService;
import com.ifielsc.idict.core.catalog.CatalogBatch;
import com.ifielsc.idict.core.catalog.CatalogService;
import com.ifielsc.idict.core.catalog.MetadataCodec;
import com.ifielsc.idict.core.catalog.MetadataStore;
import com.ifielsc.idict.core.knowledge.AttachmentService;
import com.ifielsc.idict.core.knowledge.NoteService;
import com.ifielsc.idict.core.permission.PermissionService;
import com.ifielsc.idict.core.source.SourceExtension;
import com.ifielsc.idict.core.source.SourceLocks;
import com.ifielsc.idict.core.support.IdAllocator;
import com.ifielsc.idict.core.support.ManagementTransactions;
import com.ifielsc.idict.core.support.ManagementValues;
import com.ifielsc.idict.core.support.OperationalSettings;
import com.ifielsc.idict.core.support.QueuedTask;
import com.ifielsc.idict.infra.entity.ExportRow;
import com.ifielsc.idict.infra.entity.MetaObjectRow;
import com.ifielsc.idict.infra.mapper.CatalogMapper;
import com.ifielsc.idict.infra.mapper.ExportMapper;
import com.ifielsc.idict.infra.mapper.KnowledgeMapper;
import com.ifielsc.idict.infra.mapper.SourceMapper;
import com.ifielsc.idict.spi.DatabaseType;
import com.ifielsc.idict.spi.DdlExporter;

import jakarta.annotation.PreDestroy;

import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

@Service
public class ExportService implements SourceExtension {
    public record Ref(long id, long source, String key, String hash, long revision) {}

    public record Manifest(
            List<Ref> objects,
            boolean archive,
            DocumentArtifact pdf,
            DocumentArtifact docx,
            DocumentArtifact xlsx,
            SqlArtifact sql) {
        public Manifest(List<Ref> objects, boolean archive) {
            this(objects, archive, null, null, null, null);
        }

        public Manifest(
                List<Ref> objects,
                boolean archive,
                DocumentArtifact pdf,
                DocumentArtifact docx,
                DocumentArtifact xlsx) {
            this(objects, archive, pdf, docx, xlsx, null);
        }
    }

    public record SqlArtifact(
            int version,
            String filename,
            String sourceName,
            Long fileSizeBytes,
            DdlReport report) {}

    private static final int SQL_POLICY_VERSION = 1;
    private static final Set<String> DOWNLOADABLE =
            Set.of("SUCCESS", "SUCCESS_WITH_WARNINGS", "PARTIAL_SUCCESS");

    public record DocumentSource(long id, String label, String filename) {}

    public record DocumentArtifact(
            int version, String filename, List<DocumentSource> sources, Long fileSizeBytes) {}

    private static final int PDF_POLICY_VERSION = 2;
    private static final int DOCX_POLICY_VERSION = 2;
    private static final int XLSX_POLICY_VERSION = 1;

    private static boolean styledDocument(String format) {
        return "PDF".equals(format) || "DOCX".equals(format) || "XLSX".equals(format);
    }

    private static DocumentArtifact artifact(String format, Manifest manifest) {
        return switch (format) {
            case "PDF" -> manifest.pdf();
            case "DOCX" -> manifest.docx();
            case "XLSX" -> manifest.xlsx();
            default -> null;
        };
    }

    private static int documentPolicy(String format) {
        return switch (format) {
            case "PDF" -> PDF_POLICY_VERSION;
            case "DOCX" -> DOCX_POLICY_VERSION;
            case "XLSX" -> XLSX_POLICY_VERSION;
            case "DDL" -> SQL_POLICY_VERSION;
            default -> throw new IllegalArgumentException();
        };
    }

    public record Download(byte[] bytes, String filename, String mime) {}

    private final OperationalSettings settings;
    private final ExportMapper mapper;
    private final CatalogMapper catalog;
    private final CatalogBatch batch;
    private final CatalogService details;
    private final SourceMapper sources;
    private final KnowledgeMapper knowledge;
    private final NoteService notes;
    private final MetadataStore store;
    private final PermissionService permissions;
    private final AttachmentService attachments;
    private final MetadataCodec codec;
    private final ManagementTransactions tx;
    private final IdAllocator ids;
    private final SourceLocks locks;
    private final ExportFiles files;
    private final ExportRenderer renderer;
    private final WordPagination wordPagination;
    private final Clock clock;
    private final AuditService audit;
    private final Set<Long> activeUsers = ConcurrentHashMap.newKeySet();
    private final Map<Long, List<String>> deleted = new ConcurrentHashMap<>();
    private final ThreadPoolExecutor executor =
            new ThreadPoolExecutor(
                    2,
                    2,
                    0,
                    TimeUnit.SECONDS,
                    new ArrayBlockingQueue<>(8),
                    Thread.ofPlatform().daemon().name("idict-export-", 0).factory(),
                    new ThreadPoolExecutor.AbortPolicy());

    public ExportService(
            ExportMapper mapper,
            CatalogMapper catalog,
            CatalogBatch batch,
            CatalogService details,
            SourceMapper sources,
            KnowledgeMapper knowledge,
            NoteService notes,
            MetadataStore store,
            PermissionService permissions,
            AttachmentService attachments,
            MetadataCodec codec,
            ManagementTransactions tx,
            IdAllocator ids,
            SourceLocks locks,
            ExportFiles files,
            ExportRenderer renderer,
            WordPagination wordPagination,
            Clock clock,
            AuditService audit,
            OperationalSettings settings) {
        this.settings = settings;
        this.mapper = mapper;
        this.catalog = catalog;
        this.batch = batch;
        this.details = details;
        this.sources = sources;
        this.knowledge = knowledge;
        this.notes = notes;
        this.store = store;
        this.permissions = permissions;
        this.attachments = attachments;
        this.codec = codec;
        this.tx = tx;
        this.ids = ids;
        this.locks = locks;
        this.files = files;
        this.renderer = renderer;
        this.wordPagination = wordPagination;
        this.clock = clock;
        this.audit = audit;
    }

    public ExportDTO create(long actor, ExportRequest request) {
        validate(request);
        cleanup();
        if (!activeUsers.add(actor)) throw new BusinessException(ErrorCode.EXPORT_BUSY);
        var held = new ArrayList<AutoCloseable>();
        try {
            var selected = select(actor, request);
            for (long source :
                    selected.stream().map(MetaObjectRow::sourceId).distinct().sorted().toList())
                held.add(locks.acquireQuery(source));
            ExportRow row =
                    tx.execute(
                            () -> {
                                var refs = new ArrayList<Ref>();
                                for (var original : selected) {
                                    var current =
                                            permissions.object(
                                                    actor, original.id(), action(request));
                                    if (!includeHidden(actor, request.includeHidden())
                                            && !permissions.visibleToUsers(
                                                    current.sourceId(), current.resourceKey()))
                                        throw new BusinessException(ErrorCode.EXPORT_STALE);
                                    refs.add(
                                            new Ref(
                                                    current.id(),
                                                    current.sourceId(),
                                                    current.resourceKey(),
                                                    current.structureHash(),
                                                    sources.find(current.sourceId())
                                                            .contentRevision()));
                                }
                                var now = LocalDateTime.now(clock);
                                var created =
                                        new ExportRow(
                                                ids.next("export"),
                                                actor,
                                                request.format(),
                                                request.locale(),
                                                "RUNNING",
                                                codec.write(request),
                                                codec.write(
                                                        new Manifest(
                                                                refs,
                                                                false,
                                                                request.format().equals("PDF")
                                                                        ? documentArtifact(
                                                                                actor, selected,
                                                                                request, now)
                                                                        : null,
                                                                request.format().equals("DOCX")
                                                                        ? documentArtifact(
                                                                                actor, selected,
                                                                                request, now)
                                                                        : null,
                                                                request.format().equals("XLSX")
                                                                        ? documentArtifact(
                                                                                actor, selected,
                                                                                request, now)
                                                                        : null,
                                                                request.format().equals("DDL")
                                                                        ? new SqlArtifact(
                                                                                SQL_POLICY_VERSION,
                                                                                documentArtifact(
                                                                                                actor,
                                                                                                selected,
                                                                                                request,
                                                                                                now)
                                                                                        .filename(),
                                                                                sources.find(
                                                                                                selected.getFirst()
                                                                                                        .sourceId())
                                                                                        .name(),
                                                                                null,
                                                                                null)
                                                                        : null)),
                                                permissions.version(actor),
                                                refs.size(),
                                                now,
                                                null,
                                                now.plus(settings.export().retention()),
                                                null,
                                                UUID.randomUUID().toString().replace("-", ""));
                                mapper.insert(created);
                                refs.stream()
                                        .map(Ref::source)
                                        .distinct()
                                        .forEach(s -> mapper.link(created.id(), s));
                                return created;
                            });
            try {
                executor.execute(
                        new QueuedTask(
                                () -> run(row, held),
                                () -> {
                                    try {
                                        tx.execute(
                                                () ->
                                                        mapper.finish(
                                                                row.id(),
                                                                "FAILED",
                                                                "EXPORT_INTERRUPTED",
                                                                LocalDateTime.now(clock)));
                                        audit.record(
                                                actor,
                                                "EXPORT_FINISH",
                                                row.id(),
                                                "EXPORT_INTERRUPTED",
                                                null);
                                    } finally {
                                        release(held);
                                        activeUsers.remove(actor);
                                    }
                                }));
            } catch (RejectedExecutionException e) {
                tx.execute(
                        () ->
                                mapper.finish(
                                        row.id(),
                                        "FAILED",
                                        "EXPORT_BUSY",
                                        LocalDateTime.now(clock)));
                throw new BusinessException(ErrorCode.EXPORT_BUSY);
            }
            audit.record(actor, "EXPORT_CREATE", row.id(), "OK", "objects=" + row.objectCount());
            return dto(row);
        } catch (RuntimeException e) {
            release(held);
            activeUsers.remove(actor);
            throw e;
        }
    }

    private boolean includeHidden(long actor, Boolean include) {
        if (Boolean.TRUE.equals(include) && !permissions.admin(actor))
            throw new BusinessException(ErrorCode.FORBIDDEN);
        return Boolean.TRUE.equals(include);
    }

    private List<MetaObjectRow> select(long actor, ExportRequest r) {
        boolean hidden = includeHidden(actor, r.includeHidden());
        List<MetaObjectRow> rows;
        if (r.objectIds() != null) {
            rows =
                    r.objectIds().stream()
                            .map(id -> permissions.object(actor, Validation.id(id), action(r)))
                            .toList();
            if (rows.stream().map(MetaObjectRow::sourceId).distinct().count() != 1
                    || r.sourceId() != null
                            && rows.stream()
                                    .anyMatch(o -> o.sourceId() != Validation.id(r.sourceId())))
                throw new BusinessException(ErrorCode.EXPORT_INVALID);
        } else {
            Long source = r.sourceId() == null ? null : Validation.id(r.sourceId());
            rows =
                    catalog.exportVisible(
                            new CatalogMapper.ExportQuery(
                                    actor, source, null, null, action(r), hidden, 0, 1));
        }
        if (r.objectIds() != null)
            rows =
                    rows.stream()
                            .filter(
                                    o ->
                                            hidden
                                                    || permissions.visibleToUsers(
                                                            o.sourceId(), o.resourceKey()))
                            .toList();
        if (rows.isEmpty()
                || rows.stream().map(MetaObjectRow::id).distinct().count() != rows.size()
                || rows.stream().anyMatch(o -> !Set.of("TABLE", "VIEW").contains(o.objectType())))
            throw new BusinessException(ErrorCode.EXPORT_INVALID);
        return rows;
    }

    private void validate(ExportRequest r) {
        if (r == null
                || r.format() == null
                || !Set.of("XLSX", "DOCX", "PDF", "DDL").contains(r.format())
                || r.locale() == null
                || !Set.of("zh-CN", "en").contains(r.locale())
                || !styledDocument(r.format()) && r.includeSamples() == null
                || styledDocument(r.format()) && Boolean.TRUE.equals(r.includeSamples())
                || r.objectIds() != null && r.objectIds().isEmpty()
                || Boolean.TRUE.equals(r.allSources())
                || r.objectIds() == null && r.sourceId() == null)
            throw new BusinessException(ErrorCode.EXPORT_INVALID);
        if (r.format().equals("DDL")) {
            if (r.oracleCharacterMode() != null
                    && (!"CONVERT".equals(r.ddlMode())
                            || !"ORACLE".equals(r.targetType())
                            || !Set.of("STANDARD", "UNICODE").contains(r.oracleCharacterMode())))
                throw new BusinessException(ErrorCode.EXPORT_INVALID);
            if (Boolean.TRUE.equals(r.includeSamples())
                    || r.ddlMode() == null
                    || !Set.of("NATIVE", "CONVERT").contains(r.ddlMode())
                    || r.ddlMode().equals("CONVERT")
                            && (r.targetType() == null
                                    || !Set.of("MYSQL", "POSTGRESQL", "ORACLE", "SQLSERVER")
                                            .contains(r.targetType()))
                    || r.ddlMode().equals("NATIVE") && r.targetType() != null
                    || r.targetSchema() != null
                            && (r.targetSchema().strip().length() > 128
                                    || r.targetSchema().strip().chars().anyMatch(c -> c < 32)))
                throw new BusinessException(ErrorCode.EXPORT_INVALID);
        } else if (r.ddlMode() != null
                || r.targetType() != null
                || r.targetSchema() != null
                || r.oracleCharacterMode() != null)
            throw new BusinessException(ErrorCode.EXPORT_INVALID);
    }

    public ExportPreview preview(long actor, ExportRequest request) {
        validate(request);
        var rows = select(actor, request);
        var groups = new LinkedHashMap<Long, List<MetaObjectRow>>();
        rows.forEach(
                o -> groups.computeIfAbsent(o.sourceId(), ignored -> new ArrayList<>()).add(o));
        return new ExportPreview(
                rows.size(),
                false,
                groups.entrySet().stream()
                        .map(
                                e ->
                                        new ExportPreview.Source(
                                                e.getKey().toString(),
                                                sources.find(e.getKey()).name(),
                                                e.getValue().size(),
                                                (int)
                                                        e.getValue().stream()
                                                                .filter(
                                                                        o ->
                                                                                o.objectType()
                                                                                        .equals(
                                                                                                "TABLE"))
                                                                .count(),
                                                (int)
                                                        e.getValue().stream()
                                                                .filter(
                                                                        o ->
                                                                                o.objectType()
                                                                                        .equals(
                                                                                                "VIEW"))
                                                                .count()))
                        .toList(),
                request.format().equals("DDL")
                        ? prepareSql(actor, rows, request).report(request.locale())
                        : null);
    }

    public PageResult<ExportObject> objects(
            long actor,
            String sourceId,
            String kind,
            String term,
            String format,
            int pageNo,
            int pageSize) {
        return objects(actor, sourceId, kind, term, format, pageNo, pageSize, false);
    }

    public PageResult<ExportObject> objects(
            long actor,
            String sourceId,
            String kind,
            String term,
            String format,
            int pageNo,
            int pageSize,
            boolean includeHidden) {
        boolean hidden = includeHidden(actor, includeHidden);
        if (sourceId == null
                || sourceId.isBlank()
                || !Set.of("XLSX", "DOCX", "PDF", "DDL").contains(format)
                || pageNo < 1
                || pageSize < 1
                || pageSize > 100
                || term != null && term.length() > 128
                || kind != null && !Set.of("TABLE", "VIEW").contains(kind))
            throw new BusinessException(ErrorCode.EXPORT_INVALID);
        var action = format.equals("DDL") ? "DDL_EXPORT" : "DOCUMENT_EXPORT";
        return tx.execute(
                () -> {
                    var query =
                            new CatalogMapper.ExportQuery(
                                    actor,
                                    Validation.id(sourceId),
                                    kind,
                                    ManagementValues.term(term),
                                    action,
                                    hidden,
                                    ManagementValues.offset(pageNo, pageSize),
                                    pageSize);
                    var rows = catalog.exportPage(query);
                    var objectNotes = batch.objectNotes(rows);
                    var source = sources.find(query.source());
                    var page =
                            rows.stream()
                                    .map(
                                            o ->
                                                    new ExportObject(
                                                            o.id().toString(),
                                                            o.sourceId().toString(),
                                                            source.name(),
                                                            o.schemaName(),
                                                            o.objectName(),
                                                            o.objectType(),
                                                            notes.effective(
                                                                    objectNotes.get(
                                                                            CatalogBatch.Key.of(o)),
                                                                    o.sourceComment())))
                                    .toList();
                    return new PageResult<>(page, catalog.exportCount(query), pageNo, pageSize);
                });
    }

    private String action(ExportRequest r) {
        return r.format().equals("DDL") ? "DDL_EXPORT" : "DOCUMENT_EXPORT";
    }

    private void check(ExportRow row) {
        if (Thread.currentThread().isInterrupted())
            throw new BusinessException(ErrorCode.EXPORT_INTERRUPTED);
        if (obsoleteExport(row)
                || !row.expiresAt().isAfter(LocalDateTime.now(clock))
                || !row.policyVersion().equals(permissions.version(row.requestedBy())))
            throw new BusinessException(ErrorCode.EXPORT_STALE);
        var request = codec.read(row.requestJson(), ExportRequest.class);
        boolean hidden = includeHidden(row.requestedBy(), request.includeHidden());
        for (var ref : codec.read(row.manifestJson(), Manifest.class).objects()) {
            var current = permissions.object(row.requestedBy(), ref.id(), action(request));
            if ((!hidden && !permissions.visibleToUsers(current.sourceId(), current.resourceKey()))
                    || !ref.key().equals(current.resourceKey())
                    || !ref.hash().equals(current.structureHash())
                    || sources.find(ref.source()) == null
                    || sources.find(ref.source()).contentRevision() != ref.revision())
                throw new BusinessException(ErrorCode.EXPORT_STALE);
            if (Boolean.TRUE.equals(request.includeSamples()))
                permissions.object(row.requestedBy(), ref.id(), "SAMPLE_READ");
        }
    }

    private void run(ExportRow row, List<AutoCloseable> held) {
        try {
            check(row);
            var request = codec.read(row.requestJson(), ExportRequest.class);
            var manifest = codec.read(row.manifestJson(), Manifest.class);
            if (styledDocument(request.format())) {
                byte[] output = renderDocument(row, request, manifest);
                check(row);
                files.write(row.storageKey(), output);
                var document = artifact(row.format(), manifest);
                var updated =
                        new DocumentArtifact(
                                document.version(),
                                document.filename(),
                                document.sources(),
                                (long) output.length);
                var finished =
                        new Manifest(
                                manifest.objects(),
                                manifest.archive(),
                                row.format().equals("PDF") ? updated : manifest.pdf(),
                                row.format().equals("DOCX") ? updated : manifest.docx(),
                                row.format().equals("XLSX") ? updated : manifest.xlsx());
                tx.execute(
                        () -> {
                            check(row);
                            return mapper.finishDocument(
                                    row.id(), codec.write(finished), LocalDateTime.now(clock));
                        });
                audit.record(
                        row.requestedBy(),
                        "EXPORT_FINISH",
                        row.id(),
                        "SUCCESS",
                        "objects=" + row.objectCount());
                return;
            }
            var selected =
                    manifest.objects().stream()
                            .map(
                                    ref ->
                                            permissions.object(
                                                    row.requestedBy(), ref.id(), "DDL_EXPORT"))
                            .toList();
            var plan = prepareSql(row.requestedBy(), selected, request);
            var report = plan.report(row.locale());
            var sql = manifest.sql();
            var result =
                    DdlSql.render(
                            plan.outputs(),
                            plan.names(),
                            sql.sourceName(),
                            plan.sourceType(),
                            request,
                            ManagementValues.time(row.startedAt()));
            check(row);
            if (!result.status().equals("FAILED")) files.write(row.storageKey(), result.bytes());
            var completed =
                    new SqlArtifact(
                            sql.version(),
                            sql.filename(),
                            sql.sourceName(),
                            result.status().equals("FAILED") ? null : (long) result.bytes().length,
                            report);
            var finished =
                    new Manifest(
                            manifest.objects(),
                            false,
                            manifest.pdf(),
                            manifest.docx(),
                            manifest.xlsx(),
                            completed);
            tx.execute(
                    () -> {
                        check(row);
                        return mapper.finishSql(
                                row.id(),
                                result.status(),
                                result.status().equals("FAILED") ? "EXPORT_NO_SQL" : null,
                                codec.write(finished),
                                LocalDateTime.now(clock));
                    });
            audit.record(
                    row.requestedBy(),
                    "EXPORT_FINISH",
                    row.id(),
                    result.status(),
                    "objects=" + row.objectCount());
        } catch (Exception e) {
            LoggerFactory.getLogger(ExportService.class)
                    .warn(
                            "Export failed exportId={} code={} failure={}",
                            row.id(),
                            failureCode(e),
                            SafeDiagnostics.describe(e));
            try {
                files.remove(row.storageKey());
            } catch (Exception ignored) {
            }
            tx.execute(
                    () ->
                            mapper.finish(
                                    row.id(),
                                    "FAILED",
                                    failureCode(e).name(),
                                    LocalDateTime.now(clock)));
            audit.record(
                    row.requestedBy(),
                    "EXPORT_FINISH",
                    row.id(),
                    "FAILED",
                    "objects=" + row.objectCount());
        } finally {
            release(held);
            activeUsers.remove(row.requestedBy());
        }
    }

    private record SqlPlan(
            List<DdlExporter.Output> outputs, Map<String, String> names, DatabaseType sourceType) {
        DdlReport report(String locale) {
            return DdlSql.report(outputs, names, locale);
        }
    }

    private static ErrorCode failureCode(Exception failure) {
        if (failure instanceof BusinessException business)
            return switch (business.code()) {
                case FORBIDDEN, UNAUTHENTICATED, NOT_FOUND, EXPORT_STALE -> ErrorCode.EXPORT_STALE;
                default -> business.code();
            };
        return failure instanceof InterruptedException
                ? ErrorCode.EXPORT_INTERRUPTED
                : ErrorCode.EXPORT_FAILED;
    }

    private SqlPlan prepareSql(long actor, List<MetaObjectRow> rows, ExportRequest request) {
        var inputs = new ArrayList<DdlExporter.Input>();
        var names = new LinkedHashMap<String, String>();
        var source = sources.find(rows.getFirst().sourceId());
        var sourceType = DatabaseType.valueOf(source.dbType());
        long bytes = 0;
        for (var row : rows) {
            var current = permissions.object(actor, row.id(), "DDL_EXPORT");
            var raw = store.structure(current);
            bytes += codec.write(raw).getBytes(StandardCharsets.UTF_8).length;
            if (bytes > ExportFiles.MAX_BYTES || raw.columns().size() > 5000)
                throw new BusinessException(ErrorCode.EXPORT_INVALID);
            inputs.add(new DdlExporter.Input(row.resourceKey(), sourceType, raw));
            String schema =
                    sourceType == DatabaseType.MYSQL
                            ? raw.identity().catalog()
                            : raw.identity().schema();
            names.put(
                    row.resourceKey(),
                    (schema == null || schema.isBlank() ? "" : schema + ".") + row.objectName());
        }
        return new SqlPlan(renderer.prepareDdl(inputs, request), names, sourceType);
    }

    private String filename(ExportRow row) {
        var sql = codec.read(row.manifestJson(), Manifest.class).sql();
        if (row.format().equals("DDL") && sql != null) return sql.filename();
        if (styledDocument(row.format())) {
            var pdf = artifact(row.format(), codec.read(row.manifestJson(), Manifest.class));
            if (pdf != null) return pdf.filename();
        }
        boolean zip =
                row.format().equals("DDL")
                        || codec.read(row.manifestJson(), Manifest.class).archive();
        return "idict-"
                + row.id()
                + "-"
                + row.locale()
                + "."
                + (zip ? "zip" : row.format().toLowerCase(java.util.Locale.ROOT));
    }

    private void release(List<AutoCloseable> held) {
        for (var lock : held)
            try {
                lock.close();
            } catch (Exception ignored) {
            }
    }

    public List<ExportDTO> list(long actor) {
        cleanup();
        return mapper.forUser(actor).stream().limit(100).map(this::dto).toList();
    }

    public ExportDTO detail(long actor, long id) {
        return dto(own(actor, id));
    }

    private ExportRow own(long actor, long id) {
        var row = mapper.find(id);
        if (row == null || row.requestedBy() != actor)
            throw new BusinessException(ErrorCode.NOT_FOUND);
        return row;
    }

    public Download download(long actor, long id) {
        var row = own(actor, id);
        if (!DOWNLOADABLE.contains(row.status()))
            throw new BusinessException(ErrorCode.EXPORT_STALE);
        var held = new ArrayList<AutoCloseable>();
        try {
            for (long source :
                    codec.read(row.manifestJson(), Manifest.class).objects().stream()
                            .map(Ref::source)
                            .distinct()
                            .sorted()
                            .toList()) held.add(locks.acquireQuery(source));
            check(row);
            var bytes = files.read(row.storageKey());
            check(row);
            audit.record(actor, "EXPORT_DOWNLOAD", id, "OK", "objects=" + row.objectCount());
            return new Download(
                    bytes,
                    filename(row),
                    filename(row).endsWith(".zip")
                            ? "application/zip"
                            : switch (row.format()) {
                                case "PDF" -> "application/pdf";
                                case "DDL" -> "application/sql; charset=UTF-8";
                                case "XLSX" ->
                                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
                                case "DOCX" ->
                                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
                                default -> "application/zip";
                            });
        } catch (BusinessException e) {
            ErrorCode code = failureCode(e);
            // Only revocation, changed content or a missing artifact invalidate a download.
            if (code == ErrorCode.EXPORT_STALE) {
                tx.execute(
                        () -> mapper.finish(id, "INVALID", code.name(), LocalDateTime.now(clock)));
                try {
                    files.remove(row.storageKey());
                } catch (Exception ignored) {
                }
            }
            audit.record(actor, "EXPORT_DOWNLOAD", id, code.name(), null);
            throw new BusinessException(code);
        } finally {
            release(held);
        }
    }

    private ExportDTO dto(ExportRow r) {
        boolean obsolete = obsoleteExport(r);
        var pdf =
                styledDocument(r.format())
                        ? artifact(r.format(), codec.read(r.manifestJson(), Manifest.class))
                        : null;
        var sql = codec.read(r.manifestJson(), Manifest.class).sql();
        return new ExportDTO(
                r.id().toString(),
                r.format(),
                r.locale(),
                obsolete && DOWNLOADABLE.contains(r.status()) ? "INVALID" : r.status(),
                ManagementValues.time(r.startedAt()),
                r.finishedAt() == null ? null : ManagementValues.time(r.finishedAt()),
                ManagementValues.time(r.expiresAt()),
                obsolete && DOWNLOADABLE.contains(r.status()) ? "EXPORT_STALE" : r.errorCode(),
                r.objectCount(),
                filename(r),
                !obsolete && DOWNLOADABLE.contains(r.status())
                        ? (pdf != null
                                ? pdf.fileSizeBytes()
                                : sql != null ? sql.fileSizeBytes() : null)
                        : null,
                sql == null ? null : sql.report());
    }

    private boolean obsoleteExport(ExportRow row) {
        var manifest = codec.read(row.manifestJson(), Manifest.class);
        if (manifest.objects().stream().map(Ref::source).distinct().count() != 1) return true;
        if (row.format().equals("DDL"))
            return manifest.sql() != null && manifest.sql().version() != SQL_POLICY_VERSION;
        if (!styledDocument(row.format())) return false;
        var document = artifact(row.format(), manifest);
        return document == null || document.version() != documentPolicy(row.format());
    }

    private DocumentArtifact documentArtifact(
            long actor, List<MetaObjectRow> selected, ExportRequest request, LocalDateTime now) {
        var groups = new java.util.TreeMap<Long, List<MetaObjectRow>>();
        selected.forEach(
                o -> groups.computeIfAbsent(o.sourceId(), ignored -> new ArrayList<>()).add(o));
        var labels = new HashSet<String>();
        var filenames = new HashSet<String>();
        var planned = new ArrayList<DocumentSource>();
        String date = now.format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        String suffix =
                (request.format().equals("DDL")
                                ? "DDL"
                                : request.locale().equals("zh-CN") ? "数据字典" : "DataDictionary")
                        + "_"
                        + date;
        for (var group : groups.entrySet()) {
            String label = PdfExportNames.label(sources.find(group.getKey()).name(), labels);
            String prefix = label;
            if (group.getValue().size() == 1) {
                var object = group.getValue().getFirst();
                boolean duplicate =
                        catalog
                                        .exportVisible(
                                                new CatalogMapper.ExportQuery(
                                                        actor,
                                                        group.getKey(),
                                                        null,
                                                        null,
                                                        action(request),
                                                        Boolean.TRUE.equals(
                                                                request.includeHidden()),
                                                        0,
                                                        1))
                                        .stream()
                                        .filter(o -> o.objectName().equals(object.objectName()))
                                        .count()
                                > 1;
                prefix +=
                        "_"
                                + (duplicate
                                                && object.schemaName() != null
                                                && !object.schemaName().isBlank()
                                        ? object.schemaName() + "."
                                        : "")
                                + object.objectName();
            }
            planned.add(
                    new DocumentSource(
                            group.getKey(),
                            label,
                            PdfExportNames.file(
                                    prefix,
                                    suffix,
                                    request.format().equals("DDL")
                                            ? ".sql"
                                            : "."
                                                    + request.format()
                                                            .toLowerCase(java.util.Locale.ROOT),
                                    filenames)));
        }
        if (planned.size() != 1) throw new BusinessException(ErrorCode.EXPORT_INVALID);
        String filename = planned.getFirst().filename();
        return new DocumentArtifact(
                documentPolicy(request.format()), filename, List.copyOf(planned), null);
    }

    private byte[] renderDocument(ExportRow row, ExportRequest request, Manifest manifest)
            throws Exception {
        var planned = artifact(row.format(), manifest).sources();
        if (manifest.archive() || planned.size() != 1)
            throw new BusinessException(ErrorCode.EXPORT_INVALID);
        var source = planned.getFirst();
        var entries = new ArrayList<ExportDocument.Entry>();
        var categories = new LinkedHashMap<String, List<ExportDocument.Category>>();
        long textBytes = 0, pictureBytes = 0;
        for (var ref :
                manifest.objects().stream().filter(r -> r.source() == source.id()).toList()) {
            permissions.object(row.requestedBy(), ref.id(), "DOCUMENT_EXPORT");
            var detail = details.getDetail(row.requestedBy(), ref.id());
            textBytes += codec.write(detail).getBytes(StandardCharsets.UTF_8).length;
            if (textBytes > ExportFiles.MAX_BYTES || detail.structure().columns().size() > 5000)
                throw new BusinessException(ErrorCode.EXPORT_INVALID);
            var pictures = new ArrayList<ExportDocument.Picture>();
            for (var attachment : detail.attachments()) {
                var picture =
                        attachments.download(row.requestedBy(), Validation.id(attachment.id()));
                pictureBytes += picture.bytes().length;
                if (pictureBytes > 20 * 1024 * 1024)
                    throw new BusinessException(ErrorCode.EXPORT_INVALID);
                pictures.add(
                        new ExportDocument.Picture(
                                attachment.originalName(), picture.mimeType(), picture.bytes()));
            }
            var path = new ArrayList<ExportDocument.Category>();
            var assignment = knowledge.assignment(ref.source(), ref.key());
            Long categoryId = assignment == null ? null : assignment.categoryId();
            for (int depth = 0; categoryId != null && depth < 4; depth++) {
                var category = knowledge.category(categoryId);
                if (category == null) break;
                path.addFirst(
                        new ExportDocument.Category(
                                category.id(), category.name(), category.sortOrder()));
                categoryId = category.parentId();
            }
            categories.put(ref.key(), List.copyOf(path));
            entries.add(
                    new ExportDocument.Entry(
                            ref.key(),
                            source.label(),
                            DatabaseType.valueOf(sources.find(ref.source()).dbType()),
                            path.stream().map(ExportDocument.Category::name).toList(),
                            detail,
                            null,
                            List.copyOf(pictures),
                            null));
        }
        var result =
                renderer.render(
                        new ExportDocument(
                                row.locale(),
                                ManagementValues.time(row.startedAt()),
                                List.copyOf(entries),
                                Map.copyOf(categories)),
                        request);
        byte[] bytes =
                "DOCX".equals(row.format())
                        ? wordPagination.finish(result.bytes())
                        : result.bytes();
        if (bytes.length > ExportFiles.MAX_BYTES)
            throw new BusinessException(ErrorCode.EXPORT_INVALID);
        return bytes;
    }

    public void markInterrupted() {
        tx.execute(
                () -> {
                    mapper.interrupt(LocalDateTime.now(clock));
                    return null;
                });
        files.cleanupInterrupted();
        wordPagination.cleanupInterrupted();
        cleanup();
    }

    public void cleanup() {
        files.retryTemporaryCleanup();
        wordPagination.retryTemporaryCleanup();
        int removed = 0, failed = 0;
        for (var row : mapper.expired(LocalDateTime.now(clock))) {
            try {
                files.remove(row.storageKey());
            } catch (Exception e) {
                failed++;
                LoggerFactory.getLogger(ExportService.class)
                        .warn(
                                "Expired export cleanup deferred exportId={} failure={}",
                                row.id(),
                                SafeDiagnostics.describe(e));
                continue;
            }
            tx.execute(
                    () -> {
                        mapper.removeLinks(row.id());
                        mapper.remove(row.id());
                        return null;
                    });
            removed++;
        }
        if (removed > 0 || failed > 0)
            LoggerFactory.getLogger(ExportService.class)
                    .info("Export cleanup removed={} deferred={}", removed, failed);
    }

    @Override
    public Map<String, Long> deletionCounts(long source) {
        return Map.of("exports", (long) mapper.forSource(source).size());
    }

    @Override
    public void deleteInTransaction(long source) {
        var rows = mapper.forSource(source);
        for (var row : rows) {
            mapper.removeLinks(row.id());
            mapper.remove(row.id());
        }
        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        deleted.put(source, rows.stream().map(ExportRow::storageKey).toList());
                    }
                });
    }

    @Override
    public void cleanupExternal(long source) {
        var keys = deleted.remove(source);
        if (keys != null) keys.forEach(files::remove);
    }

    @PreDestroy
    public void close() {
        QueuedTask.shutdown(executor);
    }
}
