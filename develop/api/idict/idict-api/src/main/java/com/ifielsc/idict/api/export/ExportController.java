// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.api.export;

import com.ifielsc.idict.api.security.Access;
import com.ifielsc.idict.api.security.Sessions;
import com.ifielsc.idict.common.ApiResponse;
import com.ifielsc.idict.common.PageResult;
import com.ifielsc.idict.common.Validation;
import com.ifielsc.idict.contract.export.ExportDTO;
import com.ifielsc.idict.contract.export.ExportObject;
import com.ifielsc.idict.contract.export.ExportPreview;
import com.ifielsc.idict.contract.export.ExportRequest;
import com.ifielsc.idict.core.export.ExportService;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/exports")
@Access(Access.Level.AUTHENTICATED)
public class ExportController {
    private final ExportService exports;
    private final Sessions sessions;

    public ExportController(ExportService exports, Sessions sessions) {
        this.exports = exports;
        this.sessions = sessions;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<ExportDTO>> create(
            @RequestBody ExportRequest body, HttpServletRequest r) {
        var result = exports.create(sessions.actor(r), body);
        return ResponseEntity.created(URI.create("/api/exports/" + result.id()))
                .body(ApiResponse.success(result));
    }

    @PostMapping("/preview")
    public ApiResponse<ExportPreview> preview(
            @RequestBody ExportRequest body, HttpServletRequest r) {
        return ApiResponse.success(exports.preview(sessions.actor(r), body));
    }

    @GetMapping("/objects")
    public ApiResponse<PageResult<ExportObject>> objects(
            @RequestParam(required = false) String sourceId,
            @RequestParam(required = false) String kind,
            @RequestParam(required = false) String keywords,
            @RequestParam(defaultValue = "XLSX") String format,
            @RequestParam(defaultValue = "1") int pageNo,
            @RequestParam(defaultValue = "20") int pageSize,
            @RequestParam(defaultValue = "false") boolean includeHidden,
            HttpServletRequest r) {
        return ApiResponse.success(
                exports.objects(
                        sessions.actor(r),
                        sourceId,
                        kind,
                        keywords,
                        format,
                        pageNo,
                        pageSize,
                        includeHidden));
    }

    @GetMapping
    public ApiResponse<List<ExportDTO>> list(HttpServletRequest r) {
        return ApiResponse.success(exports.list(sessions.actor(r)));
    }

    @GetMapping("/{id}")
    public ApiResponse<ExportDTO> detail(@PathVariable String id, HttpServletRequest r) {
        return ApiResponse.success(exports.detail(sessions.actor(r), Validation.id(id)));
    }

    @GetMapping("/{id}/download")
    public ResponseEntity<byte[]> download(@PathVariable String id, HttpServletRequest r) {
        var file = exports.download(sessions.actor(r), Validation.id(id));
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.mime()))
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        file.filename().endsWith(".xlsx")
                                        || file.filename().endsWith(".pdf")
                                        || file.filename().contains("_PDF_")
                                        || file.filename().endsWith(".docx")
                                        || file.filename().endsWith(".sql")
                                        || file.filename().contains("_DOCX_")
                                ? "attachment; filename=\"idict-export."
                                        + (file.filename().endsWith(".xlsx")
                                                ? "xlsx"
                                                : file.filename().endsWith(".pdf")
                                                        ? "pdf"
                                                        : file.filename().endsWith(".docx")
                                                                ? "docx"
                                                                : file.filename().endsWith(".sql")
                                                                        ? "sql"
                                                                        : "zip")
                                        + "\"; filename*=UTF-8''"
                                        + java.net.URLEncoder.encode(
                                                        file.filename(),
                                                        java.nio.charset.StandardCharsets.UTF_8)
                                                .replace("+", "%20")
                                : "attachment; filename=\"" + file.filename() + "\"")
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .header("X-Content-Type-Options", "nosniff")
                .body(file.bytes());
    }
}
