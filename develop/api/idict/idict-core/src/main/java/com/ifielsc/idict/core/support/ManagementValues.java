// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.support;

import com.ifielsc.idict.common.BusinessException;
import com.ifielsc.idict.common.ErrorCode;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public final class ManagementValues {
    private ManagementValues() {}

    public static String time(LocalDateTime value) {
        return value.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
    }

    public static String term(String value) {
        if (value == null || value.isBlank()) return null;
        if (value.length() > 128) throw new BusinessException(ErrorCode.BAD_REQUEST);
        return "%"
                + value.trim()
                        .toLowerCase(Locale.ROOT)
                        .replace("!", "!!")
                        .replace("%", "!%")
                        .replace("_", "!_")
                + "%";
    }

    public static int offset(int page, int size) {
        if (page < 1 || page > 1000000 || size < 1 || size > 100)
            throw new BusinessException(ErrorCode.BAD_REQUEST);
        return (page - 1) * size;
    }
}
