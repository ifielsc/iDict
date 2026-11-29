// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.api.sample;

import com.ifielsc.idict.api.security.Access;
import com.ifielsc.idict.api.security.Sessions;
import com.ifielsc.idict.common.ApiResponse;
import com.ifielsc.idict.common.Validation;
import com.ifielsc.idict.contract.sample.ScheduleDTO;
import com.ifielsc.idict.contract.sample.ScheduleRequest;
import com.ifielsc.idict.core.sample.ScheduleService;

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
@RequestMapping("/api/datasources/{sourceId}/schedules")
@Access(Access.Level.AUTHENTICATED)
public class ScheduleController {
    private final ScheduleService service;
    private final Sessions sessions;

    public ScheduleController(ScheduleService service, Sessions sessions) {
        this.service = service;
        this.sessions = sessions;
    }

    @GetMapping
    public ApiResponse<List<ScheduleDTO>> queryPage(
            @PathVariable String sourceId, HttpServletRequest r) {
        return ApiResponse.success(service.query(sessions.actor(r), Validation.id(sourceId)));
    }

    @GetMapping("/{id}")
    public ApiResponse<ScheduleDTO> getDetail(
            @PathVariable String sourceId, @PathVariable String id, HttpServletRequest r) {
        return ApiResponse.success(
                service.getDetail(sessions.actor(r), Validation.id(sourceId), Validation.id(id)));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<Map<String, String>>> create(
            @PathVariable String sourceId,
            @RequestBody ScheduleRequest body,
            HttpServletRequest r) {
        long id = service.save(sessions.actor(r), Validation.id(sourceId), null, body);
        return ResponseEntity.created(
                        URI.create("/api/datasources/" + sourceId + "/schedules/" + id))
                .body(ApiResponse.success(Map.of("id", Long.toString(id))));
    }

    @PutMapping("/{id}")
    public ApiResponse<Void> update(
            @PathVariable String sourceId,
            @PathVariable String id,
            @RequestBody ScheduleRequest body,
            HttpServletRequest r) {
        service.save(sessions.actor(r), Validation.id(sourceId), Validation.id(id), body);
        return ApiResponse.success(null);
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(
            @PathVariable String sourceId,
            @PathVariable String id,
            @RequestParam String revision,
            HttpServletRequest r) {
        service.delete(sessions.actor(r), Validation.id(sourceId), Validation.id(id), revision);
        return ApiResponse.success(null);
    }

    @PostMapping("/preview")
    public ApiResponse<List<String>> preview(
            @PathVariable String sourceId,
            @RequestBody com.ifielsc.idict.contract.sample.SchedulePreviewRequest body,
            HttpServletRequest r) {
        return ApiResponse.success(
                service.preview(sessions.actor(r), Validation.id(sourceId), body.cron()));
    }
}
