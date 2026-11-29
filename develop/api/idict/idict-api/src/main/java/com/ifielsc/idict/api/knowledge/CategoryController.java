// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.api.knowledge;

import com.ifielsc.idict.api.security.Access;
import com.ifielsc.idict.api.security.Sessions;
import com.ifielsc.idict.common.ApiResponse;
import com.ifielsc.idict.common.Validation;
import com.ifielsc.idict.contract.knowledge.CategoryDTO;
import com.ifielsc.idict.contract.knowledge.CategoryRequest;
import com.ifielsc.idict.core.knowledge.CategoryService;

import jakarta.servlet.http.HttpServletRequest;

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
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/datasources/{sourceId}/categories")
@Access(Access.Level.AUTHENTICATED)
public class CategoryController {
    private final CategoryService service;
    private final Sessions sessions;

    @GetMapping("/{id}")
    public ApiResponse<CategoryDTO> getDetail(
            @PathVariable String sourceId, @PathVariable String id, HttpServletRequest request) {
        return ApiResponse.success(
                service.getDetail(
                        sessions.actor(request), Validation.id(sourceId), Validation.id(id)));
    }

    public CategoryController(CategoryService service, Sessions sessions) {
        this.service = service;
        this.sessions = sessions;
    }

    @GetMapping
    public ApiResponse<List<CategoryDTO>> queryPage(
            @PathVariable String sourceId,
            @RequestParam(defaultValue = "false") boolean manage,
            @RequestParam(required = false) String keywords,
            HttpServletRequest request) {
        return ApiResponse.success(
                service.query(sessions.actor(request), Validation.id(sourceId), manage, keywords));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<Map<String, String>>> create(
            @PathVariable String sourceId,
            @RequestBody CategoryRequest body,
            HttpServletRequest request) {
        long id = service.create(sessions.actor(request), Validation.id(sourceId), body);
        return ResponseEntity.created(
                        URI.create("/api/datasources/" + sourceId + "/categories/" + id))
                .body(ApiResponse.success(Map.of("id", Long.toString(id))));
    }

    @PutMapping("/{id}")
    public ApiResponse<Void> update(
            @PathVariable String sourceId,
            @PathVariable String id,
            @RequestBody CategoryRequest body,
            HttpServletRequest request) {
        service.update(sessions.actor(request), Validation.id(sourceId), Validation.id(id), body);
        return ApiResponse.success(null);
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(
            @PathVariable String sourceId,
            @PathVariable String id,
            @RequestParam String revision,
            HttpServletRequest request) {
        service.delete(
                sessions.actor(request), Validation.id(sourceId), Validation.id(id), revision);
        return ApiResponse.success(null);
    }
}
