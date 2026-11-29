// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.common;

import java.sql.SQLException;
import java.util.Collections;
import java.util.IdentityHashMap;

/** Never include exception messages: drivers may embed SQL, parameters or credentials in them. */
public final class SafeDiagnostics {
    private SafeDiagnostics() {}

    public static String describe(Throwable failure) {
        String state = "none", vendor = "none", location = "unknown";
        var seen = Collections.newSetFromMap(new IdentityHashMap<Throwable, Boolean>());
        Throwable current = failure;
        for (int depth = 0; current != null && depth < 12 && seen.add(current); depth++) {
            if (current instanceof SQLException sql) {
                state =
                        sql.getSQLState() != null && sql.getSQLState().matches("[A-Za-z0-9]{2,5}")
                                ? sql.getSQLState()
                                : "unknown";
                vendor = Integer.toString(sql.getErrorCode());
            }
            for (var frame : current.getStackTrace()) {
                if (frame.getClassName().startsWith("com.ifielsc.idict.")) {
                    location =
                            frame.getClassName()
                                    + "."
                                    + frame.getMethodName()
                                    + ":"
                                    + frame.getLineNumber();
                    break;
                }
            }
            current = current.getCause();
        }
        return "type="
                + failure.getClass().getSimpleName()
                + ",sqlState="
                + state
                + ",vendorCode="
                + vendor
                + ",location="
                + location;
    }
}
