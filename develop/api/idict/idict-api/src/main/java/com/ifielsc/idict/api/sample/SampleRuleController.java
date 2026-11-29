// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.api.sample;

import com.ifielsc.idict.api.security.Access;
import com.ifielsc.idict.api.security.Sessions;
import com.ifielsc.idict.common.ApiResponse;
import com.ifielsc.idict.common.Validation;
import com.ifielsc.idict.contract.sample.SampleRuleDTO;
import com.ifielsc.idict.contract.sample.SampleRuleRequest;
import com.ifielsc.idict.core.sample.SampleConfiguration;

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
@RequestMapping("/api/datasources/{sourceId}/sample-rules")
@Access(Access.Level.AUTHENTICATED)
public class SampleRuleController {
    private final SampleConfiguration service;
    private final Sessions sessions;

    public SampleRuleController(SampleConfiguration service, Sessions sessions) {
        this.service = service;
        this.sessions = sessions;
    }

    @GetMapping
    public ApiResponse<List<SampleRuleDTO>> queryPage(
            @PathVariable String sourceId, HttpServletRequest r) {
        return ApiResponse.success(service.rules(sessions.actor(r), Validation.id(sourceId)));
    }

    @GetMapping("/{id}")
    public ApiResponse<SampleRuleDTO> getDetail(
            @PathVariable String sourceId, @PathVariable String id, HttpServletRequest r) {
        return ApiResponse.success(
                service.rule(sessions.actor(r), Validation.id(sourceId), Validation.id(id)));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<Map<String, String>>> create(
            @PathVariable String sourceId,
            @RequestBody SampleRuleRequest body,
            HttpServletRequest r) {
        long id = service.saveRule(sessions.actor(r), Validation.id(sourceId), null, body);
        return ResponseEntity.created(
                        URI.create("/api/datasources/" + sourceId + "/sample-rules/" + id))
                .body(ApiResponse.success(Map.of("id", Long.toString(id))));
    }

    @PutMapping("/{id}")
    public ApiResponse<Void> update(
            @PathVariable String sourceId,
            @PathVariable String id,
            @RequestBody SampleRuleRequest body,
            HttpServletRequest r) {
        service.saveRule(sessions.actor(r), Validation.id(sourceId), Validation.id(id), body);
        return ApiResponse.success(null);
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(
            @PathVariable String sourceId,
            @PathVariable String id,
            @RequestParam String revision,
            HttpServletRequest r) {
        service.deleteRule(sessions.actor(r), Validation.id(sourceId), Validation.id(id), revision);
        return ApiResponse.success(null);
    }

    @PostMapping("/preview")
    public ApiResponse<com.ifielsc.idict.contract.sample.SamplePreview> preview(
            @PathVariable String sourceId, HttpServletRequest r) {
        return ApiResponse.success(service.preview(sessions.actor(r), Validation.id(sourceId)));
    }
}
