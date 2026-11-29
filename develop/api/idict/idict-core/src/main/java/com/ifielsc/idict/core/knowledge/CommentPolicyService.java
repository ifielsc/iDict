// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.knowledge;

import com.ifielsc.idict.common.BusinessException;
import com.ifielsc.idict.common.ErrorCode;
import com.ifielsc.idict.contract.knowledge.CommentPolicyDTO;
import com.ifielsc.idict.contract.knowledge.CommentPolicyRequest;
import com.ifielsc.idict.contract.knowledge.CommentPreviewRequest;
import com.ifielsc.idict.contract.knowledge.ParsedComment;
import com.ifielsc.idict.core.audit.AuditService;
import com.ifielsc.idict.core.permission.PermissionService;
import com.ifielsc.idict.core.source.SourceExtension;
import com.ifielsc.idict.core.source.SourceLocks;
import com.ifielsc.idict.core.support.ManagementTransactions;
import com.ifielsc.idict.infra.entity.CommentPolicyRow;
import com.ifielsc.idict.infra.mapper.KnowledgeMapper;
import com.ifielsc.idict.infra.mapper.SourceMapper;

import org.springframework.stereotype.Service;

import java.util.Map;

@Service
public class CommentPolicyService implements SourceExtension {
    private final KnowledgeMapper mapper;
    private final SourceMapper sources;
    private final PermissionService permissions;
    private final SourceLocks locks;
    private final ManagementTransactions transactions;
    private final AuditService audit;

    public CommentPolicyService(
            KnowledgeMapper mapper,
            SourceMapper sources,
            PermissionService permissions,
            SourceLocks locks,
            ManagementTransactions transactions,
            AuditService audit) {
        this.mapper = mapper;
        this.sources = sources;
        this.permissions = permissions;
        this.locks = locks;
        this.transactions = transactions;
        this.audit = audit;
    }

    public CommentPolicyDTO current(long source) {
        var row = mapper.commentPolicy(source);
        return row == null
                ? new CommentPolicyDTO(CommentParser.DEFAULT_TYPE, CommentParser.DEFAULT_RULE, null)
                : new CommentPolicyDTO(
                        row.parseType(),
                        row.ruleText() == null ? "" : row.ruleText(),
                        row.rowRevision().toString());
    }

    private void access(long actor, long source) {
        permissions.require(actor, "DATASOURCE_MANAGE", source);
        if (sources.find(source) == null) throw new BusinessException(ErrorCode.NOT_FOUND);
    }

    public CommentPolicyDTO get(long actor, long source) {
        access(actor, source);
        return current(source);
    }

    public ParsedComment parse(long source, String raw) {
        var policy = current(source);
        return CommentParser.parse(raw, policy.parseType(), policy.rule());
    }

    public ParsedComment preview(long actor, long source, CommentPreviewRequest request) {
        access(actor, source);
        if (request.comment() != null && request.comment().length() > 4000)
            throw new BusinessException(ErrorCode.BAD_REQUEST);
        return CommentParser.parse(request.comment(), request.parseType(), request.rule());
    }

    public void update(long actor, long source, CommentPolicyRequest request) {
        CommentParser.validate(request.parseType(), request.rule());
        locks.with(
                source,
                () ->
                        transactions.execute(
                                () -> {
                                    access(actor, source);
                                    var old = mapper.commentPolicy(source);
                                    NoteService.revision(
                                            old == null ? null : old.rowRevision(),
                                            request.revision());
                                    var policy = current(source);
                                    // Freeze existing legacy manual pairs before changing
                                    // inheritance policy.
                                    for (var note : mapper.legacyColumnNotes(source)) {
                                        var split =
                                                CommentParser.parse(
                                                        note.commentOverride(),
                                                        policy.parseType(),
                                                        policy.rule());
                                        mapper.migrateColumnPair(
                                                note.id(), split.fieldLabel(), split.fieldRemark());
                                    }
                                    var row =
                                            new CommentPolicyRow(
                                                    source,
                                                    request.parseType(),
                                                    request.rule(),
                                                    old == null ? 1L : old.rowRevision());
                                    if (old == null) mapper.insertCommentPolicy(row);
                                    else if (mapper.updateCommentPolicy(row) != 1)
                                        throw new BusinessException(ErrorCode.CONFLICT);
                                    mapper.touch(source);
                                    return null;
                                }));
        audit.record(actor, "COMMENT_POLICY_UPDATE", source);
    }

    @Override
    public Map<String, Long> deletionCounts(long source) {
        return Map.of("commentPolicies", mapper.commentPolicy(source) == null ? 0L : 1L);
    }

    @Override
    public void deleteInTransaction(long source) {
        mapper.deleteCommentPolicy(source);
    }
}
