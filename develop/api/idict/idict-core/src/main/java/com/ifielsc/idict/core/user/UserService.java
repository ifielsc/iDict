// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.user;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.ifielsc.idict.common.BusinessException;
import com.ifielsc.idict.common.ErrorCode;
import com.ifielsc.idict.common.PageResult;
import com.ifielsc.idict.common.Validation;
import com.ifielsc.idict.contract.user.PasswordChangeRequest;
import com.ifielsc.idict.contract.user.PasswordSetRequest;
import com.ifielsc.idict.contract.user.UserDTO;
import com.ifielsc.idict.contract.user.UserProfileDTO;
import com.ifielsc.idict.contract.user.UserProfileRequest;
import com.ifielsc.idict.contract.user.UserRequest;
import com.ifielsc.idict.core.audit.AuditService;
import com.ifielsc.idict.core.support.IdAllocator;
import com.ifielsc.idict.core.support.ManagementTransactions;
import com.ifielsc.idict.core.support.ManagementValues;
import com.ifielsc.idict.infra.entity.RoleRow;
import com.ifielsc.idict.infra.entity.UserRow;
import com.ifielsc.idict.infra.mapper.RoleMapper;
import com.ifielsc.idict.infra.mapper.UserMapper;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;

@Service
public class UserService {
    private final UserMapper users;
    private final RoleMapper roles;
    private final IdAllocator ids;
    private final ManagementTransactions transactions;
    private final PasswordEncoder passwords;
    private final Clock clock;
    private final AuditService audit;
    private final Cache<Long, Integer> passwordFailures =
            Caffeine.newBuilder()
                    .maximumSize(10000)
                    .expireAfterWrite(Duration.ofMinutes(5))
                    .build();

    public UserService(
            UserMapper users,
            RoleMapper roles,
            IdAllocator ids,
            ManagementTransactions transactions,
            PasswordEncoder passwords,
            Clock clock,
            AuditService audit) {
        this.users = users;
        this.roles = roles;
        this.ids = ids;
        this.transactions = transactions;
        this.passwords = passwords;
        this.clock = clock;
        this.audit = audit;
    }

    public PageResult<UserDTO> queryPage(
            int page, int size, String keywords, Boolean enabled, String roleId) {
        int offset = ManagementValues.offset(page, size);
        String term = ManagementValues.term(keywords);
        Long role = roleId == null ? null : Validation.id(roleId);
        return new PageResult<>(
                users.selectPage(term, enabled, role, offset, size).stream()
                        .map(this::dto)
                        .toList(),
                users.count(term, enabled, role),
                page,
                size);
    }

    public UserDTO getDetail(long id) {
        return dto(require(id));
    }

    public long create(UserRequest request, long actor) {
        long id = transactions.execute(() -> insert(request));
        audit.record(actor, "USER_CREATE", id);
        return id;
    }

    private long insert(UserRequest request) {
        String login = Validation.login(request.loginName());
        Validation.password(request.password());
        if (request.locale() != null) Validation.locale(request.locale());
        validateRoles(request.roleIds());
        if (users.selectByLogin(login) != null) throw new BusinessException(ErrorCode.CONFLICT);
        var profile =
                profileValues(
                        request.displayName(),
                        request.department(),
                        request.phone(),
                        request.email(),
                        request.remark());
        long id = ids.next("user");
        LocalDateTime now = LocalDateTime.now(clock);
        users.insert(
                new UserRow(
                        id,
                        login,
                        passwords.encode(request.password()),
                        request.enabled(),
                        request.locale() == null ? "zh-CN" : request.locale(),
                        1L,
                        1L,
                        now,
                        now,
                        profile.displayName(),
                        profile.department(),
                        profile.phone(),
                        profile.email(),
                        profile.remark()));
        replaceRoles(id, request.roleIds());
        return id;
    }

    public void update(long id, UserRequest request, long actor) {
        transactions.execute(
                () -> {
                    UserRow old = require(id);
                    if (!old.loginName().equals(Validation.login(request.loginName())))
                        throw new BusinessException(ErrorCode.BAD_REQUEST);
                    if (request.locale() != null) Validation.locale(request.locale());
                    validateRoles(request.roleIds());
                    // Passwords are a separate command; ordinary profile saves cannot change them.
                    if (request.password() != null)
                        throw new BusinessException(ErrorCode.BAD_REQUEST);
                    var profile =
                            profileValues(
                                    request.displayName(),
                                    request.department(),
                                    request.phone(),
                                    request.email(),
                                    request.remark());
                    var previousRoles =
                            users.selectRoles(id).stream().map(r -> r.id().toString()).toList();
                    boolean accessChanged =
                            !Objects.equals(old.enabled(), request.enabled())
                                    || !new HashSet<>(previousRoles)
                                            .equals(new HashSet<>(request.roleIds()));
                    long expected = Validation.id(request.revision());
                    UserRow row =
                            new UserRow(
                                    id,
                                    old.loginName(),
                                    null,
                                    request.enabled(),
                                    request.locale() == null ? old.locale() : request.locale(),
                                    old.authVersion() + (accessChanged ? 1 : 0),
                                    expected,
                                    old.createdAt(),
                                    LocalDateTime.now(clock),
                                    profile.displayName(),
                                    profile.department(),
                                    profile.phone(),
                                    profile.email(),
                                    profile.remark());
                    if (users.update(row) != 1) throw new BusinessException(ErrorCode.CONFLICT);
                    replaceRoles(id, request.roleIds());
                    protectAdministrator();
                    return null;
                });
        audit.record(actor, "USER_UPDATE", id);
    }

    public void delete(long id, long actor) {
        deleteBatch(List.of(id), actor);
    }

    public void deleteBatch(List<Long> targets, long actor) {
        if (targets == null
                || targets.isEmpty()
                || targets.size() > 100
                || new HashSet<>(targets).size() != targets.size())
            throw new BusinessException(ErrorCode.BAD_REQUEST);
        var contexts = new LinkedHashMap<Long, AuditService.Context>();
        transactions.execute(
                () -> {
                    for (long id : targets) {
                        var row = require(id);
                        contexts.put(
                                id, new AuditService.Context("USER", null, null, row.loginName()));
                    }
                    for (long id : targets) {
                        users.deleteRoles(id);
                        users.delete(id);
                    }
                    protectAdministrator();
                    return null;
                });
        for (long id : targets)
            audit.record(actor, "USER_DELETE", id, "OK", null, contexts.get(id));
    }

    public void updateLocale(long id, String locale) {
        transactions.execute(
                () -> {
                    require(id);
                    users.updateLocale(id, Validation.locale(locale), LocalDateTime.now(clock));
                    return null;
                });
    }

    public UserProfileDTO profile(long id) {
        var row = require(id);
        return new UserProfileDTO(
                row.id().toString(),
                row.loginName(),
                row.displayName(),
                row.department(),
                row.phone(),
                row.email(),
                row.locale(),
                row.rowRevision().toString());
    }

    public void updateProfile(long id, UserProfileRequest request) {
        var profile =
                profileValues(request.displayName(), null, request.phone(), request.email(), null);
        if (request.locale() != null) Validation.locale(request.locale());
        transactions.execute(
                () -> {
                    var old = require(id);
                    var row =
                            new UserRow(
                                    id,
                                    old.loginName(),
                                    null,
                                    old.enabled(),
                                    request.locale() == null ? old.locale() : request.locale(),
                                    old.authVersion(),
                                    Validation.id(request.revision()),
                                    old.createdAt(),
                                    LocalDateTime.now(clock),
                                    profile.displayName(),
                                    old.department(),
                                    profile.phone(),
                                    profile.email(),
                                    old.remark());
                    if (users.updateProfile(row) != 1)
                        throw new BusinessException(ErrorCode.CONFLICT);
                    return null;
                });
        audit.record(id, "USER_PROFILE_UPDATE", id);
    }

    public void setPassword(long id, PasswordSetRequest request, long actor) {
        if (id == actor) throw new BusinessException(ErrorCode.BAD_REQUEST);
        validatePassword(request.newPassword(), request.confirmation());
        transactions.execute(
                () -> {
                    require(id);
                    if (users.updatePassword(
                                    id,
                                    passwords.encode(request.newPassword()),
                                    Validation.id(request.revision()),
                                    LocalDateTime.now(clock))
                            != 1) throw new BusinessException(ErrorCode.CONFLICT);
                    return null;
                });
        audit.record(actor, "USER_PASSWORD_SET", id);
    }

    public void changePassword(long id, PasswordChangeRequest request) {
        validatePassword(request.newPassword(), request.confirmation());
        Integer failures = passwordFailures.getIfPresent(id);
        if (failures != null && failures >= 10)
            throw new BusinessException(ErrorCode.PASSWORD_CHANGE_THROTTLED);
        transactions.execute(
                () -> {
                    var old = users.selectCredentials(id);
                    if (old == null || !old.enabled())
                        throw new BusinessException(ErrorCode.UNAUTHENTICATED);
                    if (request.currentPassword() == null
                            || request.currentPassword()
                                            .getBytes(java.nio.charset.StandardCharsets.UTF_8)
                                            .length
                                    > 72
                            || !passwords.matches(request.currentPassword(), old.passwordHash())) {
                        passwordFailures.asMap().merge(id, 1, Integer::sum);
                        throw new BusinessException(ErrorCode.CURRENT_PASSWORD_INCORRECT);
                    }
                    if (passwords.matches(request.newPassword(), old.passwordHash()))
                        throw new BusinessException(ErrorCode.PASSWORD_UNCHANGED);
                    if (users.updatePassword(
                                    id,
                                    passwords.encode(request.newPassword()),
                                    old.rowRevision(),
                                    LocalDateTime.now(clock))
                            != 1) throw new BusinessException(ErrorCode.CONFLICT);
                    return null;
                });
        passwordFailures.invalidate(id);
        audit.record(id, "USER_PASSWORD_CHANGE", id);
    }

    private void validatePassword(String password, String confirmation) {
        Validation.password(password);
        if (!password.equals(confirmation))
            throw new BusinessException(ErrorCode.PASSWORD_MISMATCH);
    }

    private record ProfileValues(
            String displayName, String department, String phone, String email, String remark) {}

    private ProfileValues profileValues(
            String displayName, String department, String phone, String email, String remark) {
        String address = optional(email, 254, false);
        if (address != null && !address.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$"))
            throw new BusinessException(ErrorCode.INVALID_PROFILE);
        return new ProfileValues(
                optional(displayName, 128, false),
                optional(department, 128, false),
                optional(phone, 32, false),
                address,
                optional(remark, 1000, true));
    }

    private String optional(String value, int maximum, boolean multiline) {
        if (value == null || value.isBlank()) return null;
        String text = value.strip();
        if (text.length() > maximum
                || text.codePoints()
                        .anyMatch(
                                c ->
                                        Character.isISOControl(c)
                                                && !(multiline && (c == 10 || c == 13 || c == 9))))
            throw new BusinessException(ErrorCode.INVALID_PROFILE);
        return text;
    }

    public void bootstrap(boolean enabled, String login, String password) {
        transactions.execute(
                () -> {
                    if (users.count(null, null, null) > 0) return null;
                    if (!enabled)
                        throw new IllegalStateException(
                                "No administrator exists. Run the initialization tool first.");
                    insert(new UserRequest(login, password, true, "zh-CN", List.of("1"), null));
                    return null;
                });
    }

    private void protectAdministrator() {
        if (users.countAdministrators() == 0) throw new BusinessException(ErrorCode.LAST_ADMIN);
    }

    private UserRow require(long id) {
        UserRow row = users.selectById(id);
        if (row == null) throw new BusinessException(ErrorCode.NOT_FOUND);
        return row;
    }

    private void validateRoles(List<String> roleIds) {
        if (roleIds == null
                || roleIds.size() > 50
                || new HashSet<>(roleIds).size() != roleIds.size())
            throw new BusinessException(ErrorCode.BAD_REQUEST);
        for (String id : roleIds) {
            RoleRow role = roles.selectById(Validation.id(id));
            if (role == null || !role.enabled()) throw new BusinessException(ErrorCode.BAD_REQUEST);
        }
    }

    private void replaceRoles(long id, List<String> roleIds) {
        users.deleteRoles(id);
        for (String role : roleIds) users.insertRole(id, Validation.id(role));
    }

    private UserDTO dto(UserRow row) {
        return new UserDTO(
                row.id().toString(),
                row.loginName(),
                row.enabled(),
                row.locale(),
                users.selectRoles(row.id()).stream().map(r -> r.id().toString()).toList(),
                row.rowRevision().toString(),
                ManagementValues.time(row.createdAt()),
                ManagementValues.time(row.updatedAt()),
                row.displayName(),
                row.department(),
                row.phone(),
                row.email(),
                row.remark());
    }
}
