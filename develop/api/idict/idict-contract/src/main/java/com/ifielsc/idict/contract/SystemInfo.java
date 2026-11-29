// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.contract;

public record SystemInfo(
        String version, String platformDatabase, String serverTime, boolean catalogAvailable) {}
