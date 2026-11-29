// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.source;

import com.ifielsc.idict.common.BusinessException;
import com.ifielsc.idict.common.ErrorCode;

import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * A bounded-by-active-work set; no retained lock per deleted source and no thread-affine unlock.
 */
@Component
public final class SourceLocks {
    private static final class State {
        boolean task;
        boolean deletion;
        int readers;
    }

    private final Map<Long, State> active = new HashMap<>();

    public synchronized AutoCloseable acquire(long id) {
        var state = active.computeIfAbsent(id, k -> new State());
        if (state.task || state.deletion) throw new BusinessException(ErrorCode.SOURCE_BUSY);
        state.task = true;
        return () -> {
            synchronized (this) {
                state.task = false;
                clear(id, state);
            }
        };
    }

    public synchronized AutoCloseable acquireQuery(long id) {
        var state = active.computeIfAbsent(id, k -> new State());
        if (state.deletion) throw new BusinessException(ErrorCode.SOURCE_BUSY);
        state.readers++;
        return () -> {
            synchronized (this) {
                state.readers--;
                clear(id, state);
            }
        };
    }

    private void clear(long id, State state) {
        if (!state.task && !state.deletion && state.readers == 0) active.remove(id);
    }

    public <T> T withDeletion(long id, Supplier<T> work) {
        State state;
        synchronized (this) {
            state = active.computeIfAbsent(id, k -> new State());
            if (state.task || state.deletion || state.readers > 0)
                throw new BusinessException(ErrorCode.SOURCE_BUSY);
            state.deletion = true;
        }
        try {
            return work.get();
        } finally {
            synchronized (this) {
                state.deletion = false;
                clear(id, state);
            }
        }
    }

    public <T> T with(long id, java.util.function.Supplier<T> work) {
        try (var ignored = acquire(id)) {
            return work.get();
        } catch (RuntimeException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }
}
