// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.api.audit;

import com.ifielsc.idict.api.security.Access;
import com.ifielsc.idict.api.security.Sessions;
import com.ifielsc.idict.common.ApiResponse;
import com.ifielsc.idict.common.PageResult;
import com.ifielsc.idict.common.Validation;
import com.ifielsc.idict.contract.audit.AuditDTO;
import com.ifielsc.idict.core.audit.AuditQueryService;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/audits")
@Access(value = Access.Level.AUTHENTICATED, action = "SYSTEM_MANAGE")
public class AuditController {
    private final AuditQueryService service;
    private final Sessions sessions;

    public AuditController(AuditQueryService service, Sessions sessions) {
        this.service = service;
        this.sessions = sessions;
    }

    @GetMapping
    public ApiResponse<PageResult<AuditDTO>> queryPage(
            HttpServletRequest request,
            @RequestParam(defaultValue = "1") int pageNo,
            @RequestParam(defaultValue = "20") int pageSize,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String until,
            @RequestParam(required = false) String operator,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String result,
            @RequestParam(required = false) String sourceId,
            @RequestParam(required = false) String target,
            @RequestParam(required = false) String actionGroup,
            @RequestParam(required = false) String resultGroup) {
        return ApiResponse.success(
                service.queryPage(
                        sessions.actor(request),
                        pageNo,
                        pageSize,
                        from,
                        until,
                        operator,
                        action,
                        result,
                        sourceId == null ? null : Validation.id(sourceId),
                        target,
                        actionGroup,
                        resultGroup));
    }

    @GetMapping("/{id}")
    public ApiResponse<AuditDTO> getDetail(HttpServletRequest request, @PathVariable String id) {
        return ApiResponse.success(service.getDetail(sessions.actor(request), Validation.id(id)));
    }
}
