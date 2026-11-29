// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.knowledge;

import com.ifielsc.idict.common.BusinessException;
import com.ifielsc.idict.common.ErrorCode;
import com.ifielsc.idict.contract.knowledge.AttachmentDTO;
import com.ifielsc.idict.core.audit.AuditService;
import com.ifielsc.idict.core.permission.PermissionService;
import com.ifielsc.idict.core.source.SourceExtension;
import com.ifielsc.idict.core.source.SourceLocks;
import com.ifielsc.idict.core.support.IdAllocator;
import com.ifielsc.idict.core.support.ManagementTransactions;
import com.ifielsc.idict.core.support.ManagementValues;
import com.ifielsc.idict.infra.entity.AttachmentRow;
import com.ifielsc.idict.infra.mapper.KnowledgeMapper;
import com.ifielsc.idict.infra.mapper.MetadataMapper;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import javax.imageio.ImageIO;

@Service
public class AttachmentService implements SourceExtension {
    public static final int MAX_BYTES = 5 * 1024 * 1024;
    private final Path root;
    private final KnowledgeMapper mapper;
    private final MetadataMapper metadata;
    private final PermissionService permissions;
    private final SourceLocks locks;
    private final ManagementTransactions transactions;
    private final IdAllocator ids;
    private final Clock clock;
    private final AuditService audit;

    public AttachmentService(
            @Value("${idict.runtime-directory}") String runtime,
            KnowledgeMapper mapper,
            MetadataMapper metadata,
            PermissionService permissions,
            SourceLocks locks,
            ManagementTransactions transactions,
            IdAllocator ids,
            Clock clock,
            AuditService audit) {
        this.root = Path.of(runtime).toAbsolutePath().normalize().resolve("attachments");
        this.mapper = mapper;
        this.metadata = metadata;
        this.permissions = permissions;
        this.locks = locks;
        this.transactions = transactions;
        this.ids = ids;
        this.clock = clock;
        this.audit = audit;
    }

    public record Download(byte[] bytes, String mimeType) {}

    public AttachmentDTO create(
            long actor, long objectId, String name, String declaredMime, InputStream input) {
        var initial = permissions.object(actor, objectId, "ANNOTATION_EDIT");
        NoteService.table(initial);
        Download image = validate(input, declaredMime);
        if (name == null
                || name.isBlank()
                || name.length() > 128
                || name.chars().anyMatch(c -> c < 32)
                || name.contains("/")
                || name.contains("\\")) throw new BusinessException(ErrorCode.INVALID_ATTACHMENT);
        var result =
                locks.with(
                        initial.sourceId(),
                        () -> {
                            final Path[] written = {null};
                            try {
                                return transactions.execute(
                                        () -> {
                                            var owner =
                                                    permissions.object(
                                                            actor, objectId, "ANNOTATION_EDIT");
                                            var existing =
                                                    mapper.attachments(
                                                            owner.sourceId(), owner.resourceKey());
                                            if (existing.size() >= 20)
                                                throw new BusinessException(
                                                        ErrorCode.INVALID_ATTACHMENT);
                                            String key =
                                                    UUID.randomUUID().toString().replace("-", "");
                                            var now = LocalDateTime.now(clock);
                                            var row =
                                                    new AttachmentRow(
                                                            ids.next("attachment"),
                                                            owner.sourceId(),
                                                            owner.resourceKey(),
                                                            key,
                                                            image.mimeType(),
                                                            (long) image.bytes().length,
                                                            name,
                                                            now);
                                            Path file = path(row);
                                            try {
                                                Files.createDirectories(file.getParent());
                                                boundary(file);
                                                Files.write(
                                                        file,
                                                        image.bytes(),
                                                        StandardOpenOption.CREATE_NEW);
                                                written[0] = file;
                                            } catch (Exception ex) {
                                                throw new BusinessException(
                                                        ErrorCode.ATTACHMENT_STORAGE_FAILED);
                                            }
                                            mapper.insertAttachment(row);
                                            mapper.touch(owner.sourceId());
                                            return new AttachmentDTO(
                                                    row.id().toString(),
                                                    row.mimeType(),
                                                    row.sizeBytes(),
                                                    row.originalName(),
                                                    ManagementValues.time(now));
                                        });
                            } catch (RuntimeException ex) {
                                if (written[0] != null)
                                    try {
                                        Files.deleteIfExists(written[0]);
                                    } catch (Exception cleanup) {
                                        throw new BusinessException(
                                                ErrorCode.ATTACHMENT_STORAGE_FAILED);
                                    }
                                throw ex;
                            }
                        });
        audit.record(actor, "ATTACHMENT_CREATE", objectId);
        return result;
    }

    private Download validate(InputStream input, String declaredMime) {
        try {
            byte[] bytes = input.readNBytes(MAX_BYTES + 1);
            if (bytes.length == 0 || bytes.length > MAX_BYTES) throw new IllegalArgumentException();
            try (var stream =
                    new javax.imageio.stream.MemoryCacheImageInputStream(
                            new ByteArrayInputStream(bytes))) {
                var readers = ImageIO.getImageReaders(stream);
                if (!readers.hasNext()) throw new IllegalArgumentException();
                var reader = readers.next();
                try {
                    reader.setInput(stream, true, true);
                    String format = reader.getFormatName().toLowerCase(java.util.Locale.ROOT);
                    if (!List.of("png", "jpeg").contains(format))
                        throw new IllegalArgumentException();
                    String mime = "image/" + format;
                    if (!mime.equals(declaredMime)) throw new IllegalArgumentException();
                    int w = reader.getWidth(0), h = reader.getHeight(0);
                    if (w < 1 || h < 1 || w > 8192 || h > 8192 || (long) w * h > 16000000)
                        throw new IllegalArgumentException();
                    var decoded = reader.read(0);
                    var out = new ByteArrayOutputStream();
                    if (!ImageIO.write(decoded, format, out) || out.size() > MAX_BYTES)
                        throw new IllegalArgumentException();
                    return new Download(out.toByteArray(), mime);
                } finally {
                    reader.dispose();
                }
            }
        } catch (Exception ex) {
            throw new BusinessException(ErrorCode.INVALID_ATTACHMENT);
        }
    }

    private AttachmentRow require(long actor, long id, String action) {
        var row = mapper.attachment(id);
        if (row == null) throw new BusinessException(ErrorCode.NOT_FOUND);
        var owner =
                metadata.all(row.sourceId()).stream()
                        .filter(o -> o.resourceKey().equals(row.ownerResourceKey()))
                        .findFirst()
                        .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        permissions.object(actor, owner.id(), action);
        return row;
    }

    public Download download(long actor, long id) {
        return transactions.execute(
                () -> {
                    var row = require(actor, id, "RESOURCE_READ");
                    try {
                        return new Download(Files.readAllBytes(path(row)), row.mimeType());
                    } catch (Exception ex) {
                        throw new BusinessException(ErrorCode.NOT_FOUND);
                    }
                });
    }

    public boolean delete(long actor, long id) {
        var initial = require(actor, id, "ANNOTATION_EDIT");
        var auditContext = audit.capture("ATTACHMENT_DELETE", id);
        boolean clean =
                locks.with(
                        initial.sourceId(),
                        () -> {
                            var row =
                                    transactions.execute(
                                            () -> {
                                                var current = require(actor, id, "ANNOTATION_EDIT");
                                                mapper.deleteAttachment(id);
                                                mapper.touch(current.sourceId());
                                                return current;
                                            });
                            try {
                                Files.deleteIfExists(path(row));
                                return true;
                            } catch (Exception ex) {
                                return false;
                            }
                        });
        audit.record(
                actor,
                clean ? "ATTACHMENT_DELETE" : "ATTACHMENT_DELETE_CLEANUP_FAILED",
                id,
                clean ? "OK" : "EXTERNAL_CLEANUP_FAILED",
                null,
                auditContext);
        return clean;
    }

    private Path path(AttachmentRow row) {
        if (!row.storageKey().matches("[a-f0-9]{32}"))
            throw new BusinessException(ErrorCode.ATTACHMENT_STORAGE_FAILED);
        Path file = root.resolve(row.sourceId().toString()).resolve(row.storageKey());
        boundary(file);
        return file;
    }

    private void boundary(Path file) {
        if (!file.normalize().startsWith(root) || file.equals(root))
            throw new BusinessException(ErrorCode.ATTACHMENT_STORAGE_FAILED);
        // Reject junctions/symbolic links in every existing component, including runtime ancestors.
        for (Path p = file; p != null; p = p.getParent()) {
            if (Files.isSymbolicLink(p))
                throw new BusinessException(ErrorCode.ATTACHMENT_STORAGE_FAILED);
            try {
                if (Files.exists(p, LinkOption.NOFOLLOW_LINKS)
                        && !p.toRealPath().equals(p.toAbsolutePath().normalize()))
                    throw new BusinessException(ErrorCode.ATTACHMENT_STORAGE_FAILED);
            } catch (java.io.IOException ex) {
                throw new BusinessException(ErrorCode.ATTACHMENT_STORAGE_FAILED);
            }
        }
    }

    @Override
    public void cleanupExternal(long source) {
        Path directory = root.resolve(Long.toString(source));
        boundary(directory);
        if (!Files.exists(directory, LinkOption.NOFOLLOW_LINKS)) return;
        try (var files = Files.walk(directory)) {
            for (Path file : files.sorted(Comparator.reverseOrder()).toList()) {
                boundary(file);
                Files.delete(file);
            }
        } catch (Exception ex) {
            throw new BusinessException(ErrorCode.ATTACHMENT_STORAGE_FAILED);
        }
    }
}
