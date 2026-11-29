// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.api.sample;

import com.ifielsc.idict.api.security.Access;
import com.ifielsc.idict.api.security.Sessions;
import com.ifielsc.idict.common.ApiResponse;
import com.ifielsc.idict.common.Validation;
import com.ifielsc.idict.contract.sample.QueryRequest;
import com.ifielsc.idict.contract.sample.QueryResult;
import com.ifielsc.idict.contract.sample.ReadAccountTestResult;
import com.ifielsc.idict.contract.sample.SampleConfigDTO;
import com.ifielsc.idict.contract.sample.SampleConfigRequest;
import com.ifielsc.idict.contract.sample.SampleDTO;
import com.ifielsc.idict.contract.sync.SynchronizeRequest;
import com.ifielsc.idict.core.sample.QueryService;
import com.ifielsc.idict.core.sample.SampleConfiguration;
import com.ifielsc.idict.core.sample.SampleService;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api")
@Access(Access.Level.AUTHENTICATED)
public class SampleController {
    private final SampleConfiguration config;
    private final SampleService samples;
    private final QueryService queries;
    private final Sessions sessions;

    public SampleController(
            SampleConfiguration config,
            SampleService samples,
            QueryService queries,
            Sessions sessions) {
        this.config = config;
        this.samples = samples;
        this.queries = queries;
        this.sessions = sessions;
    }

    @GetMapping("/datasources/{sourceId}/sample-config")
    public ApiResponse<SampleConfigDTO> config(
            @PathVariable String sourceId, HttpServletRequest r) {
        return ApiResponse.success(config.getDetail(sessions.actor(r), Validation.id(sourceId)));
    }

    @PutMapping("/datasources/{sourceId}/sample-config")
    public ApiResponse<Map<String, Object>> updateConfig(
            @PathVariable String sourceId,
            @RequestBody SampleConfigRequest body,
            HttpServletRequest r) {
        boolean clean = config.update(sessions.actor(r), Validation.id(sourceId), body);
        return ApiResponse.success(
                Map.of(
                        "cleanupComplete",
                        clean,
                        "warningCode",
                        clean ? "" : "EXTERNAL_CLEANUP_FAILED"));
    }

    @PostMapping("/datasources/{sourceId}/sample-config/test")
    public ApiResponse<ReadAccountTestResult> testConfig(
            @PathVariable String sourceId,
            @RequestBody SampleConfigRequest body,
            HttpServletRequest r) {
        return ApiResponse.success(config.test(sessions.actor(r), Validation.id(sourceId), body));
    }

    @GetMapping("/catalog/objects/{id}/sample")
    public ApiResponse<SampleDTO> sample(@PathVariable String id, HttpServletRequest r) {
        return ApiResponse.success(samples.read(sessions.actor(r), Validation.id(id)));
    }

    @PostMapping("/datasources/{sourceId}/samples/sync")
    public ResponseEntity<ApiResponse<Map<String, String>>> synchronize(
            @PathVariable String sourceId,
            @RequestBody SynchronizeRequest body,
            HttpServletRequest r) {
        long id = samples.synchronize(sessions.actor(r), Validation.id(sourceId), "MANUAL");
        return ResponseEntity.accepted()
                .body(ApiResponse.success(Map.of("taskId", Long.toString(id))));
    }

    @PostMapping("/datasources/{sourceId}/queries")
    public ApiResponse<QueryResult> query(
            @PathVariable String sourceId, @RequestBody QueryRequest body, HttpServletRequest r) {
        return ApiResponse.success(
                queries.execute(sessions.actor(r), Validation.id(sourceId), body));
    }

    @DeleteMapping("/datasources/{sourceId}/queries/{requestId}")
    public ApiResponse<Void> cancel(
            @PathVariable String sourceId, @PathVariable String requestId, HttpServletRequest r) {
        queries.cancel(sessions.actor(r), Validation.id(sourceId), requestId);
        return ApiResponse.success(null);
    }
}
