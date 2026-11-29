// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.api.security;

import com.ifielsc.idict.common.BusinessException;
import com.ifielsc.idict.common.ErrorCode;
import com.ifielsc.idict.contract.auth.CurrentUser;
import com.ifielsc.idict.core.auth.AuthService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.util.Base64;

@Component
public final class Sessions {
    private static final String USER = "idict.user", VERSION = "idict.version", CSRF = "idict.csrf";
    private final AuthService auth;
    private final SecureRandom random = new SecureRandom();

    public Sessions(AuthService auth) {
        this.auth = auth;
    }

    public String token(HttpSession session) {
        synchronized (session) {
            String token = (String) session.getAttribute(CSRF);
            if (token == null) {
                byte[] bytes = new byte[32];
                random.nextBytes(bytes);
                token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
                session.setAttribute(CSRF, token);
            }
            return token;
        }
    }

    public CurrentUser current(HttpServletRequest request, boolean required) {
        HttpSession session = request.getSession(false);
        if (session != null
                && session.getAttribute(USER) instanceof Long id
                && session.getAttribute(VERSION) instanceof Long version) {
            try {
                return auth.requireUser(id, version);
            } catch (BusinessException ex) {
                session.invalidate();
                if (required) throw ex;
                return null;
            }
        }
        if (required) throw new BusinessException(ErrorCode.UNAUTHENTICATED);
        return null;
    }

    public void login(HttpServletRequest request, AuthService.Identity identity) {
        HttpSession old = request.getSession(false);
        if (old != null) old.invalidate();
        HttpSession session = request.getSession(true);
        session.setAttribute(USER, identity.id());
        session.setAttribute(VERSION, identity.authVersion());
        token(session);
    }

    public void checkCsrf(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        String supplied = request.getHeader("X-Idict-CSRF");
        if (session == null
                || supplied == null
                || !(session.getAttribute(CSRF) instanceof String expected)
                || !java.security.MessageDigest.isEqual(
                        expected.getBytes(java.nio.charset.StandardCharsets.UTF_8),
                        supplied.getBytes(java.nio.charset.StandardCharsets.UTF_8)))
            throw new BusinessException(ErrorCode.CSRF_INVALID);
    }

    public long actor(HttpServletRequest request) {
        return Long.parseLong(current(request, true).id());
    }
}
