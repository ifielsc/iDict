// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.knowledge;

import com.ifielsc.idict.common.BusinessException;
import com.ifielsc.idict.common.ErrorCode;
import com.ifielsc.idict.common.Validation;
import com.ifielsc.idict.contract.knowledge.CommentPolicyDTO;
import com.ifielsc.idict.contract.knowledge.NoteDTO;
import com.ifielsc.idict.contract.knowledge.NoteRequest;
import com.ifielsc.idict.contract.knowledge.ParsedComment;
import com.ifielsc.idict.core.audit.AuditService;
import com.ifielsc.idict.core.catalog.MetadataCodec;
import com.ifielsc.idict.core.permission.PermissionService;
import com.ifielsc.idict.core.source.SourceExtension;
import com.ifielsc.idict.core.source.SourceLocks;
import com.ifielsc.idict.core.support.IdAllocator;
import com.ifielsc.idict.core.support.ManagementTransactions;
import com.ifielsc.idict.core.support.ManagementValues;
import com.ifielsc.idict.infra.entity.MetaObjectRow;
import com.ifielsc.idict.infra.entity.NoteRow;
import com.ifielsc.idict.infra.mapper.KnowledgeMapper;
import com.ifielsc.idict.infra.mapper.MetadataMapper;

import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

@Service
public class NoteService implements SourceExtension {
    private static final Pattern IMAGE =
            Pattern.compile("!\\[[^\\]\\r\\n]{0,128}\\]\\(attachment:([1-9][0-9]*)\\)");
    private final KnowledgeMapper mapper;
    private final MetadataMapper metadata;
    private final PermissionService permissions;
    private final MetadataCodec codec;
    private final SourceLocks locks;
    private final ManagementTransactions transactions;
    private final IdAllocator ids;
    private final Clock clock;
    private final AuditService audit;
    private final CommentPolicyService commentPolicies;

    public NoteService(
            KnowledgeMapper mapper,
            MetadataMapper metadata,
            PermissionService permissions,
            MetadataCodec codec,
            SourceLocks locks,
            ManagementTransactions transactions,
            IdAllocator ids,
            Clock clock,
            AuditService audit,
            CommentPolicyService commentPolicies) {
        this.mapper = mapper;
        this.metadata = metadata;
        this.permissions = permissions;
        this.codec = codec;
        this.locks = locks;
        this.transactions = transactions;
        this.ids = ids;
        this.clock = clock;
        this.audit = audit;
        this.commentPolicies = commentPolicies;
    }

    public void update(long actor, long objectId, String columnKey, NoteRequest request) {
        var initial = permissions.object(actor, objectId, "ANNOTATION_EDIT");
        locks.with(
                initial.sourceId(),
                () ->
                        transactions.execute(
                                () -> {
                                    var object =
                                            permissions.object(actor, objectId, "ANNOTATION_EDIT");
                                    table(object);
                                    if (columnKey != null
                                            && metadata.columns(objectId).stream()
                                                    .noneMatch(
                                                            c ->
                                                                    codec.columnKey(
                                                                                    object
                                                                                            .resourceKey(),
                                                                                    c.name())
                                                                            .equals(columnKey)))
                                        throw new BusinessException(ErrorCode.NOT_FOUND);
                                    validate(object, columnKey, request);
                                    if (request.visibleToUsers() != null
                                            && !permissions.admin(actor))
                                        throw new BusinessException(ErrorCode.FORBIDDEN);
                                    var old =
                                            mapper.note(
                                                    object.sourceId(),
                                                    object.resourceKey(),
                                                    columnKey);
                                    revision(
                                            old == null ? null : old.rowRevision(),
                                            request.revision());
                                    var now = LocalDateTime.now(clock);
                                    var pair =
                                            columnKey != null
                                                            && request.commentMode()
                                                                    .equals("OVERRIDE")
                                                    ? (request.fieldLabel() != null
                                                            ? new com.ifielsc.idict.contract
                                                                    .knowledge.ParsedComment(
                                                                    request.fieldLabel(),
                                                                    request.fieldRemark(),
                                                                    "MANUAL")
                                                            : commentPolicies.parse(
                                                                    object.sourceId(),
                                                                    request.commentOverride()))
                                                    : null;
                                    var row =
                                            new NoteRow(
                                                    old == null
                                                            ? ids.next(
                                                                    columnKey == null
                                                                            ? "object_note"
                                                                            : "column_note")
                                                            : old.id(),
                                                    object.sourceId(),
                                                    object.resourceKey(),
                                                    columnKey,
                                                    request.commentMode(),
                                                    request.commentMode().equals("INHERIT")
                                                            ? null
                                                            : request.commentOverride() != null
                                                                    ? request.commentOverride()
                                                                    : old == null
                                                                            ? null
                                                                            : old.commentOverride(),
                                                    request.description(),
                                                    request.updateFrequency(),
                                                    time(request.businessUpdatedAt()),
                                                    old == null ? 1L : old.rowRevision(),
                                                    old == null ? now : old.createdAt(),
                                                    now,
                                                    pair == null ? null : pair.fieldLabel(),
                                                    pair == null ? null : pair.fieldRemark(),
                                                    columnKey == null ? 0 : 1,
                                                    columnKey != null
                                                            ? null
                                                            : request.visibleToUsers() != null
                                                                    ? request.visibleToUsers()
                                                                    : old == null
                                                                            || !Boolean.FALSE
                                                                                    .equals(
                                                                                            old
                                                                                                    .visibleToUsers()));
                                    if (old == null) mapper.insertNote(row);
                                    else if (mapper.updateNote(row) != 1)
                                        throw new BusinessException(ErrorCode.CONFLICT);
                                    mapper.touch(object.sourceId());
                                    return null;
                                }));
        audit.record(
                actor, columnKey == null ? "OBJECT_NOTE_UPDATE" : "COLUMN_NOTE_UPDATE", objectId);
    }

    public static void table(MetaObjectRow object) {
        if (!Set.of("TABLE", "VIEW").contains(object.objectType()))
            throw new BusinessException(ErrorCode.BAD_REQUEST);
    }

    public static void revision(Long old, String supplied) {
        if (old == null ? supplied != null : supplied == null || old != Validation.id(supplied))
            throw new BusinessException(ErrorCode.CONFLICT);
    }

    public NoteDTO dto(MetaObjectRow row, String column, String sourceComment) {
        var note = mapper.note(row.sourceId(), row.resourceKey(), column);
        return dto(
                column,
                sourceComment,
                note,
                column == null ? null : commentPolicies.current(row.sourceId()));
    }

    public Map<String, NoteDTO> columns(MetaObjectRow row, Map<String, String> rawComments) {
        var policy = commentPolicies.current(row.sourceId());
        Map<String, NoteRow> saved = new HashMap<>();
        mapper.columnNotes(row.sourceId(), row.resourceKey())
                .forEach(note -> saved.put(note.columnKey(), note));
        Map<String, NoteDTO> result = new LinkedHashMap<>();
        rawComments.forEach(
                (column, raw) -> result.put(column, dto(column, raw, saved.get(column), policy)));
        return result;
    }

    private NoteDTO dto(
            String column, String sourceComment, NoteRow note, CommentPolicyDTO policy) {
        var parsed =
                column == null
                        ? null
                        : fieldValues(
                                note == null ? null : note.commentMode(),
                                note == null ? null : note.commentOverride(),
                                note == null ? null : note.fieldPairSet(),
                                note == null ? null : note.fieldLabelOverride(),
                                note == null ? null : note.fieldRemarkOverride(),
                                sourceComment,
                                policy);
        var sourceValues =
                column == null
                        ? null
                        : CommentParser.parse(sourceComment, policy.parseType(), policy.rule());
        return new NoteDTO(
                column,
                note == null ? "INHERIT" : note.commentMode(),
                note != null && note.commentMode().equals("OVERRIDE")
                        ? effective(note, sourceComment)
                        : null,
                effective(note, sourceComment),
                note == null ? "" : text(note.description()),
                note == null ? null : note.updateFrequency(),
                note == null || note.businessUpdatedAt() == null
                        ? null
                        : ManagementValues.time(note.businessUpdatedAt()),
                note == null ? null : note.rowRevision().toString(),
                note == null ? null : ManagementValues.time(note.updatedAt()),
                parsed == null ? null : parsed.fieldLabel(),
                parsed == null ? null : parsed.fieldRemark(),
                sourceComment,
                parsed == null ? null : parsed.status(),
                sourceValues == null ? null : sourceValues.fieldLabel(),
                sourceValues == null ? null : sourceValues.fieldRemark(),
                column == null
                        ? note == null || !Boolean.FALSE.equals(note.visibleToUsers())
                        : null);
    }

    public ParsedComment fieldValues(NoteRow note, long source, String raw) {
        return fieldValues(
                note == null ? null : note.commentMode(),
                note == null ? null : note.commentOverride(),
                note == null ? null : note.fieldPairSet(),
                note == null ? null : note.fieldLabelOverride(),
                note == null ? null : note.fieldRemarkOverride(),
                raw,
                commentPolicies.current(source));
    }

    public static ParsedComment fieldValues(
            String mode,
            String override,
            Integer pair,
            String label,
            String remark,
            String raw,
            CommentPolicyDTO policy) {
        if ("OVERRIDE".equals(mode)) {
            if (Integer.valueOf(1).equals(pair))
                return new ParsedComment(text(label), text(remark), "MANUAL");
            var parsed = CommentParser.parse(override, policy.parseType(), policy.rule());
            return new ParsedComment(parsed.fieldLabel(), parsed.fieldRemark(), "LEGACY");
        }
        return CommentParser.parse(raw, policy.parseType(), policy.rule());
    }

    public String effective(NoteRow row, String sourceComment) {
        if (row == null || !row.commentMode().equals("OVERRIDE")) return sourceComment;
        if (row.columnKey() != null && Integer.valueOf(1).equals(row.fieldPairSet())) {
            String label = text(row.fieldLabelOverride());
            String remark = text(row.fieldRemarkOverride());
            return remark.isEmpty() ? label : label + "，" + remark;
        }
        return text(row.commentOverride());
    }

    private static String text(String value) {
        return value == null ? "" : value;
    }

    private LocalDateTime time(String value) {
        if (value == null) return null;
        try {
            return LocalDateTime.parse(
                    value,
                    DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss")
                            .withResolverStyle(ResolverStyle.STRICT));
        } catch (Exception ex) {
            throw new BusinessException(ErrorCode.BAD_REQUEST);
        }
    }

    private void validate(MetaObjectRow object, String column, NoteRequest r) {
        boolean pair = r.fieldLabel() != null || r.fieldRemark() != null;
        if (pair
                && (column == null
                        || r.fieldLabel() == null
                        || r.fieldRemark() == null
                        || !"OVERRIDE".equals(r.commentMode())
                        || r.commentOverride() != null
                        || r.fieldLabel().length() + r.fieldRemark().length() > 4000))
            throw new BusinessException(ErrorCode.BAD_REQUEST);
        if (r.commentMode() == null
                || !List.of("INHERIT", "OVERRIDE").contains(r.commentMode())
                || r.commentMode().equals("OVERRIDE") && r.commentOverride() == null && !pair
                || r.commentMode().equals("INHERIT") && r.commentOverride() != null
                || r.commentOverride() != null && r.commentOverride().length() > 4000
                || r.description() == null
                || r.description().length() > 64000
                || r.updateFrequency() != null && r.updateFrequency().length() > 128
                || column != null
                        && (r.updateFrequency() != null
                                || r.businessUpdatedAt() != null
                                || r.visibleToUsers() != null))
            throw new BusinessException(ErrorCode.BAD_REQUEST);
        String description = r.description();
        if (description.indexOf('<') >= 0
                || description.indexOf('>') >= 0
                || description.chars().anyMatch(c -> c < 32 && c != '\n' && c != '\r' && c != '\t'))
            throw new BusinessException(ErrorCode.INVALID_DESCRIPTION);
        var matcher = IMAGE.matcher(description);
        while (matcher.find()) {
            var attachment = mapper.attachment(Validation.id(matcher.group(1)));
            if (attachment == null
                    || !attachment.sourceId().equals(object.sourceId())
                    || !attachment.ownerResourceKey().equals(object.resourceKey()))
                throw new BusinessException(ErrorCode.INVALID_DESCRIPTION);
        }
        String remaining = matcher.replaceAll("");
        if (remaining.contains("![")
                || remaining.contains("](")
                || remaining.contains("attachment:"))
            throw new BusinessException(ErrorCode.INVALID_DESCRIPTION);
        time(r.businessUpdatedAt());
    }

    @Override
    public Map<String, Long> deletionCounts(long source) {
        return Map.of(
                "notes",
                mapper.noteCount(source),
                "attachments",
                mapper.attachmentCount(source),
                "categories",
                mapper.categoryCount(source),
                "assignments",
                mapper.assignmentCount(source),
                "rules",
                mapper.ruleCount(source));
    }

    @Override
    public void deleteInTransaction(long source) {
        mapper.deleteAttachments(source);
        mapper.deleteColumnNotes(source);
        mapper.deleteObjectNotes(source);
        mapper.deleteAssignments(source);
        mapper.deleteRules(source);
        mapper.deleteCategories(source);
    }
}
