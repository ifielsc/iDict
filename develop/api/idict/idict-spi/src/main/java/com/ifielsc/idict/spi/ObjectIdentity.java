// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.spi;

public record ObjectIdentity(
        String catalog,
        String schema,
        String objectType,
        String objectName,
        String routineSignature) {}
