// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.permission;

import com.ifielsc.idict.common.BusinessException;
import com.ifielsc.idict.common.ErrorCode;
import com.ifielsc.idict.contract.permission.GrantDTO;
import com.ifielsc.idict.contract.permission.PermissionPreview;
import com.ifielsc.idict.core.catalog.MetadataCodec;
import com.ifielsc.idict.infra.entity.GrantRow;
import com.ifielsc.idict.infra.entity.MetaObjectRow;
import com.ifielsc.idict.infra.mapper.GrantMapper;
import com.ifielsc.idict.infra.mapper.KnowledgeMapper;
import com.ifielsc.idict.infra.mapper.MetadataMapper;
import com.ifielsc.idict.infra.mapper.UserMapper;

import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** No permission cache: every decision observes enabled users, roles and current grants. */
@Service
public class PermissionService {
    public static final Set<String> OBJECT_ACTIONS =
            Set.of(
                    "RESOURCE_READ",
                    "SAMPLE_READ",
                    "QUERY_EXECUTE",
                    "DOCUMENT_EXPORT",
                    "DDL_EXPORT");
    public static final Set<String> MANAGEMENT_ACTIONS =
            Set.of(
                    "SYSTEM_MANAGE",
                    "ANNOTATION_EDIT",
                    "CATEGORY_MANAGE",
                    "DATASOURCE_MANAGE",
                    "SYNC_EXECUTE",
                    "RULE_MANAGE",
                    "USER_MANAGE",
                    "AUDIT_READ");

    /** Only these five resource actions can be delegated to ordinary roles. */
    public static final Map<String, Set<String>> SCOPES =
            Map.of(
                    "RESOURCE_READ", Set.of("DATASOURCE", "SCHEMA", "OBJECT"),
                    "SAMPLE_READ", Set.of("DATASOURCE", "SCHEMA", "OBJECT"),
                    "QUERY_EXECUTE", Set.of("DATASOURCE", "SCHEMA", "OBJECT"),
                    "DOCUMENT_EXPORT", Set.of("DATASOURCE", "SCHEMA", "OBJECT"),
                    "DDL_EXPORT", Set.of("DATASOURCE", "SCHEMA", "OBJECT"));

    private final GrantMapper grants;
    private final UserMapper users;
    private final MetadataMapper metadata;
    private final MetadataCodec codec;
    private final KnowledgeMapper knowledge;

    public PermissionService(
            GrantMapper grants,
            UserMapper users,
            MetadataMapper metadata,
            MetadataCodec codec,
            KnowledgeMapper knowledge) {
        this.grants = grants;
        this.users = users;
        this.metadata = metadata;
        this.codec = codec;
        this.knowledge = knowledge;
    }

    public record Target(Long sourceId, String schemaKey, String resourceKey) {}

    public Target target(MetaObjectRow row) {
        return new Target(
                row.sourceId(), schemaKey(row.catalogName(), row.schemaName()), row.resourceKey());
    }

    public String schemaKey(String catalog, String schema) {
        return codec.hash(codec.write(Arrays.asList(catalog, schema)));
    }

    public boolean admin(long actor) {
        var user = users.selectById(actor);
        return user != null
                && user.enabled()
                && users.selectRoles(actor).stream().anyMatch(r -> r.enabled() && r.systemAdmin());
    }

    public PermissionPreview preview(long actor, String action, Target target) {
        if (!SCOPES.containsKey(action) && !MANAGEMENT_ACTIONS.contains(action))
            throw new BusinessException(ErrorCode.BAD_REQUEST);
        var user = users.selectById(actor);
        if (user == null || !user.enabled())
            return new PermissionPreview(false, "USER_DISABLED", List.of(), List.of());
        if (admin(actor)) return new PermissionPreview(true, "SYSTEM_ADMIN", List.of(), List.of());
        if (MANAGEMENT_ACTIONS.contains(action))
            return new PermissionPreview(false, "SYSTEM_ADMIN_REQUIRED", List.of(), List.of());
        if (OBJECT_ACTIONS.contains(action)
                && target.sourceId() != null
                && target.resourceKey() != null
                && !visibleToUsers(target.sourceId(), target.resourceKey()))
            return new PermissionPreview(false, "OBJECT_HIDDEN", List.of(), List.of());
        List<GrantRow> rows = grants.forUser(actor);
        List<GrantRow> matches = matching(rows, action, target);
        List<GrantRow> reads =
                OBJECT_ACTIONS.contains(action) && !action.equals("RESOURCE_READ")
                        ? matching(rows, "RESOURCE_READ", target)
                        : List.of();
        boolean readRequired = OBJECT_ACTIONS.contains(action) && !action.equals("RESOURCE_READ");
        boolean allowed = allows(matches) && (!readRequired || allows(reads));
        String reason =
                matches.stream().anyMatch(g -> g.effect().equals("DENY"))
                        ? "EXPLICIT_DENY"
                        : !allows(matches)
                                ? "NO_ALLOW"
                                : readRequired && !allows(reads)
                                        ? "RESOURCE_READ_REQUIRED"
                                        : "ALLOW";
        return new PermissionPreview(
                allowed,
                reason,
                matches.stream().map(PermissionService::dto).toList(),
                reads.stream().map(PermissionService::dto).toList());
    }

    public boolean visibleToUsers(long source, String key) {
        return !Boolean.FALSE.equals(knowledge.visibleToUsers(source, key));
    }

    private List<GrantRow> matching(List<GrantRow> rows, String action, Target t) {
        return rows.stream()
                .filter(
                        g ->
                                g.action().equals(action)
                                        && (g.scopeType().equals("GLOBAL")
                                                || Objects.equals(g.sourceId(), t.sourceId())
                                                        && g.sourceId() != null
                                                        && (g.scopeType().equals("DATASOURCE")
                                                                || g.scopeType().equals("SCHEMA")
                                                                        && Objects.equals(
                                                                                g.schemaKey(),
                                                                                t.schemaKey())
                                                                || g.scopeType().equals("OBJECT")
                                                                        && Objects.equals(
                                                                                g.resourceKey(),
                                                                                t.resourceKey()))))
                .toList();
    }

    private boolean allows(List<GrantRow> rows) {
        return rows.stream().noneMatch(g -> g.effect().equals("DENY"))
                && rows.stream().anyMatch(g -> g.effect().equals("ALLOW"));
    }

    public boolean allowed(long actor, String action, Target target) {
        return preview(actor, action, target).allowed();
    }

    public void require(long actor, String action, Long sourceId) {
        if (!allowed(actor, action, new Target(sourceId, null, null)))
            throw new BusinessException(ErrorCode.FORBIDDEN);
    }

    public MetaObjectRow object(long actor, long id, String action) {
        MetaObjectRow row = metadata.find(id);
        if (row == null || !allowed(actor, action, target(row)))
            throw new BusinessException(ErrorCode.NOT_FOUND);
        return row;
    }

    public static GrantDTO dto(GrantRow g) {
        return new GrantDTO(
                g.id().toString(),
                g.roleId().toString(),
                g.action(),
                g.effect(),
                g.scopeType(),
                g.sourceId() == null ? null : g.sourceId().toString(),
                g.schemaKey(),
                g.resourceKey(),
                g.rowRevision().toString());
    }

    public List<String> managementActions(long actor) {
        return admin(actor) ? List.of("SYSTEM_MANAGE") : List.of();
    }

    public String version(long actor) {
        var user = users.selectById(actor);
        return codec.hash(
                codec.write(
                        Arrays.asList(
                                user == null ? null : user.authVersion(),
                                users.selectRoles(actor).stream()
                                        .map(r -> List.of(r.id(), r.rowRevision(), r.enabled()))
                                        .toList())));
    }

    public List<String> globalActions(long actor) {
        return managementActions(actor);
    }
}
