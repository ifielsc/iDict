// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.api.permission;

import com.ifielsc.idict.api.security.Access;
import com.ifielsc.idict.api.security.Sessions;
import com.ifielsc.idict.common.ApiResponse;
import com.ifielsc.idict.common.Validation;
import com.ifielsc.idict.contract.permission.GrantBatchRequest;
import com.ifielsc.idict.contract.permission.GrantBatchResult;
import com.ifielsc.idict.contract.permission.GrantDTO;
import com.ifielsc.idict.contract.permission.GrantRequest;
import com.ifielsc.idict.contract.permission.GrantVersion;
import com.ifielsc.idict.contract.permission.PermissionPreview;
import com.ifielsc.idict.core.permission.GrantService;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;
import java.util.Map;

@RestController
@Access(value = Access.Level.AUTHENTICATED, action = "USER_MANAGE")
public class GrantController {
    private final GrantService service;
    private final Sessions sessions;

    @GetMapping("/api/admin/permissions/targets")
    public ApiResponse<List<com.ifielsc.idict.contract.permission.PermissionTarget>> targets(
            HttpServletRequest request) {
        return ApiResponse.success(service.targets(sessions.actor(request)));
    }

    @GetMapping("/api/admin/roles/{roleId}/grants/{id}")
    public ApiResponse<GrantDTO> getDetail(
            @PathVariable String roleId, @PathVariable String id, HttpServletRequest request) {
        return ApiResponse.success(
                service.getDetail(
                        Validation.id(roleId), Validation.id(id), sessions.actor(request)));
    }

    public GrantController(GrantService service, Sessions sessions) {
        this.service = service;
        this.sessions = sessions;
    }

    @GetMapping("/api/admin/roles/{roleId}/grants")
    public ApiResponse<List<GrantDTO>> queryPage(
            @PathVariable String roleId, HttpServletRequest request) {
        return ApiResponse.success(service.query(Validation.id(roleId), sessions.actor(request)));
    }

    @PostMapping("/api/admin/roles/{roleId}/grants")
    public ResponseEntity<ApiResponse<Map<String, String>>> create(
            @PathVariable String roleId,
            @RequestBody GrantRequest body,
            HttpServletRequest request) {
        long id = service.create(Validation.id(roleId), body, sessions.actor(request));
        return ResponseEntity.created(URI.create("/api/admin/roles/" + roleId + "/grants/" + id))
                .body(ApiResponse.success(Map.of("id", Long.toString(id))));
    }

    @PostMapping("/api/admin/roles/{roleId}/grants/batch")
    public ApiResponse<GrantBatchResult> createBatch(
            @PathVariable String roleId,
            @RequestBody GrantBatchRequest body,
            HttpServletRequest request) {
        return ApiResponse.success(
                service.saveBatch(Validation.id(roleId), body, false, sessions.actor(request)));
    }

    @PutMapping("/api/admin/roles/{roleId}/grants/batch")
    public ApiResponse<GrantBatchResult> updateBatch(
            @PathVariable String roleId,
            @RequestBody GrantBatchRequest body,
            HttpServletRequest request) {
        return ApiResponse.success(
                service.saveBatch(Validation.id(roleId), body, true, sessions.actor(request)));
    }

    @DeleteMapping("/api/admin/roles/{roleId}/grants/batch")
    public ApiResponse<Void> deleteBatch(
            @PathVariable String roleId,
            @RequestBody List<GrantVersion> body,
            HttpServletRequest request) {
        service.deleteBatch(Validation.id(roleId), body, sessions.actor(request));
        return ApiResponse.success(null);
    }

    @PutMapping("/api/admin/roles/{roleId}/grants/{id}")
    public ApiResponse<Void> update(
            @PathVariable String roleId,
            @PathVariable String id,
            @RequestBody GrantRequest body,
            HttpServletRequest request) {
        service.update(Validation.id(roleId), Validation.id(id), body, sessions.actor(request));
        return ApiResponse.success(null);
    }

    @DeleteMapping("/api/admin/roles/{roleId}/grants/{id}")
    public ApiResponse<Void> delete(
            @PathVariable String roleId,
            @PathVariable String id,
            @RequestParam String revision,
            HttpServletRequest request) {
        service.delete(Validation.id(roleId), Validation.id(id), revision, sessions.actor(request));
        return ApiResponse.success(null);
    }

    @GetMapping("/api/admin/permissions/preview")
    public ApiResponse<PermissionPreview> preview(
            @RequestParam String userId,
            @RequestParam String action,
            @RequestParam(required = false) String objectId,
            @RequestParam(required = false) String sourceId,
            HttpServletRequest request) {
        return ApiResponse.success(
                service.preview(
                        sessions.actor(request),
                        Validation.id(userId),
                        action,
                        objectId == null ? null : Validation.id(objectId),
                        sourceId == null ? null : Validation.id(sourceId)));
    }
}
