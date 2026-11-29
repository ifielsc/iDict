// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.common;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

public final class Validation {
    private Validation() {}

    public static String login(String value) {
        if (value == null || !value.matches("[a-zA-Z0-9][a-zA-Z0-9_.-]{2,63}"))
            throw new BusinessException(ErrorCode.BAD_REQUEST);
        return value.toLowerCase(Locale.ROOT);
    }

    public static void password(String value) {
        if (value == null
                || value.length() < 12
                || value.getBytes(StandardCharsets.UTF_8).length > 72)
            throw new BusinessException(ErrorCode.INVALID_PASSWORD);
    }

    public static String locale(String value) {
        if (!"zh-CN".equals(value) && !"en".equals(value))
            throw new BusinessException(ErrorCode.BAD_REQUEST);
        return value;
    }

    public static long id(String value) {
        if (value == null || !value.matches("[1-9][0-9]{0,18}"))
            throw new BusinessException(ErrorCode.BAD_REQUEST);
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            throw new BusinessException(ErrorCode.BAD_REQUEST);
        }
    }
}
