// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.auth;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.ifielsc.idict.common.BusinessException;
import com.ifielsc.idict.common.ErrorCode;
import com.ifielsc.idict.common.Validation;
import com.ifielsc.idict.contract.auth.CurrentUser;
import com.ifielsc.idict.core.audit.AuditService;
import com.ifielsc.idict.infra.entity.RoleRow;
import com.ifielsc.idict.infra.entity.UserRow;
import com.ifielsc.idict.infra.mapper.UserMapper;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

@Service
public class AuthService {
    public record Identity(long id, long authVersion, CurrentUser profile) {}

    private final AuditService audit;
    private final Cache<String, Boolean> auditedFailures =
            Caffeine.newBuilder()
                    .maximumSize(10000)
                    .expireAfterWrite(Duration.ofMinutes(5))
                    .build();
    private long auditWindow = System.nanoTime();
    private int failureAudits;
    private final UserMapper users;
    private final com.ifielsc.idict.core.permission.PermissionService permissions;
    private final PasswordEncoder passwords;
    private final String dummyHash;
    private final Cache<String, Integer> failures =
            Caffeine.newBuilder()
                    .maximumSize(10000)
                    .expireAfterWrite(Duration.ofMinutes(5))
                    .build();

    public AuthService(
            UserMapper users,
            PasswordEncoder passwords,
            com.ifielsc.idict.core.permission.PermissionService permissions,
            AuditService audit) {
        this.audit = audit;
        this.users = users;
        this.permissions = permissions;
        this.passwords = passwords;
        this.dummyHash = passwords.encode(UUID.randomUUID().toString());
    }

    public Identity login(String loginName, String password, String address) {
        String login = Validation.login(loginName);
        String actorKey = "account:" + login;
        String ipKey = "ip:" + address;
        Integer actorFailures = failures.getIfPresent(actorKey);
        Integer ipFailures = failures.getIfPresent(ipKey);
        if (actorFailures != null && actorFailures >= 10
                || ipFailures != null && ipFailures >= 40) {
            failedAudit("LOGIN_THROTTLED", login, address);
            throw new BusinessException(ErrorCode.LOGIN_THROTTLED);
        }
        UserRow user = users.selectByLogin(login);
        boolean matches =
                passwords.matches(password, user == null ? dummyHash : user.passwordHash());
        if (user == null || !user.enabled() || !matches) {
            failures.asMap().merge(actorKey, 1, Integer::sum);
            failures.asMap().merge(ipKey, 1, Integer::sum);
            failedAudit("LOGIN_FAILURE", login, address);
            throw new BusinessException(ErrorCode.INVALID_CREDENTIALS);
        }
        failures.invalidate(actorKey);
        var identity = new Identity(user.id(), user.authVersion(), profile(user));
        audit.record(user.id(), "LOGIN_SUCCESS", user.id());
        return identity;
    }

    private void failedAudit(String action, String login, String address) {
        if (!allowFailureAudit(action + ":" + address)) return;
        // The attempted login is a target label, never an authenticated actor identity.
        audit.record(
                null,
                action,
                null,
                action.equals("LOGIN_THROTTLED") ? "LOGIN_THROTTLED" : "INVALID_CREDENTIALS",
                null,
                new AuditService.Context("AUTH", null, null, login));
    }

    private synchronized boolean allowFailureAudit(String key) {
        long now = System.nanoTime();
        if (now - auditWindow >= Duration.ofMinutes(1).toNanos()) {
            auditWindow = now;
            failureAudits = 0;
        }
        if (failureAudits >= 60 || auditedFailures.asMap().putIfAbsent(key, true) != null)
            return false;
        failureAudits++;
        return true;
    }

    public void logout(long actor) {
        audit.record(actor, "LOGOUT", actor);
    }

    public CurrentUser requireUser(long id, long version) {
        UserRow user = users.selectById(id);
        if (user == null || !user.enabled() || user.authVersion() != version)
            throw new BusinessException(ErrorCode.UNAUTHENTICATED);
        return profile(user);
    }

    private CurrentUser profile(UserRow user) {
        List<RoleRow> roles =
                users.selectRoles(user.id()).stream().filter(RoleRow::enabled).toList();
        return new CurrentUser(
                user.id().toString(),
                user.loginName(),
                user.displayName(),
                user.locale(),
                roles.stream().anyMatch(RoleRow::systemAdmin),
                roles.stream().map(RoleRow::code).toList(),
                permissions.version(user.id()),
                permissions.globalActions(user.id()),
                permissions.managementActions(user.id()));
    }
}
