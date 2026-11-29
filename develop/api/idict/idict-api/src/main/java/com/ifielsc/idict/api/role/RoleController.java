// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.api.role;

import com.ifielsc.idict.api.security.Access;
import com.ifielsc.idict.api.security.Sessions;
import com.ifielsc.idict.common.ApiResponse;
import com.ifielsc.idict.common.PageResult;
import com.ifielsc.idict.common.Validation;
import com.ifielsc.idict.contract.BatchDeleteRequest;
import com.ifielsc.idict.contract.role.RoleDTO;
import com.ifielsc.idict.contract.role.RoleRequest;
import com.ifielsc.idict.core.role.RoleService;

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
@RequestMapping("/api/admin/roles")
@Access(value = Access.Level.AUTHENTICATED, action = "USER_MANAGE")
public class RoleController {
    private final RoleService service;
    private final Sessions sessions;

    public RoleController(RoleService service, Sessions sessions) {
        this.service = service;
        this.sessions = sessions;
    }

    @GetMapping
    public ApiResponse<PageResult<RoleDTO>> queryPage(
            @RequestParam(defaultValue = "1") int pageNo,
            @RequestParam(defaultValue = "20") int pageSize,
            @RequestParam(required = false) String keywords) {
        return ApiResponse.success(service.queryPage(pageNo, pageSize, keywords));
    }

    @GetMapping("/{id}")
    public ApiResponse<RoleDTO> getDetail(@PathVariable String id) {
        return ApiResponse.success(service.getDetail(Validation.id(id)));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<Map<String, String>>> create(
            @Valid @RequestBody RoleRequest body, HttpServletRequest request) {
        String id = Long.toString(service.create(body, sessions.actor(request)));
        return ResponseEntity.created(URI.create("/api/admin/roles/" + id))
                .body(ApiResponse.success(Map.of("id", id)));
    }

    @PutMapping("/{id}")
    public ApiResponse<Void> update(
            @PathVariable String id,
            @Valid @RequestBody RoleRequest body,
            HttpServletRequest request) {
        service.update(Validation.id(id), body, sessions.actor(request));
        return ApiResponse.success(null);
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable String id, HttpServletRequest request) {
        service.delete(Validation.id(id), sessions.actor(request));
        return ApiResponse.success(null);
    }

    @DeleteMapping
    public ApiResponse<Void> deleteBatch(
            @Valid @RequestBody BatchDeleteRequest body, HttpServletRequest request) {
        service.deleteBatch(
                body.ids().stream().map(Validation::id).toList(), sessions.actor(request));
        return ApiResponse.success(null);
    }
}
