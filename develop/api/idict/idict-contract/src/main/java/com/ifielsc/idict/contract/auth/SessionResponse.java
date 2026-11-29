// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.contract.auth;

public record SessionResponse(String csrfToken, CurrentUser user) {}
