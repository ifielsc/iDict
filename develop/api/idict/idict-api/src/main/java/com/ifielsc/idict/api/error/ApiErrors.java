// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.api.error;

import com.ifielsc.idict.common.BusinessException;
import com.ifielsc.idict.common.ErrorCode;
import com.ifielsc.idict.common.SafeDiagnostics;

import jakarta.servlet.http.HttpServletRequest;

import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Locale;
import java.util.Map;
import java.util.ResourceBundle;

@RestControllerAdvice
public class ApiErrors {
    public record ErrorBody(
            String code,
            String messageKey,
            Map<String, Object> messageArgs,
            String displayMessage,
            String traceId) {}

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ErrorBody> business(BusinessException ex, HttpServletRequest request) {
        return response(ex.code(), request);
    }

    @ExceptionHandler({
        org.springframework.web.bind.MethodArgumentNotValidException.class,
        org.springframework.http.converter.HttpMessageNotReadableException.class,
        org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class,
        org.springframework.web.bind.MissingServletRequestParameterException.class,
        org.springframework.web.multipart.MaxUploadSizeExceededException.class,
        org.springframework.web.multipart.support.MissingServletRequestPartException.class
    })
    public ResponseEntity<ErrorBody> invalid(Exception ex, HttpServletRequest request) {
        return response(ErrorCode.BAD_REQUEST, request);
    }

    @ExceptionHandler(org.springframework.dao.DataIntegrityViolationException.class)
    public ResponseEntity<ErrorBody> conflict(Exception ex, HttpServletRequest request) {
        return response(ErrorCode.CONFLICT, request);
    }

    @ExceptionHandler(org.springframework.web.servlet.resource.NoResourceFoundException.class)
    public ResponseEntity<ErrorBody> missing(Exception ex, HttpServletRequest request) {
        return response(ErrorCode.NOT_FOUND, request);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorBody> unexpected(Exception ex, HttpServletRequest request) {
        LoggerFactory.getLogger(ApiErrors.class)
                .error(
                        "Request failed traceId={} failure={}",
                        request.getAttribute("traceId"),
                        SafeDiagnostics.describe(ex));
        return response(ErrorCode.INTERNAL_ERROR, request);
    }

    private ResponseEntity<ErrorBody> response(ErrorCode code, HttpServletRequest request) {
        Locale locale = Locale.SIMPLIFIED_CHINESE;
        String language = request.getHeader("Accept-Language");
        if (language != null) {
            try {
                for (Locale.LanguageRange range : Locale.LanguageRange.parse(language)) {
                    if (range.getWeight() == 0) continue;
                    if (range.getRange().startsWith("en")) {
                        locale = Locale.ENGLISH;
                        break;
                    }
                    if (range.getRange().startsWith("zh")) break;
                }
            } catch (IllegalArgumentException ignored) {
                /* Unsupported preferences fall back to Chinese. */
            }
        }
        String key = "error." + code.name();
        String message =
                ResourceBundle.getBundle(
                                "messages",
                                locale,
                                ResourceBundle.Control.getNoFallbackControl(
                                        ResourceBundle.Control.FORMAT_PROPERTIES))
                        .getString(key);
        return ResponseEntity.status(code.status())
                .body(
                        new ErrorBody(
                                code.name(),
                                key,
                                Map.of(),
                                message,
                                String.valueOf(request.getAttribute("traceId"))));
    }
}
