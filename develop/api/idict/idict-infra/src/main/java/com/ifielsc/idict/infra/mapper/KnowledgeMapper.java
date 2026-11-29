// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.infra.mapper;

import com.ifielsc.idict.infra.entity.AssignmentRow;
import com.ifielsc.idict.infra.entity.AttachmentRow;
import com.ifielsc.idict.infra.entity.CategoryRow;
import com.ifielsc.idict.infra.entity.NoteRow;
import com.ifielsc.idict.infra.entity.RuleRow;

import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface KnowledgeMapper {
    com.ifielsc.idict.infra.entity.CommentPolicyRow commentPolicy(long source);

    void insertCommentPolicy(com.ifielsc.idict.infra.entity.CommentPolicyRow row);

    int updateCommentPolicy(com.ifielsc.idict.infra.entity.CommentPolicyRow row);

    void deleteCommentPolicy(long source);

    List<NoteRow> legacyColumnNotes(long source);

    List<NoteRow> columnNotes(@Param("source") long source, @Param("key") String key);

    void migrateColumnPair(
            @Param("id") long id, @Param("label") String label, @Param("remark") String remark);

    NoteRow note(
            @Param("source") long source, @Param("key") String key, @Param("column") String column);

    Boolean visibleToUsers(@Param("source") long source, @Param("key") String key);

    void insertNote(NoteRow row);

    int updateNote(NoteRow row);

    List<CategoryRow> categories(long source);

    CategoryRow category(long id);

    void insertCategory(CategoryRow row);

    int updateCategory(CategoryRow row);

    void deleteCategory(long id);

    long categoryReferences(long id);

    AssignmentRow assignment(@Param("source") long source, @Param("key") String key);

    void insertAssignment(AssignmentRow row);

    void updateAssignment(AssignmentRow row);

    void deleteAssignment(@Param("source") long source, @Param("key") String key);

    List<RuleRow> rules(long source);

    RuleRow rule(long id);

    void insertRule(RuleRow row);

    int updateRule(RuleRow row);

    void deleteRule(long id);

    List<AttachmentRow> attachments(@Param("source") long source, @Param("key") String key);

    AttachmentRow attachment(long id);

    void insertAttachment(AttachmentRow row);

    void deleteAttachment(long id);

    void touch(long source);

    long noteCount(long source);

    long attachmentCount(long source);

    long categoryCount(long source);

    long assignmentCount(long source);

    long ruleCount(long source);

    void deleteObjectNotes(long source);

    void deleteColumnNotes(long source);

    void deleteAttachments(long source);

    void deleteCategories(long source);

    void deleteAssignments(long source);

    void deleteRules(long source);
}
