// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.catalog;

import com.ifielsc.idict.contract.knowledge.CommentPolicyDTO;
import com.ifielsc.idict.core.knowledge.CommentPolicyService;
import com.ifielsc.idict.core.knowledge.NoteService;
import com.ifielsc.idict.infra.entity.AssignmentRow;
import com.ifielsc.idict.infra.entity.MetaObjectRow;
import com.ifielsc.idict.infra.entity.NoteRow;
import com.ifielsc.idict.infra.mapper.CatalogBatchMapper;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/** Request-local batches: callers must first obtain the authorized candidate set. */
@Component
public class CatalogBatch {
    // Below Oracle's 1,000-expression IN limit and SQLite's minimum parameter budget.
    private static final int CHUNK = 500;
    private final CatalogBatchMapper mapper;
    private final CommentPolicyService policies;
    private final NoteService notes;

    public CatalogBatch(
            CatalogBatchMapper mapper, CommentPolicyService policies, NoteService notes) {
        this.mapper = mapper;
        this.policies = policies;
        this.notes = notes;
    }

    public record Key(long source, String resource) {
        public static Key of(MetaObjectRow row) {
            return new Key(row.sourceId(), row.resourceKey());
        }
    }

    private <T> List<T> read(List<MetaObjectRow> rows, Function<List<Long>, List<T>> load) {
        var result = new ArrayList<T>();
        for (int i = 0; i < rows.size(); i += CHUNK)
            result.addAll(
                    load.apply(
                            rows.subList(i, Math.min(i + CHUNK, rows.size())).stream()
                                    .map(MetaObjectRow::id)
                                    .toList()));
        return result;
    }

    public Map<Key, NoteRow> objectNotes(List<MetaObjectRow> rows) {
        return objectNotes(rows, true);
    }

    private Map<Key, NoteRow> objectNotes(List<MetaObjectRow> rows, boolean descriptions) {
        Map<Key, NoteRow> result = new HashMap<>();
        for (var note : read(rows, ids -> mapper.objectNotes(ids, descriptions)))
            result.put(new Key(note.sourceId(), note.resourceKey()), note);
        return result;
    }

    public Map<Key, AssignmentRow> assignments(List<MetaObjectRow> rows) {
        Map<Key, AssignmentRow> result = new HashMap<>();
        for (var assignment : read(rows, mapper::assignments))
            result.put(new Key(assignment.sourceId(), assignment.resourceKey()), assignment);
        return result;
    }

    public List<MetaObjectRow> matches(List<MetaObjectRow> rows, String keywords, String target) {
        if (keywords == null || keywords.isBlank() || rows.isEmpty()) return rows;
        String term = keywords.trim().toLowerCase(Locale.ROOT);
        var matched = new HashSet<Long>();
        if (!"FIELD".equals(target)) {
            var objectNotes = objectNotes(rows, false);
            for (var row : rows)
                if (contains(row.objectName(), term)
                        || contains(
                                notes.effective(objectNotes.get(Key.of(row)), row.sourceComment()),
                                term)) matched.add(row.id());
        }
        if (!"OBJECT".equals(target)) {
            Map<Long, MetaObjectRow> remaining = new LinkedHashMap<>();
            rows.stream()
                    .filter(row -> !matched.contains(row.id()))
                    .forEach(row -> remaining.put(row.id(), row));
            Map<Long, CommentPolicyDTO> policy = new HashMap<>();
            for (var row : remaining.values())
                policy.computeIfAbsent(row.sourceId(), policies::current);
            var pending = List.copyOf(remaining.values());
            for (int i = 0; i < pending.size(); i += CHUNK) {
                var ids =
                        pending.subList(i, Math.min(i + CHUNK, pending.size())).stream()
                                .map(MetaObjectRow::id)
                                .toList();
                for (var field : mapper.searchFields(ids)) {
                    if (matched.contains(field.objectId())) continue;
                    var parsed =
                            NoteService.fieldValues(
                                    field.commentMode(),
                                    field.commentOverride(),
                                    field.fieldPairSet(),
                                    field.fieldLabelOverride(),
                                    field.fieldRemarkOverride(),
                                    field.sourceComment(),
                                    policy.get(remaining.get(field.objectId()).sourceId()));
                    if (contains(field.name(), term)
                            || contains(parsed.fieldLabel(), term)
                            || contains(parsed.fieldRemark(), term)) matched.add(field.objectId());
                }
            }
        }
        return rows.stream().filter(row -> matched.contains(row.id())).toList();
    }

    private boolean contains(String value, String term) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(term);
    }
}
