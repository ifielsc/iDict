// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.support;

import org.slf4j.MDC;

/**
 * Propagate only the generated request identifier, never a request or credential-bearing object.
 */
public final class TaskTrace {
    private TaskTrace() {}

    public static Runnable link(Runnable task) {
        String trace = MDC.get("traceId");
        return () -> {
            if (trace == null) {
                task.run();
                return;
            }
            try (var ignored = MDC.putCloseable("traceId", trace)) {
                task.run();
            }
        };
    }
}
