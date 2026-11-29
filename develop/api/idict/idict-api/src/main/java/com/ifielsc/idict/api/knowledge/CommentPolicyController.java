// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.api.knowledge;

import com.ifielsc.idict.api.security.Access;
import com.ifielsc.idict.api.security.Sessions;
import com.ifielsc.idict.common.ApiResponse;
import com.ifielsc.idict.common.Validation;
import com.ifielsc.idict.contract.knowledge.CommentPolicyDTO;
import com.ifielsc.idict.contract.knowledge.CommentPolicyRequest;
import com.ifielsc.idict.contract.knowledge.CommentPreviewRequest;
import com.ifielsc.idict.contract.knowledge.ParsedComment;
import com.ifielsc.idict.core.knowledge.CommentPolicyService;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Access(Access.Level.AUTHENTICATED)
public class CommentPolicyController {
    private final CommentPolicyService service;
    private final Sessions sessions;

    public CommentPolicyController(CommentPolicyService service, Sessions sessions) {
        this.service = service;
        this.sessions = sessions;
    }

    @GetMapping("/api/sources/{id}/comment-policy")
    public ApiResponse<CommentPolicyDTO> get(@PathVariable String id, HttpServletRequest request) {
        return ApiResponse.success(service.get(sessions.actor(request), Validation.id(id)));
    }

    @PutMapping("/api/sources/{id}/comment-policy")
    public ApiResponse<Void> update(
            @PathVariable String id,
            @RequestBody CommentPolicyRequest body,
            HttpServletRequest request) {
        service.update(sessions.actor(request), Validation.id(id), body);
        return ApiResponse.success(null);
    }

    @PostMapping("/api/sources/{id}/comment-policy/preview")
    public ApiResponse<ParsedComment> preview(
            @PathVariable String id,
            @RequestBody CommentPreviewRequest body,
            HttpServletRequest request) {
        return ApiResponse.success(
                service.preview(sessions.actor(request), Validation.id(id), body));
    }
}
