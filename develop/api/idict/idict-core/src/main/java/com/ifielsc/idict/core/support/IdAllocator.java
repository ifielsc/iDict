// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.support;

import com.ifielsc.idict.infra.mapper.IdMapper;

import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Component
public class IdAllocator {
    private final IdMapper mapper;

    public IdAllocator(IdMapper mapper) {
        this.mapper = mapper;
    }

    public long next(String entity) {
        if (!TransactionSynchronizationManager.isActualTransactionActive())
            throw new IllegalStateException("ID allocation needs a transaction");
        if (mapper.increment(entity) != 1)
            throw new IllegalStateException("Unknown ID allocation entity");
        return mapper.current(entity);
    }
}
