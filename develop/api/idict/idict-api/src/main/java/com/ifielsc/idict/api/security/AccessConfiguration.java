// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.api.security;

import com.ifielsc.idict.common.BusinessException;
import com.ifielsc.idict.common.ErrorCode;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class AccessConfiguration implements WebMvcConfigurer {
    private final Sessions sessions;
    private final com.ifielsc.idict.core.audit.AuditService audit;
    private final com.ifielsc.idict.core.permission.PermissionService permissions;

    public AccessConfiguration(
            Sessions sessions,
            com.ifielsc.idict.core.permission.PermissionService permissions,
            com.ifielsc.idict.core.audit.AuditService audit) {
        this.audit = audit;
        this.sessions = sessions;
        this.permissions = permissions;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(
                        new HandlerInterceptor() {
                            @Override
                            public boolean preHandle(
                                    HttpServletRequest request,
                                    HttpServletResponse response,
                                    Object handler) {
                                if (!(handler instanceof HandlerMethod method)) return true;
                                Access access = method.getMethodAnnotation(Access.class);
                                if (access == null)
                                    access = method.getBeanType().getAnnotation(Access.class);
                                if (access == null)
                                    throw new BusinessException(ErrorCode.FORBIDDEN);
                                if (access.value() != Access.Level.PUBLIC) {
                                    var user = sessions.current(request, true);
                                    response.setHeader("Cache-Control", "no-store");
                                    response.setHeader("X-Idict-Policy", user.policyVersion());
                                    if (!access.action().isEmpty()) {
                                        Long sourceId = null;
                                        if (access.source()) {
                                            var variables =
                                                    (java.util.Map<?, ?>)
                                                            request.getAttribute(
                                                                    org.springframework.web.servlet
                                                                            .HandlerMapping
                                                                            .URI_TEMPLATE_VARIABLES_ATTRIBUTE);
                                            sourceId =
                                                    com.ifielsc.idict.common.Validation.id(
                                                            String.valueOf(variables.get("id")));
                                        }
                                        try {
                                            permissions.require(
                                                    Long.parseLong(user.id()),
                                                    access.action(),
                                                    sourceId);
                                        } catch (BusinessException denied) {
                                            if (denied.code() == ErrorCode.FORBIDDEN)
                                                audit.denied(
                                                        Long.parseLong(user.id()),
                                                        access.action(),
                                                        sourceId);
                                            throw denied;
                                        }
                                    }
                                    if (access.value() == Access.Level.ADMIN
                                            && !user.systemAdmin()) {
                                        audit.denied(
                                                Long.parseLong(user.id()), "SYSTEM_MANAGE", null);
                                        throw new BusinessException(ErrorCode.FORBIDDEN);
                                    }
                                }
                                if (!java.util.Set.of("GET", "HEAD", "OPTIONS")
                                        .contains(request.getMethod())) sessions.checkCsrf(request);
                                return true;
                            }
                        })
                .addPathPatterns("/api/**");
    }
}
