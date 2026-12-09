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
import com.ifielsc.idict.contract.catalog.PortalObject;
import com.ifielsc.idict.contract.knowledge.CategoryDTO;
import com.ifielsc.idict.core.catalog.PortalCatalogService;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@Access(Access.Level.AUTHENTICATED)
public class PortalCatalogController {
    private final PortalCatalogService portal;
    private final Sessions sessions;

    public PortalCatalogController(PortalCatalogService portal, Sessions sessions) {
        this.portal = portal;
        this.sessions = sessions;
    }

    @GetMapping("/api/catalog/portal/sources")
    public ApiResponse<List<CatalogSource>> sources(HttpServletRequest request) {
        return ApiResponse.success(portal.sources(sessions.actor(request)));
    }

    @GetMapping("/api/catalog/portal/search")
    public ApiResponse<PageResult<PortalObject>> search(
            @RequestParam(required = false) String sourceId,
            @RequestParam(required = false) String keywords,
            @RequestParam(defaultValue = "ALL") String target,
            @RequestParam(required = false) String categoryId,
            @RequestParam(defaultValue = "false") boolean uncategorized,
            @RequestParam(defaultValue = "false") boolean includeDescendants,
            @RequestParam(defaultValue = "1") int pageNo,
            @RequestParam(defaultValue = "20") int pageSize,
            HttpServletRequest request) {
        return ApiResponse.success(
                portal.search(
                        sessions.actor(request),
                        sourceId == null ? null : Validation.id(sourceId),
                        keywords,
                        target,
                        categoryId == null ? null : Validation.id(categoryId),
                        uncategorized,
                        includeDescendants,
                        pageNo,
                        pageSize));
    }

    @GetMapping("/api/catalog/portal/sources/{id}/categories")
    public ApiResponse<List<CategoryDTO>> categories(
            @PathVariable String id, HttpServletRequest request) {
        return ApiResponse.success(portal.categories(sessions.actor(request), Validation.id(id)));
    }

    @GetMapping("/api/catalog/portal/objects/{id}")
    public ApiResponse<ObjectDetail> detail(@PathVariable String id, HttpServletRequest request) {
        return ApiResponse.success(portal.detail(sessions.actor(request), Validation.id(id)));
    }

    @GetMapping("/api/catalog/portal/sources/{sourceId}/objects/{key}")
    public ApiResponse<ObjectDetail> resolve(
            @PathVariable String sourceId, @PathVariable String key, HttpServletRequest request) {
        return ApiResponse.success(
                portal.resolve(sessions.actor(request), Validation.id(sourceId), key));
    }
}
