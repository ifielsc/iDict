// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.api.knowledge;

import com.ifielsc.idict.api.security.Access;
import com.ifielsc.idict.api.security.Sessions;
import com.ifielsc.idict.common.ApiResponse;
import com.ifielsc.idict.common.Validation;
import com.ifielsc.idict.contract.knowledge.AssignmentRequest;
import com.ifielsc.idict.contract.knowledge.AttachmentDTO;
import com.ifielsc.idict.contract.knowledge.NoteRequest;
import com.ifielsc.idict.core.knowledge.AttachmentService;
import com.ifielsc.idict.core.knowledge.CategoryService;
import com.ifielsc.idict.core.knowledge.NoteService;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.net.URI;
import java.util.Map;

@RestController
@Access(Access.Level.AUTHENTICATED)
public class KnowledgeController {
    private final NoteService notes;
    private final CategoryService categories;
    private final AttachmentService attachments;
    private final Sessions sessions;

    public KnowledgeController(
            NoteService notes,
            CategoryService categories,
            AttachmentService attachments,
            Sessions sessions) {
        this.notes = notes;
        this.categories = categories;
        this.attachments = attachments;
        this.sessions = sessions;
    }

    @PutMapping("/api/catalog/objects/{id}/note")
    public ApiResponse<Void> update(
            @PathVariable String id, @RequestBody NoteRequest body, HttpServletRequest request) {
        notes.update(sessions.actor(request), Validation.id(id), null, body);
        return ApiResponse.success(null);
    }

    @PutMapping("/api/catalog/objects/{id}/columns/{key}/note")
    public ApiResponse<Void> updateColumn(
            @PathVariable String id,
            @PathVariable String key,
            @RequestBody NoteRequest body,
            HttpServletRequest request) {
        notes.update(sessions.actor(request), Validation.id(id), key, body);
        return ApiResponse.success(null);
    }

    @PutMapping("/api/catalog/objects/{id}/category")
    public ApiResponse<Void> assign(
            @PathVariable String id,
            @RequestBody AssignmentRequest body,
            HttpServletRequest request) {
        categories.assign(sessions.actor(request), Validation.id(id), body);
        return ApiResponse.success(null);
    }

    @PostMapping("/api/catalog/objects/{id}/attachments")
    public ResponseEntity<ApiResponse<AttachmentDTO>> create(
            @PathVariable String id,
            @RequestPart("file") MultipartFile file,
            HttpServletRequest request)
            throws java.io.IOException {
        AttachmentDTO result;
        try (var input = file.getInputStream()) {
            result =
                    attachments.create(
                            sessions.actor(request),
                            Validation.id(id),
                            file.getOriginalFilename(),
                            file.getContentType(),
                            input);
        }
        return ResponseEntity.created(URI.create("/api/attachments/" + result.id()))
                .body(ApiResponse.success(result));
    }

    @GetMapping("/api/attachments/{id}")
    public ResponseEntity<byte[]> download(@PathVariable String id, HttpServletRequest request) {
        var file = attachments.download(sessions.actor(request), Validation.id(id));
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.mimeType()))
                .header("Cache-Control", "no-store")
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Disposition", "inline; filename=image")
                .body(file.bytes());
    }

    @DeleteMapping("/api/attachments/{id}")
    public ApiResponse<Map<String, Object>> delete(
            @PathVariable String id, HttpServletRequest request) {
        boolean clean = attachments.delete(sessions.actor(request), Validation.id(id));
        return ApiResponse.success(
                Map.of(
                        "deleted",
                        true,
                        "cleanupComplete",
                        clean,
                        "warningCode",
                        clean ? "" : "EXTERNAL_CLEANUP_FAILED"));
    }
}
