// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.api.catalog;

import com.ifielsc.idict.api.security.Access;
import com.ifielsc.idict.api.security.Sessions;
import com.ifielsc.idict.common.ApiResponse;
import com.ifielsc.idict.common.PageResult;
import com.ifielsc.idict.common.Validation;
import com.ifielsc.idict.contract.catalog.CatalogSource;
import com.ifielsc.idict.contract.catalog.ObjectDetail;
import com.ifielsc.idict.contract.catalog.ObjectKindCount;
import com.ifielsc.idict.contract.catalog.ObjectSummary;
import com.ifielsc.idict.contract.sync.DifferenceDTO;
import com.ifielsc.idict.contract.sync.TaskDTO;
import com.ifielsc.idict.core.catalog.CatalogService;
import com.ifielsc.idict.core.permission.PermissionService;
import com.ifielsc.idict.core.sync.SyncService;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@Access(Access.Level.AUTHENTICATED)
public class CatalogController {
    private final CatalogService catalog;
    private final SyncService sync;
    private final Sessions sessions;
    private final PermissionService permissions;

    public CatalogController(
            CatalogService catalog,
            SyncService sync,
            Sessions sessions,
            PermissionService permissions) {
        this.catalog = catalog;
        this.sync = sync;
        this.sessions = sessions;
        this.permissions = permissions;
    }

    @GetMapping("/api/catalog/sources")
    public ApiResponse<List<CatalogSource>> sources(HttpServletRequest request) {
        return ApiResponse.success(catalog.sources(sessions.actor(request)));
    }

    @GetMapping("/api/catalog/search")
    public ApiResponse<PageResult<ObjectSummary>> queryPage(
            @RequestParam(required = false) String sourceId,
            @RequestParam(required = false) String kind,
            @RequestParam(required = false) String keywords,
            @RequestParam(required = false) String categoryId,
            @RequestParam(defaultValue = "false") boolean uncategorized,
            @RequestParam(defaultValue = "false") boolean includeDescendants,
            @RequestParam(defaultValue = "1") int pageNo,
            @RequestParam(defaultValue = "20") int pageSize,
            HttpServletRequest request) {
        return ApiResponse.success(
                catalog.queryPage(
                        sessions.actor(request),
                        sourceId == null ? null : Validation.id(sourceId),
                        kind,
                        keywords,
                        categoryId == null ? null : Validation.id(categoryId),
                        uncategorized,
                        pageNo,
                        pageSize,
                        includeDescendants));
    }

    @GetMapping("/api/catalog/objects/{id}")
    public ApiResponse<ObjectDetail> getDetail(
            @PathVariable String id, HttpServletRequest request) {
        return ApiResponse.success(catalog.getDetail(sessions.actor(request), Validation.id(id)));
    }

    @GetMapping("/api/catalog/kinds")
    public ApiResponse<List<ObjectKindCount>> kindCounts(
            @RequestParam(required = false) String sourceId,
            @RequestParam(required = false) String keywords,
            @RequestParam(required = false) String categoryId,
            @RequestParam(defaultValue = "false") boolean uncategorized,
            @RequestParam(defaultValue = "false") boolean includeDescendants,
            HttpServletRequest request) {
        return ApiResponse.success(
                catalog.kindCounts(
                        sessions.actor(request),
                        sourceId == null ? null : Validation.id(sourceId),
                        keywords,
                        categoryId == null ? null : Validation.id(categoryId),
                        uncategorized,
                        includeDescendants));
    }

    @GetMapping("/api/task-runs/{id}")
    public ApiResponse<TaskDTO> task(@PathVariable String id, HttpServletRequest request) {
        return ApiResponse.success(sync.getDetail(sessions.actor(request), Validation.id(id)));
    }

    @GetMapping("/api/task-runs/{id}/differences")
    public ApiResponse<List<DifferenceDTO>> differences(
            @PathVariable String id, HttpServletRequest request) {
        return ApiResponse.success(sync.differences(sessions.actor(request), Validation.id(id)));
    }
}
