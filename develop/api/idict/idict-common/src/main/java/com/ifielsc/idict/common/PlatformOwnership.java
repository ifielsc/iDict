// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.common;

/** Fails closed after this process loses exclusive ownership of its platform database. */
public interface PlatformOwnership {
    void check();
}
