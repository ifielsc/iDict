// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.common;

public record ApiResponse<T>(String code, T data) {
    public static <T> ApiResponse<T> success(T data) {
        return new ApiResponse<>("OK", data);
    }
}
