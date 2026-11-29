// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.api.source;

import com.ifielsc.idict.api.security.Access;
import com.ifielsc.idict.api.security.Sessions;
import com.ifielsc.idict.common.ApiResponse;
import com.ifielsc.idict.common.PageResult;
import com.ifielsc.idict.common.Validation;
import com.ifielsc.idict.contract.catalog.ObjectSummary;
import com.ifielsc.idict.contract.source.DeleteSourceRequest;
import com.ifielsc.idict.contract.source.DeleteSummary;
import com.ifielsc.idict.contract.source.SourceDTO;
import com.ifielsc.idict.contract.source.SourceRequest;
import com.ifielsc.idict.contract.sync.SynchronizeRequest;
import com.ifielsc.idict.contract.sync.TaskDTO;
import com.ifielsc.idict.core.catalog.CatalogService;
import com.ifielsc.idict.core.source.SourceDeletionService;
import com.ifielsc.idict.core.source.SourceService;
import com.ifielsc.idict.core.sync.SyncService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.Map;

@RestController
@RequestMapping("/api/datasources")
@Access(Access.Level.AUTHENTICATED)
public class SourceController {
    private final SourceService sources;
    private final SourceDeletionService deletion;
    private final SyncService sync;
    private final CatalogService catalog;
    private final Sessions sessions;

    public SourceController(
            SourceService sources,
            SourceDeletionService deletion,
            SyncService sync,
            CatalogService catalog,
            Sessions sessions) {
        this.sources = sources;
        this.deletion = deletion;
        this.sync = sync;
        this.catalog = catalog;
        this.sessions = sessions;
    }

    @GetMapping
    public ApiResponse<PageResult<SourceDTO>> queryPage(
            @RequestParam(defaultValue = "1") int pageNo,
            @RequestParam(defaultValue = "20") int pageSize,
            @RequestParam(required = false) String keywords,
            HttpServletRequest request) {
        return ApiResponse.success(
                sources.queryPage(sessions.actor(request), pageNo, pageSize, keywords));
    }

    @Access(value = Access.Level.AUTHENTICATED, action = "DATASOURCE_MANAGE", source = true)
    @GetMapping("/{id}")
    public ApiResponse<SourceDTO> getDetail(@PathVariable String id, HttpServletRequest request) {
        return ApiResponse.success(sources.getDetail(Validation.id(id), sessions.actor(request)));
    }

    @Access(value = Access.Level.AUTHENTICATED, action = "DATASOURCE_MANAGE")
    @PostMapping
    public ResponseEntity<ApiResponse<Map<String, String>>> create(
            @Valid @RequestBody SourceRequest body, HttpServletRequest request) {
        String id = Long.toString(sources.create(body, sessions.actor(request)));
        return ResponseEntity.created(URI.create("/api/datasources/" + id))
                .body(ApiResponse.success(Map.of("id", id)));
    }

    @Access(value = Access.Level.AUTHENTICATED, action = "DATASOURCE_MANAGE", source = true)
    @PutMapping("/{id}")
    public ApiResponse<Void> update(
            @PathVariable String id,
            @Valid @RequestBody SourceRequest body,
            HttpServletRequest request) {
        sources.update(Validation.id(id), body, sessions.actor(request));
        return ApiResponse.success(null);
    }

    @Access(value = Access.Level.AUTHENTICATED, action = "DATASOURCE_MANAGE", source = true)
    @PostMapping("/{id}/test")
    public ApiResponse<Void> test(
            @PathVariable String id,
            @Valid @RequestBody(required = false) SourceRequest body,
            HttpServletRequest request) {
        if (body == null) sources.test(Validation.id(id));
        else sources.testDraft(Validation.id(id), body, sessions.actor(request));
        return ApiResponse.success(null);
    }

    @Access(value = Access.Level.AUTHENTICATED, action = "DATASOURCE_MANAGE")
    @PostMapping("/test")
    public ApiResponse<Void> testNew(
            @Valid @RequestBody SourceRequest body, HttpServletRequest request) {
        sources.testDraft(null, body, sessions.actor(request));
        return ApiResponse.success(null);
    }

    @Access(value = Access.Level.AUTHENTICATED, action = "SYNC_EXECUTE", source = true)
    @PostMapping("/{id}/sync")
    public ResponseEntity<ApiResponse<Map<String, String>>> synchronize(
            @PathVariable String id,
            @RequestBody SynchronizeRequest body,
            HttpServletRequest request) {
        String taskId = Long.toString(sync.synchronize(Validation.id(id), sessions.actor(request)));
        return ResponseEntity.accepted()
                .location(URI.create("/api/task-runs/" + taskId))
                .body(ApiResponse.success(Map.of("taskId", taskId)));
    }

    @GetMapping("/{id}/objects")
    public ApiResponse<PageResult<ObjectSummary>> objects(
            @PathVariable String id,
            @RequestParam(defaultValue = "1") int pageNo,
            @RequestParam(defaultValue = "20") int pageSize,
            @RequestParam(required = false) String kind,
            @RequestParam(required = false) String keywords,
            HttpServletRequest request) {
        long source = Validation.id(id);
        return ApiResponse.success(
                catalog.queryPage(
                        sessions.actor(request),
                        source,
                        kind,
                        keywords,
                        null,
                        false,
                        pageNo,
                        pageSize));
    }

    @Access(value = Access.Level.AUTHENTICATED, action = "SYNC_EXECUTE", source = true)
    @GetMapping("/{id}/tasks")
    public ApiResponse<PageResult<TaskDTO>> tasks(
            @PathVariable String id,
            @RequestParam(defaultValue = "1") int pageNo,
            @RequestParam(defaultValue = "20") int pageSize) {
        return ApiResponse.success(sync.queryPage(Validation.id(id), pageNo, pageSize));
    }

    @Access(value = Access.Level.AUTHENTICATED, action = "DATASOURCE_MANAGE", source = true)
    @GetMapping("/{id}/delete-summary")
    public ApiResponse<DeleteSummary> deleteSummary(
            @PathVariable String id, HttpServletRequest request) {
        return ApiResponse.success(deletion.preview(Validation.id(id), sessions.actor(request)));
    }

    @Access(value = Access.Level.AUTHENTICATED, action = "DATASOURCE_MANAGE", source = true)
    @DeleteMapping("/{id}")
    public ApiResponse<Map<String, Object>> delete(
            @PathVariable String id,
            @Valid @RequestBody DeleteSourceRequest body,
            HttpServletRequest request) {
        boolean clean =
                deletion.delete(
                        Validation.id(id), sessions.actor(request), body.confirmationToken());
        return ApiResponse.success(
                Map.of(
                        "deleted",
                        true,
                        "cleanupComplete",
                        clean,
                        "warningCode",
                        clean ? "" : "EXTERNAL_CLEANUP_FAILED"));
    }
}
