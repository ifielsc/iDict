// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.api.auth;

import com.ifielsc.idict.api.security.Access;
import com.ifielsc.idict.api.security.Sessions;
import com.ifielsc.idict.common.ApiResponse;
import com.ifielsc.idict.contract.auth.CurrentUser;
import com.ifielsc.idict.contract.auth.LoginRequest;
import com.ifielsc.idict.contract.auth.PreferenceRequest;
import com.ifielsc.idict.contract.auth.SessionResponse;
import com.ifielsc.idict.contract.user.PasswordChangeRequest;
import com.ifielsc.idict.contract.user.UserProfileDTO;
import com.ifielsc.idict.contract.user.UserProfileRequest;
import com.ifielsc.idict.core.auth.AuthService;
import com.ifielsc.idict.core.user.UserService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@Access(Access.Level.AUTHENTICATED)
public class AuthController {
    private final Sessions sessions;
    private final AuthService auth;
    private final UserService users;

    public AuthController(Sessions sessions, AuthService auth, UserService users) {
        this.sessions = sessions;
        this.auth = auth;
        this.users = users;
    }

    @GetMapping("/session")
    @Access(Access.Level.PUBLIC)
    public ApiResponse<SessionResponse> session(HttpServletRequest request) {
        CurrentUser user = sessions.current(request, false);
        return ApiResponse.success(
                new SessionResponse(sessions.token(request.getSession(true)), user));
    }

    @PostMapping("/login")
    @Access(Access.Level.PUBLIC)
    public ApiResponse<SessionResponse> login(
            @Valid @RequestBody LoginRequest body, HttpServletRequest request) {
        var identity = auth.login(body.loginName(), body.password(), request.getRemoteAddr());
        sessions.login(request, identity);
        return ApiResponse.success(
                new SessionResponse(sessions.token(request.getSession(false)), identity.profile()));
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout(HttpServletRequest request) {
        long actor = sessions.actor(request);
        request.getSession(false).invalidate();
        auth.logout(actor);
        return ApiResponse.success(null);
    }

    @GetMapping("/me")
    public ApiResponse<CurrentUser> me(HttpServletRequest request) {
        return ApiResponse.success(sessions.current(request, true));
    }

    @GetMapping("/profile")
    public ApiResponse<UserProfileDTO> profile(HttpServletRequest request) {
        return ApiResponse.success(users.profile(sessions.actor(request)));
    }

    @PutMapping("/profile")
    public ApiResponse<Void> updateProfile(
            @Valid @RequestBody UserProfileRequest body, HttpServletRequest request) {
        users.updateProfile(sessions.actor(request), body);
        return ApiResponse.success(null);
    }

    @PostMapping("/change-password")
    public ApiResponse<Void> changePassword(
            @Valid @RequestBody PasswordChangeRequest body, HttpServletRequest request) {
        users.changePassword(sessions.actor(request), body);
        request.getSession(false).invalidate();
        return ApiResponse.success(null);
    }

    @PutMapping("/preferences")
    public ApiResponse<Void> preferences(
            @Valid @RequestBody PreferenceRequest body, HttpServletRequest request) {
        users.updateLocale(sessions.actor(request), body.locale());
        return ApiResponse.success(null);
    }
}
