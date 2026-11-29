// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.contract.sample;

public record QueryRequest(
        String requestId,
        String sql,
        java.util.List<QueryParameter> parameters,
        Integer maxRows,
        Integer timeoutSeconds) {}
