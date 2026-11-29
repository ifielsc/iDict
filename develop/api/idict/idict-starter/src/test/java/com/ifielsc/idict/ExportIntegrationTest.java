// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;

import com.ifielsc.idict.common.BusinessException;
import com.ifielsc.idict.contract.export.ExportRequest;
import com.ifielsc.idict.contract.permission.GrantRequest;
import com.ifielsc.idict.contract.role.RoleRequest;
import com.ifielsc.idict.contract.source.SourceRequest;
import com.ifielsc.idict.contract.user.UserRequest;
import com.ifielsc.idict.core.catalog.MetadataStore;
import com.ifielsc.idict.core.export.ExportRenderer;
import com.ifielsc.idict.core.export.ExportService;
import com.ifielsc.idict.core.permission.GrantService;
import com.ifielsc.idict.core.role.RoleService;
import com.ifielsc.idict.core.source.SourceDeletionService;
import com.ifielsc.idict.core.source.SourceService;
import com.ifielsc.idict.core.support.ManagementTransactions;
import com.ifielsc.idict.core.user.UserService;
import com.ifielsc.idict.infra.mapper.MetadataMapper;
import com.ifielsc.idict.spi.MetadataSnapshot;
import com.ifielsc.idict.spi.ObjectIdentity;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

@SpringBootTest
class ExportIntegrationTest {
    static final Path RUNTIME = MetadataIntegrationTest.runtime();
    static final String PASSWORD = UUID.randomUUID().toString();

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", () -> "jdbc:sqlite:" + RUNTIME.resolve("platform.db"));
        r.add("idict.runtime-directory", RUNTIME::toString);
        r.add("idict.export.word-engine", () -> System.getProperty("idict.test.word-engine", ""));
        r.add("idict.bootstrap.enabled", () -> true);
        r.add("idict.bootstrap.username", () -> "administrator");
        r.add("idict.bootstrap.password", () -> PASSWORD);
        r.add("idict.scheduler.enabled", () -> false);
    }

    @Autowired ExportService exports;
    @Autowired SourceService sources;
    @Autowired MetadataStore store;
    @Autowired MetadataMapper metadata;
    @Autowired ManagementTransactions tx;
    @Autowired SourceDeletionService deletion;
    @Autowired GrantService grants;
    @Autowired RoleService roles;
    @Autowired UserService users;
    @Autowired JdbcTemplate jdbc;
    @Autowired com.ifielsc.idict.core.knowledge.CommentPolicyService commentPolicies;
    @MockitoSpyBean ExportRenderer renderer;
    @MockitoSpyBean com.ifielsc.idict.core.sample.SampleService sampleReader;
    @MockitoSpyBean com.ifielsc.idict.core.export.ExportFiles exportFiles;

    @AfterEach
    void clearSpy() {
        reset(renderer);
        reset(sampleReader);
        reset(exportFiles);
    }

    long source() {
        long id =
                sources.create(
                        new SourceRequest(
                                "P5 fixture",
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
        tx.execute(
                () -> {
                    store.save(
                            id,
                            new MetadataSnapshot.DbObject(
                                    new ObjectIdentity(
                                            "fixture", "fixture", "TABLE", "orders", null),
                                    "中文备注",
                                    null,
                                    "NOT_APPLICABLE",
                                    Map.of(),
                                    List.of(
                                            new MetadataSnapshot.Column(
                                                    "id", 1, "bigint", "INTEGER", null, 19, 0,
                                                    false, null, null, null, Map.of())),
                                    List.of(),
                                    List.of(),
                                    List.of(),
                                    List.of()),
                            null,
                            LocalDateTime.now());
                    return null;
                });
        return id;
    }

    long object(long source) {
        return metadata.all(source).getFirst().id();
    }

    ExportRequest request(long... ids) {
        return new ExportRequest(
                java.util.Arrays.stream(ids).mapToObj(Long::toString).toList(),
                null,
                "XLSX",
                "en",
                false,
                null,
                null,
                null);
    }

    long role() {
        return roles.create(
                new RoleRequest(
                        "R"
                                + UUID.randomUUID()
                                        .toString()
                                        .replace("-", "")
                                        .toUpperCase(java.util.Locale.ROOT),
                        "Export fixture",
                        true,
                        null),
                1);
    }

    long user(long role) {
        return users.create(
                new UserRequest(
                        "u" + UUID.randomUUID().toString().replace("-", ""),
                        PASSWORD,
                        true,
                        "en",
                        List.of(Long.toString(role)),
                        null),
                1);
    }

    void grant(long role, long source, String action, String effect) {
        grants.create(
                role,
                new GrantRequest(
                        action, effect, "DATASOURCE", Long.toString(source), null, null, null),
                1);
    }

    long complete(long actor, ExportRequest r) throws Exception {
        long id = Long.parseLong(exports.create(actor, r).id());
        assertThat(id).isPositive();
        waitFor(actor, id);
        assertThat(exports.detail(actor, id).status()).isEqualTo("SUCCESS");
        return id;
    }

    void waitFor(long actor, long id) throws Exception {
        long deadline =
                System.nanoTime()
                        + TimeUnit.SECONDS.toNanos(
                                "DOCX".equals(exports.detail(actor, id).format()) ? 200 : 30);
        while (exports.detail(actor, id).status().equals("RUNNING") && System.nanoTime() < deadline)
            Thread.sleep(20);
        assertThat(exports.detail(actor, id).status()).isNotEqualTo("RUNNING");
    }

    @Test
    void explicitSelectionRejectsAnyUnreadableOrUnexportableObject() {
        long a = source(), b = source(), r = role(), u = user(r);
        grant(r, a, "RESOURCE_READ", "ALLOW");
        grant(r, a, "DOCUMENT_EXPORT", "ALLOW");
        assertThatThrownBy(() -> exports.create(u, request(object(a), object(b))))
                .isInstanceOf(BusinessException.class);
        assertThat(exports.list(u)).isEmpty();
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"PDF", "DOCX", "XLSX"})
    void pdfUsesActualScopeWithoutSamplesAndReportsFinalBytes(String format) throws Exception {
        long source = source(), role = role(), actor = user(role);
        grant(role, source, "RESOURCE_READ", "ALLOW");
        grant(role, source, "DOCUMENT_EXPORT", "ALLOW");
        var request =
                new ExportRequest(
                        null,
                        Long.toString(source),
                        format,
                        "zh-CN",
                        null,
                        null,
                        null,
                        null,
                        false,
                        true);
        assertThat(exports.preview(actor, request).packaged()).isFalse();
        long id = complete(actor, request);
        var result = exports.download(actor, id);
        String date = exports.detail(actor, id).startedAt().substring(0, 10);
        assertThat(result.filename())
                .isEqualTo(
                        "P5 fixture_orders_数据字典_"
                                + date.replace("-", "")
                                + "."
                                + format.toLowerCase(java.util.Locale.ROOT));
        assertThat(result.mime())
                .isEqualTo(
                        format.equals("PDF")
                                ? "application/pdf"
                                : format.equals("XLSX")
                                        ? "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                                        : "application/vnd.openxmlformats-officedocument.wordprocessingml.document");
        assertThat(exports.detail(actor, id).fileSizeBytes()).isEqualTo(result.bytes().length);
        if (format.equals("PDF"))
            try (var pdf = org.apache.pdfbox.Loader.loadPDF(result.bytes())) {
                assertThat(pdf.getNumberOfPages()).isEqualTo(2);
                assertThat(new org.apache.pdfbox.text.PDFTextStripper().getText(pdf))
                        .contains(date)
                        .doesNotContain("未包含样例数据", "当前样例");
            }
        if (format.equals("DOCX"))
            try (var doc =
                    new org.apache.poi.xwpf.usermodel.XWPFDocument(
                            new java.io.ByteArrayInputStream(result.bytes()))) {
                assertThat(doc.getDocument().xmlText())
                        .contains(date, "orders")
                        .doesNotContain("PAGEREF", "当前样例", "未包含样例数据");
            }
        org.mockito.Mockito.verify(sampleReader, org.mockito.Mockito.never())
                .read(
                        org.mockito.ArgumentMatchers.anyLong(),
                        org.mockito.ArgumentMatchers.anyLong());
        assertThatThrownBy(
                        () ->
                                exports.create(
                                        actor,
                                        new ExportRequest(
                                                List.of(Long.toString(object(source))),
                                                null,
                                                format,
                                                "en",
                                                true,
                                                null,
                                                null,
                                                null)))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> exports.download(1, id)).isInstanceOf(BusinessException.class);
        grant(role, source, "DOCUMENT_EXPORT", "DENY");
        assertThatThrownBy(() -> exports.download(actor, id)).isInstanceOf(BusinessException.class);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"PDF", "DOCX", "XLSX", "DDL"})
    void allSourcesMixedSourcesAndMismatchedSourceAreRejectedBeforeQueueing(String format) {
        long a = source(), b = source();
        String mode = format.equals("DDL") ? "NATIVE" : null;
        var invalid =
                List.of(
                        new ExportRequest(
                                null, null, format, "en", false, mode, null, null, true, true),
                        new ExportRequest(
                                null,
                                Long.toString(a),
                                format,
                                "en",
                                false,
                                mode,
                                null,
                                null,
                                true,
                                false),
                        new ExportRequest(
                                List.of(Long.toString(object(a)), Long.toString(object(b))),
                                null,
                                format,
                                "en",
                                false,
                                mode,
                                null,
                                null),
                        new ExportRequest(
                                List.of(Long.toString(object(b))),
                                Long.toString(a),
                                format,
                                "en",
                                false,
                                mode,
                                null,
                                null));
        long before = jdbc.queryForObject("select count(*) from ifd_export_file", Long.class);
        for (var request : invalid) {
            assertThatThrownBy(() -> exports.preview(1, request)).hasMessage("EXPORT_INVALID");
            assertThatThrownBy(() -> exports.create(1, request)).hasMessage("EXPORT_INVALID");
        }
        assertThat(jdbc.queryForObject("select count(*) from ifd_export_file", Long.class))
                .isEqualTo(before);
        var valid =
                new ExportRequest(
                        List.of(Long.toString(object(a))),
                        Long.toString(a),
                        format,
                        "en",
                        false,
                        mode,
                        null,
                        null,
                        false,
                        true);
        assertThat(exports.preview(1, valid).sources()).hasSize(1);
        assertThat(exports.preview(1, valid).packaged()).isFalse();
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"PDF", "DOCX", "XLSX", "DDL"})
    void historicalMixedSourceFilesAreInvalidWhileSingleSourceHistoryRemainsAvailable(String format)
            throws Exception {
        long a = source(), b = source();
        String mode = format.equals("DDL") ? "NATIVE" : null;
        long first =
                Long.parseLong(
                        exports.create(
                                        1,
                                        new ExportRequest(
                                                null,
                                                Long.toString(a),
                                                format,
                                                "en",
                                                false,
                                                mode,
                                                null,
                                                null))
                                .id());
        waitFor(1, first);
        long second =
                Long.parseLong(
                        exports.create(
                                        1,
                                        new ExportRequest(
                                                null,
                                                Long.toString(b),
                                                format,
                                                "en",
                                                false,
                                                mode,
                                                null,
                                                null))
                                .id());
        waitFor(1, second);
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        var firstManifest =
                (com.fasterxml.jackson.databind.node.ObjectNode)
                        mapper.readTree(
                                jdbc.queryForObject(
                                        "select manifest_json from ifd_export_file where id=?",
                                        String.class,
                                        first));
        var secondManifest =
                mapper.readTree(
                        jdbc.queryForObject(
                                "select manifest_json from ifd_export_file where id=?",
                                String.class,
                                second));
        ((com.fasterxml.jackson.databind.node.ArrayNode) firstManifest.get("objects"))
                .add(secondManifest.get("objects").get(0));
        jdbc.update(
                "update ifd_export_file set manifest_json=? where id=?",
                firstManifest.toString(),
                first);
        assertThat(exports.detail(1, first).status()).isEqualTo("INVALID");
        assertThat(
                        exports.list(1).stream()
                                .filter(row -> row.id().equals(Long.toString(first)))
                                .findFirst()
                                .orElseThrow()
                                .status())
                .isEqualTo("INVALID");
        assertThatThrownBy(() -> exports.download(1, first)).hasMessage("EXPORT_STALE");
        // Old allSources requests with just one actual source are still legitimate single-source
        // history.
        var oldRequest =
                (com.fasterxml.jackson.databind.node.ObjectNode)
                        mapper.readTree(
                                jdbc.queryForObject(
                                        "select request_json from ifd_export_file where id=?",
                                        String.class,
                                        second));
        oldRequest.remove("sourceId");
        oldRequest.put("allSources", true);
        jdbc.update(
                "update ifd_export_file set request_json=? where id=?",
                oldRequest.toString(),
                second);
        assertThat(exports.detail(1, second).status()).isIn("SUCCESS", "PARTIAL_SUCCESS");
        assertThat(exports.download(1, second).bytes()).isNotEmpty();
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"PDF", "DOCX", "XLSX"})
    void obsoletePdfPolicyIsNeverDownloadableButOfficeFilesRemainAvailable(String format)
            throws Exception {
        long source = source();
        long pdf =
                complete(
                        1,
                        new ExportRequest(
                                List.of(Long.toString(object(source))),
                                null,
                                format,
                                "en",
                                false,
                                null,
                                null,
                                null));
        long office = complete(1, request(object(source)));
        String json =
                jdbc.queryForObject(
                        "select manifest_json from ifd_export_file where id=?", String.class, pdf);
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        var old = (com.fasterxml.jackson.databind.node.ObjectNode) mapper.readTree(json);
        old.remove(format.toLowerCase(java.util.Locale.ROOT));
        jdbc.update("update ifd_export_file set manifest_json=? where id=?", old.toString(), pdf);
        assertThat(exports.detail(1, pdf).status()).isEqualTo("INVALID");
        assertThat(exports.detail(1, pdf).fileSizeBytes()).isNull();
        assertThatThrownBy(() -> exports.download(1, pdf)).isInstanceOf(BusinessException.class);
        assertThat(exports.detail(1, office).status()).isEqualTo("SUCCESS");
        assertThat(exports.download(1, office).filename()).endsWith(".xlsx");
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"PDF", "DOCX", "XLSX"})
    void pdfOverTwoHundredObjectsStillProducesOneDocument(String format) throws Exception {
        if (format.equals("DOCX"))
            org.junit.jupiter.api.Assumptions.assumeTrue(
                    !System.getProperty("idict.test.word-engine", "").isBlank(),
                    "Requires an environment-owned LibreOffice engine");
        long source = source();
        var original = store.structure(metadata.all(source).getFirst());
        tx.execute(
                () -> {
                    for (int i = 0; i < 200; i++)
                        store.save(
                                source,
                                new MetadataSnapshot.DbObject(
                                        new ObjectIdentity(
                                                "fixture",
                                                "fixture",
                                                "TABLE",
                                                "pdf_table_" + i,
                                                null),
                                        "PDF fixture",
                                        null,
                                        "NOT_APPLICABLE",
                                        Map.of(),
                                        original.columns(),
                                        List.of(),
                                        List.of(),
                                        List.of(),
                                        List.of()),
                                null,
                                LocalDateTime.now());
                    return null;
                });
        var request =
                new ExportRequest(
                        null,
                        Long.toString(source),
                        format,
                        "en",
                        false,
                        null,
                        null,
                        null,
                        false,
                        true);
        assertThat(exports.preview(1, request).packaged()).isFalse();
        long id = complete(1, request);
        var result = exports.download(1, id);
        assertThat(result.filename())
                .isEqualTo(
                        "P5 fixture_DataDictionary_"
                                + exports.detail(1, id)
                                        .startedAt()
                                        .substring(0, 10)
                                        .replace("-", "")
                                + "."
                                + format.toLowerCase(java.util.Locale.ROOT));
        if (format.equals("PDF"))
            try (var pdf = org.apache.pdfbox.Loader.loadPDF(result.bytes())) {
                String text = new org.apache.pdfbox.text.PDFTextStripper().getText(pdf);
                assertThat(text).contains("pdf_table_199", "201  pdf_table_199");
            }
        if (format.equals("DOCX"))
            try (var doc =
                    new org.apache.poi.xwpf.usermodel.XWPFDocument(
                            new java.io.ByteArrayInputStream(result.bytes()))) {
                assertThat(doc.getTables()).hasSize(402);
                assertThat(doc.getParagraphs().stream().map(p -> p.getText()).toList())
                        .contains("201  pdf_table_199 (PDF fixture)");
                assertThat(
                                doc.getParagraphs().stream()
                                        .filter(p -> p.getCTP().xmlText().contains("PAGEREF"))
                                        .map(p -> p.getText())
                                        .toList())
                        .hasSize(201);
                String report = System.getProperty("idict.reportRoot");
                if (report != null) {
                    Path output = Path.of(report, "word-pagination");
                    java.nio.file.Files.createDirectories(output);
                    java.nio.file.Files.write(output.resolve("large.docx"), result.bytes());
                }
            }
    }

    @Test
    void sourceSelectionUsesLatestPermissionsAndDownloadRequiresOwnership() throws Exception {
        long s = source(), r = role(), u = user(r);
        grant(r, s, "RESOURCE_READ", "ALLOW");
        grant(r, s, "DOCUMENT_EXPORT", "ALLOW");
        var req =
                new ExportRequest(null, Long.toString(s), "XLSX", "zh-CN", false, null, null, null);
        long id = complete(u, req);
        assertThat(exports.detail(u, id).locale()).isEqualTo("zh-CN");
        assertThat(exports.download(u, id).bytes()).isNotEmpty();
        assertThatThrownBy(() -> exports.download(1, id)).isInstanceOf(BusinessException.class);
    }

    @Test
    void revocationInvalidatesExistingFileAndRemovesIt() throws Exception {
        long s = source(), r = role(), u = user(r);
        grant(r, s, "RESOURCE_READ", "ALLOW");
        grant(r, s, "DOCUMENT_EXPORT", "ALLOW");
        long id = complete(u, request(object(s)));
        grant(r, s, "DOCUMENT_EXPORT", "DENY");
        assertThatThrownBy(() -> exports.download(u, id)).isInstanceOf(BusinessException.class);
        assertThat(exports.detail(u, id).status()).isEqualTo("INVALID");
    }

    @Test
    void singleSourceFileIsDeletedWhenItsSourceIsRemoved() throws Exception {
        long a = source(), b = source(), id = complete(1, request(object(a)));
        var preview = deletion.preview(a, 1);
        deletion.delete(a, 1, preview.confirmationToken());
        assertThatThrownBy(() -> exports.download(1, id)).isInstanceOf(BusinessException.class);
        assertThat(metadata.all(b)).hasSize(1);
    }

    @Test
    void samplesRequireSeparatePermissionBeforeQueueing() {
        long s = source(), r = role(), u = user(r);
        grant(r, s, "RESOURCE_READ", "ALLOW");
        grant(r, s, "DOCUMENT_EXPORT", "ALLOW");
        var req =
                new ExportRequest(
                        List.of(Long.toString(object(s))),
                        null,
                        "PDF",
                        "en",
                        true,
                        null,
                        null,
                        null);
        assertThatThrownBy(() -> exports.create(u, req)).isInstanceOf(BusinessException.class);
    }

    @Test
    void commentPolicyChangeInvalidatesPreviouslyGeneratedDocuments() throws Exception {
        long s = source(), id = complete(1, request(object(s)));
        commentPolicies.update(
                1,
                s,
                new com.ifielsc.idict.contract.knowledge.CommentPolicyRequest(
                        "SPLIT", "，|,", null));
        assertThatThrownBy(() -> exports.download(1, id)).isInstanceOf(BusinessException.class);
        assertThat(exports.detail(1, id).status()).isEqualTo("INVALID");
        assertThat(exports.detail(1, complete(1, request(object(s)))).status())
                .isEqualTo("SUCCESS");
    }

    @Test
    void contentChangeAndExpiryRejectOldDownloads() throws Exception {
        long s = source(), id = complete(1, request(object(s)));
        jdbc.update("UPDATE ifd_datasource SET content_revision=content_revision+1 WHERE id=?", s);
        assertThatThrownBy(() -> exports.download(1, id)).isInstanceOf(BusinessException.class);
        long expired = complete(1, request(object(s)));
        jdbc.update(
                "UPDATE ifd_export_file SET expires_at='2000-01-01 00:00:00' WHERE id=?", expired);
        assertThatThrownBy(() -> exports.download(1, expired))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void exportLeaseBlocksDeletionAndCompletionRechecksRevocation() throws Exception {
        long s = source(), r = role(), u = user(r);
        grant(r, s, "RESOURCE_READ", "ALLOW");
        grant(r, s, "DOCUMENT_EXPORT", "ALLOW");
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        doAnswer(
                        call -> {
                            entered.countDown();
                            if (!release.await(10, TimeUnit.SECONDS))
                                throw new IllegalStateException();
                            return call.callRealMethod();
                        })
                .when(renderer)
                .render(any(), any());
        long id = Long.parseLong(exports.create(u, request(object(s))).id());
        try {
            assertThat(entered.await(10, TimeUnit.SECONDS)).isTrue();
            var preview = deletion.preview(s, 1);
            assertThatThrownBy(() -> deletion.delete(s, 1, preview.confirmationToken()))
                    .isInstanceOf(BusinessException.class);
            grant(r, s, "DOCUMENT_EXPORT", "DENY");
        } finally {
            release.countDown();
        }
        waitFor(u, id);
        assertThat(exports.detail(u, id).status()).isEqualTo("FAILED");
    }

    @Test
    void restartMarksPendingExportsFailedWithoutReplaying() throws Exception {
        long s = source(), id = complete(1, request(object(s)));
        jdbc.update("UPDATE ifd_export_file SET status='RUNNING' WHERE id=?", id);
        exports.markInterrupted();
        assertThat(exports.detail(1, id).status()).isEqualTo("FAILED");
        assertThat(exports.detail(1, id).errorCode()).isEqualTo("EXPORT_INTERRUPTED");
    }

    @Test
    void generationFailureKeepsItsBusinessCause() throws Exception {
        long s = source();
        doThrow(new BusinessException(com.ifielsc.idict.common.ErrorCode.EXPORT_FAILED))
                .when(renderer)
                .render(any(), any());
        long id = Long.parseLong(exports.create(1, request(object(s))).id());
        waitFor(1, id);
        assertThat(exports.detail(1, id).errorCode()).isEqualTo("EXPORT_FAILED");
    }

    @Test
    void temporaryReadFailureKeepsTheArtifactDownloadable() throws Exception {
        long s = source(), id = complete(1, request(object(s)));
        doThrow(new BusinessException(com.ifielsc.idict.common.ErrorCode.EXPORT_FAILED))
                .when(exportFiles)
                .read(any());
        assertThatThrownBy(() -> exports.download(1, id)).hasMessage("EXPORT_FAILED");
        assertThat(exports.detail(1, id).status()).isEqualTo("SUCCESS");
        reset(exportFiles);
        assertThat(exports.download(1, id).bytes()).isNotEmpty();
    }

    private Map<String, byte[]> archive(byte[] bytes) throws Exception {
        var files = new java.util.LinkedHashMap<String, byte[]>();
        try (var zip = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(bytes))) {
            for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry())
                files.put(entry.getName(), zip.readAllBytes());
        }
        return files;
    }

    @Test
    void singleSourcePreviewAndPickerRespectExportPermissions() throws Exception {
        long a = source(), b = source(), hidden = source(), role = role(), actor = user(role);
        for (long source : new long[] {a, b, hidden}) grant(role, source, "RESOURCE_READ", "ALLOW");
        for (long source : new long[] {a, b}) grant(role, source, "DOCUMENT_EXPORT", "ALLOW");
        var request =
                new ExportRequest(null, Long.toString(a), "XLSX", "en", false, null, null, null);
        var preview = exports.preview(actor, request);
        assertThat(preview.objectCount()).isEqualTo(1);
        assertThat(preview.sources()).extracting(v -> v.id()).containsExactly(Long.toString(a));
        assertThatThrownBy(() -> exports.objects(actor, null, null, "", "XLSX", 1, 20))
                .hasMessage("EXPORT_INVALID");
        assertThat(exports.objects(actor, Long.toString(a), "TABLE", "Ord", "XLSX", 1, 20).total())
                .isEqualTo(1);
        assertThat(exports.objects(actor, Long.toString(a), "TABLE", "%", "XLSX", 1, 20).total())
                .isZero();
        assertThat(exports.objects(actor, Long.toString(a), null, null, "XLSX", 2, 1).list())
                .isEmpty();
        assertThat(exports.objects(actor, Long.toString(hidden), null, null, "XLSX", 1, 20).total())
                .isZero();
        assertThat(exports.objects(actor, Long.toString(a), null, null, "DDL", 1, 20).total())
                .isZero();
        long id = complete(actor, request);
        assertThat(exports.detail(actor, id).filename()).endsWith(".xlsx");
        try (var book =
                new org.apache.poi.xssf.usermodel.XSSFWorkbook(
                        new java.io.ByteArrayInputStream(exports.download(actor, id).bytes()))) {
            assertThat(book.getNumberOfSheets()).isEqualTo(1);
        }
        grant(role, a, "DOCUMENT_EXPORT", "DENY");
        assertThatThrownBy(() -> exports.download(actor, id)).isInstanceOf(BusinessException.class);
    }

    @Test
    void moreThanTwoHundredExplicitObjectsStayInOneWorkbook() throws Exception {
        long source = source(), role = role(), actor = user(role);
        grant(role, source, "RESOURCE_READ", "ALLOW");
        grant(role, source, "DOCUMENT_EXPORT", "ALLOW");
        var original = store.structure(metadata.all(source).getFirst());
        tx.execute(
                () -> {
                    for (int i = 0; i < 200; i++)
                        store.save(
                                source,
                                new MetadataSnapshot.DbObject(
                                        new ObjectIdentity(
                                                "fixture", "fixture", "TABLE", "table_" + i, null),
                                        "Batch fixture",
                                        null,
                                        "NOT_APPLICABLE",
                                        Map.of(),
                                        original.columns(),
                                        List.of(),
                                        List.of(),
                                        List.of(),
                                        List.of()),
                                null,
                                LocalDateTime.now());
                    return null;
                });
        var ids = metadata.all(source).stream().map(o -> o.id().toString()).toList();
        var request =
                new ExportRequest(ids, null, "XLSX", "en", false, null, null, null, false, true);
        assertThat(exports.preview(actor, request).objectCount()).isEqualTo(201);
        long id = complete(actor, request);
        var download = exports.download(actor, id);
        assertThat(download.filename()).endsWith(".xlsx");
        assertThat(exports.preview(actor, request).packaged()).isFalse();
        try (var workbook =
                new org.apache.poi.xssf.usermodel.XSSFWorkbook(
                        new java.io.ByteArrayInputStream(download.bytes()))) {
            assertThat(workbook.getNumberOfSheets()).isEqualTo(202);
            assertThat(workbook.getSheetAt(0).getHyperlinkList()).hasSize(201);
        }
    }

    @Test
    void ddlOverTwoHundredObjectsIsOneSqlWithViewsAfterTables() throws Exception {
        long source = source();
        var original = store.structure(metadata.all(source).getFirst());
        tx.execute(
                () -> {
                    for (int i = 0; i < 200; i++)
                        store.save(
                                source,
                                new MetadataSnapshot.DbObject(
                                        new ObjectIdentity(
                                                "fixture", "fixture", "TABLE", "table_" + i, null),
                                        null,
                                        null,
                                        "NOT_APPLICABLE",
                                        Map.of(),
                                        original.columns(),
                                        List.of(),
                                        List.of(),
                                        List.of(),
                                        List.of()),
                                null,
                                LocalDateTime.now());
                    store.save(
                            source,
                            new MetadataSnapshot.DbObject(
                                    new ObjectIdentity(
                                            "fixture", "fixture", "VIEW", "zz_order_view", null),
                                    null,
                                    "SELECT id FROM orders",
                                    "AVAILABLE",
                                    Map.of(),
                                    original.columns(),
                                    List.of(),
                                    List.of(),
                                    List.of(),
                                    List.of()),
                            null,
                            LocalDateTime.now());
                    return null;
                });
        var request =
                new ExportRequest(
                        null,
                        Long.toString(source),
                        "DDL",
                        "en",
                        false,
                        "NATIVE",
                        null,
                        null,
                        false,
                        true);
        long id = Long.parseLong(exports.create(1, request).id());
        waitFor(1, id);
        assertThat(exports.detail(1, id).status()).isIn("SUCCESS", "PARTIAL_SUCCESS");
        var download = exports.download(1, id);
        assertThat(download.mime()).isEqualTo("application/sql; charset=UTF-8");
        assertThat(download.filename()).endsWith(".sql");
        String sql = new String(download.bytes(), java.nio.charset.StandardCharsets.UTF_8);
        assertThat(sql)
                .contains("CREATE VIEW", "zz_order_view", "orders")
                .doesNotContain("VIEW_UNSUPPORTED_OR_DEPENDENCY_MISSING");
        assertThat(sql.lastIndexOf("CREATE TABLE")).isLessThan(sql.indexOf("CREATE VIEW"));
        assertThat(exports.detail(1, id).fileSizeBytes()).isEqualTo((long) download.bytes().length);
        assertThat(exports.preview(1, request).packaged()).isFalse();
    }

    @Test
    void singleSourceDdlHasPreflightInlineHeaderDateNameAndActualSize() throws Exception {
        long a = source();
        var request =
                new ExportRequest(
                        List.of(Long.toString(object(a))),
                        Long.toString(a),
                        "DDL",
                        "en",
                        false,
                        "NATIVE",
                        null,
                        null,
                        false,
                        false);
        var preview = exports.preview(1, request);
        assertThat(preview.packaged()).isFalse();
        assertThat(preview.ddl().exportedCount()).isEqualTo(1);
        long id = Long.parseLong(exports.create(1, request).id());
        waitFor(1, id);
        var record = exports.detail(1, id);
        var download = exports.download(1, id);
        assertThat(download.mime()).isEqualTo("application/sql; charset=UTF-8");
        assertThat(download.filename())
                .isEqualTo(
                        "P5 fixture_orders_DDL_"
                                + record.startedAt().substring(0, 10).replace("-", "")
                                + ".sql");
        assertThat(new String(download.bytes(), java.nio.charset.StandardCharsets.UTF_8))
                .startsWith("-- iDict DDL")
                .contains("Data source: P5 fixture", "selected 1, generated 1", "CREATE TABLE")
                .doesNotContain("report.json", "README", "manifest.json");
        assertThat(record.fileSizeBytes()).isEqualTo((long) download.bytes().length);
        assertThat(record.ddl().exportedCount()).isEqualTo(1);
    }

    @Autowired com.ifielsc.idict.core.knowledge.NoteService notes;

    @Test
    void historicalSingleSourceDdlZipRetainsItsMimeAndBytes() throws Exception {
        long source = source();
        var request =
                new ExportRequest(
                        null, Long.toString(source), "DDL", "en", false, "NATIVE", null, null);
        long id = complete(1, request);
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        var manifest =
                (com.fasterxml.jackson.databind.node.ObjectNode)
                        mapper.readTree(
                                jdbc.queryForObject(
                                        "SELECT manifest_json FROM ifd_export_file WHERE id=?",
                                        String.class,
                                        id));
        manifest.remove("sql");
        jdbc.update(
                "UPDATE ifd_export_file SET manifest_json=? WHERE id=?",
                mapper.writeValueAsString(manifest),
                id);
        var buffer = new java.io.ByteArrayOutputStream();
        try (var zip = new java.util.zip.ZipOutputStream(buffer)) {
            zip.putNextEntry(new java.util.zip.ZipEntry("ddl.sql"));
            zip.write(
                    "CREATE TABLE legacy_fixture (id BIGINT);"
                            .getBytes(java.nio.charset.StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        String key =
                jdbc.queryForObject(
                        "SELECT storage_key FROM ifd_export_file WHERE id=?", String.class, id);
        java.nio.file.Files.write(RUNTIME.resolve("exports").resolve(key), buffer.toByteArray());
        var download = exports.download(1, id);
        assertThat(download.filename()).endsWith(".zip");
        assertThat(download.mime()).isEqualTo("application/zip");
        assertThat(download.bytes()).isEqualTo(buffer.toByteArray());
        assertThat(exports.detail(1, id).ddl()).isNull();
    }

    @Test
    void ddlPreflightFailurePartialAndWarningsMatchPublishedArtifacts() throws Exception {
        long source = source();
        var raw = store.structure(metadata.find(object(source)));
        tx.execute(
                () -> {
                    store.save(
                            source,
                            new MetadataSnapshot.DbObject(
                                    new ObjectIdentity(
                                            "fixture", "fixture", "TABLE", "bad_type", null),
                                    null,
                                    null,
                                    "NOT_APPLICABLE",
                                    Map.of(),
                                    List.of(
                                            new MetadataSnapshot.Column(
                                                    "payload",
                                                    1,
                                                    "vendor_special",
                                                    "UNKNOWN",
                                                    null,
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
                                    List.of()),
                            null,
                            LocalDateTime.now());
                    return null;
                });
        long bad =
                metadata.all(source).stream()
                        .filter(o -> o.objectName().equals("bad_type"))
                        .findFirst()
                        .orElseThrow()
                        .id();
        var failed =
                new ExportRequest(
                        List.of(Long.toString(bad)),
                        Long.toString(source),
                        "DDL",
                        "en",
                        false,
                        "NATIVE",
                        null,
                        null);
        assertThat(exports.preview(1, failed).ddl().status()).isEqualTo("FAILED");
        long failedId = Long.parseLong(exports.create(1, failed).id());
        waitFor(1, failedId);
        assertThat(exports.detail(1, failedId).status()).isEqualTo("FAILED");
        assertThat(exports.detail(1, failedId).errorCode()).isEqualTo("EXPORT_NO_SQL");
        assertThat(exports.detail(1, failedId).ddl().skippedCount()).isEqualTo(1);
        String key =
                jdbc.queryForObject(
                        "SELECT storage_key FROM ifd_export_file WHERE id=?",
                        String.class,
                        failedId);
        assertThat(RUNTIME.resolve("exports").resolve(key)).doesNotExist();
        assertThatThrownBy(() -> exports.download(1, failedId))
                .isInstanceOf(BusinessException.class);
        var partial =
                new ExportRequest(
                        null, Long.toString(source), "DDL", "en", false, "NATIVE", null, null);
        assertThat(exports.preview(1, partial).ddl().status()).isEqualTo("PARTIAL_SUCCESS");
        long partialId = Long.parseLong(exports.create(1, partial).id());
        waitFor(1, partialId);
        assertThat(exports.detail(1, partialId).status()).isEqualTo("PARTIAL_SUCCESS");
        assertThat(
                        new String(
                                exports.download(1, partialId).bytes(),
                                java.nio.charset.StandardCharsets.UTF_8))
                .contains("Skipped objects:", "bad_type", "TYPE_UNSUPPORTED", "CREATE TABLE");
        tx.execute(
                () -> {
                    store.save(
                            source,
                            new MetadataSnapshot.DbObject(
                                    raw.identity(),
                                    raw.comment(),
                                    raw.definition(),
                                    raw.definitionStatus(),
                                    raw.properties(),
                                    raw.columns(),
                                    raw.constraints(),
                                    List.of(
                                            new MetadataSnapshot.Index(
                                                    "unsupported_ix",
                                                    false,
                                                    "SPECIAL",
                                                    null,
                                                    Map.of(),
                                                    List.of(
                                                            new MetadataSnapshot.IndexColumn(
                                                                    1, "id", null, "ASC", false)))),
                                    raw.parameters(),
                                    raw.dependencies()),
                            metadata.all(source).stream()
                                    .filter(o -> o.objectName().equals("orders"))
                                    .findFirst()
                                    .orElseThrow(),
                            LocalDateTime.now());
                    return null;
                });
        long orders =
                metadata.all(source).stream()
                        .filter(o -> o.objectName().equals("orders"))
                        .findFirst()
                        .orElseThrow()
                        .id();
        var warning =
                new ExportRequest(
                        List.of(Long.toString(orders)),
                        Long.toString(source),
                        "DDL",
                        "en",
                        false,
                        "NATIVE",
                        null,
                        null);
        assertThat(exports.preview(1, warning).ddl().status()).isEqualTo("SUCCESS_WITH_WARNINGS");
        long warningId = Long.parseLong(exports.create(1, warning).id());
        waitFor(1, warningId);
        assertThat(exports.detail(1, warningId).status()).isEqualTo("SUCCESS_WITH_WARNINGS");
        assertThat(exports.detail(1, warningId).ddl().warningCount()).isEqualTo(1);
        assertThat(exports.detail(1, warningId).fileSizeBytes())
                .isEqualTo(exports.download(1, warningId).bytes().length);
    }

    @Test
    void exportPickerUsesEffectiveCommentsIncludingExplicitEmptyOverrides() {
        long source = source(), object = object(source);
        String sourceId = Long.toString(source);
        assertThat(
                        exports.objects(1, sourceId, null, null, "XLSX", 1, 20)
                                .list()
                                .getFirst()
                                .comment())
                .isEqualTo("中文备注");
        notes.update(
                1,
                object,
                null,
                new com.ifielsc.idict.contract.knowledge.NoteRequest(
                        "OVERRIDE", "人工中文名", "", null, null, null));
        assertThat(
                        exports.objects(1, sourceId, null, "人工中文名", "XLSX", 1, 20)
                                .list()
                                .getFirst()
                                .comment())
                .isEqualTo("人工中文名");
        assertThat(exports.objects(1, sourceId, null, "中文备注", "XLSX", 1, 20).total()).isZero();
        notes.update(
                1,
                object,
                null,
                new com.ifielsc.idict.contract.knowledge.NoteRequest(
                        "OVERRIDE", "", "", null, null, "1"));
        assertThat(
                        exports.objects(1, sourceId, null, null, "XLSX", 1, 20)
                                .list()
                                .getFirst()
                                .comment())
                .isEmpty();
        assertThat(exports.objects(1, sourceId, null, "中文备注", "XLSX", 1, 20).total()).isZero();
        notes.update(
                1,
                object,
                null,
                new com.ifielsc.idict.contract.knowledge.NoteRequest(
                        "INHERIT", null, "", null, null, "2"));
        assertThat(
                        exports.objects(1, sourceId, null, null, "XLSX", 1, 20)
                                .list()
                                .getFirst()
                                .comment())
                .isEqualTo("中文备注");
    }

    @Test
    void hiddenObjectsAreExcludedByDefaultAndOldDownloadsAreInvalidated() throws Exception {
        long source = source(), object = object(source), role = role(), user = user(role);
        grant(role, source, "RESOURCE_READ", "ALLOW");
        grant(role, source, "DOCUMENT_EXPORT", "ALLOW");
        long old = complete(user, request(object));
        notes.update(
                1,
                object,
                null,
                new com.ifielsc.idict.contract.knowledge.NoteRequest(
                        "INHERIT", null, "", null, null, null, null, null, false));
        assertThatThrownBy(() -> exports.download(user, old)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> exports.preview(1, request(object))).hasMessage("EXPORT_INVALID");
        assertThatThrownBy(() -> exports.preview(user, request(object))).hasMessage("NOT_FOUND");
        assertThat(exports.objects(1, Long.toString(source), null, null, "XLSX", 1, 20).total())
                .isZero();
        var include =
                new ExportRequest(
                        List.of(Long.toString(object)),
                        null,
                        "XLSX",
                        "en",
                        false,
                        null,
                        null,
                        null,
                        false,
                        false,
                        true);
        assertThatThrownBy(() -> exports.preview(user, include)).hasMessage("FORBIDDEN");
        assertThat(exports.preview(1, include).objectCount()).isEqualTo(1);
        long permitted = complete(1, include);
        assertThat(exports.download(1, permitted).bytes()).isNotEmpty();
    }

    @Test
    void ddlSchemaIsOptionalForNativeAndConversionAndMatchesPublishedSql() throws Exception {
        long source = source();
        for (String mode : List.of("NATIVE", "CONVERT")) {
            for (String schema :
                    java.util.Arrays.asList(null, "", "   ", "\t\r\n", " relocated \t")) {
                var request =
                        new ExportRequest(
                                null,
                                Long.toString(source),
                                "DDL",
                                "en",
                                false,
                                mode,
                                mode.equals("NATIVE") ? null : "POSTGRESQL",
                                schema);
                var preview = exports.preview(1, request).ddl();
                assertThat(preview.exportedCount()).isEqualTo(preview.objectCount());
                long id = Long.parseLong(exports.create(1, request).id());
                waitFor(1, id);
                var record = exports.detail(1, id);
                assertThat(record.ddl()).isEqualTo(preview);
                String sql =
                        new String(
                                exports.download(1, id).bytes(),
                                java.nio.charset.StandardCharsets.UTF_8);
                String quote = mode.equals("NATIVE") ? "`" : "\"";
                String name = quote + "orders" + quote;
                assertThat(sql)
                        .contains(
                                "CREATE TABLE "
                                        + (schema != null && !schema.isBlank()
                                                ? quote + "relocated" + quote + "."
                                                : "")
                                        + name);
                assertThat(sql).doesNotContain(quote + "fixture" + quote + ".");
            }
        }
    }
}
