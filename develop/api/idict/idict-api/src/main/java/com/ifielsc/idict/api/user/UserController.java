// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.api.user;

import com.ifielsc.idict.api.security.Access;
import com.ifielsc.idict.api.security.Sessions;
import com.ifielsc.idict.common.ApiResponse;
import com.ifielsc.idict.common.PageResult;
import com.ifielsc.idict.common.Validation;
import com.ifielsc.idict.contract.BatchDeleteRequest;
import com.ifielsc.idict.contract.user.PasswordSetRequest;
import com.ifielsc.idict.contract.user.UserDTO;
import com.ifielsc.idict.contract.user.UserRequest;
import com.ifielsc.idict.core.user.UserService;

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
@RequestMapping("/api/admin/users")
@Access(value = Access.Level.AUTHENTICATED, action = "USER_MANAGE")
public class UserController {
    private final UserService service;
    private final Sessions sessions;

    public UserController(UserService service, Sessions sessions) {
        this.service = service;
        this.sessions = sessions;
    }

    @GetMapping
    public ApiResponse<PageResult<UserDTO>> queryPage(
            @RequestParam(defaultValue = "1") int pageNo,
            @RequestParam(defaultValue = "20") int pageSize,
            @RequestParam(required = false) String keywords,
            @RequestParam(required = false) Boolean enabled,
            @RequestParam(required = false) String roleId) {
        return ApiResponse.success(service.queryPage(pageNo, pageSize, keywords, enabled, roleId));
    }

    @GetMapping("/{id}")
    public ApiResponse<UserDTO> getDetail(@PathVariable String id) {
        return ApiResponse.success(service.getDetail(Validation.id(id)));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<Map<String, String>>> create(
            @Valid @RequestBody UserRequest body, HttpServletRequest request) {
        String id = Long.toString(service.create(body, sessions.actor(request)));
        return ResponseEntity.created(URI.create("/api/admin/users/" + id))
                .body(ApiResponse.success(Map.of("id", id)));
    }

    @PutMapping("/{id}")
    public ApiResponse<Void> update(
            @PathVariable String id,
            @Valid @RequestBody UserRequest body,
            HttpServletRequest request) {
        service.update(Validation.id(id), body, sessions.actor(request));
        return ApiResponse.success(null);
    }

    @PostMapping("/{id}/password")
    public ApiResponse<Void> setPassword(
            @PathVariable String id,
            @Valid @RequestBody PasswordSetRequest body,
            HttpServletRequest request) {
        service.setPassword(Validation.id(id), body, sessions.actor(request));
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
