// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.contract.knowledge;

public record AttachmentDTO(
        String id, String mimeType, long sizeBytes, String originalName, String createdAt) {}
