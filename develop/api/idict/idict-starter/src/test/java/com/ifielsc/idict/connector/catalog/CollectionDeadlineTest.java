// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.connector.catalog;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

import com.ifielsc.idict.spi.CollectionException;

import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.time.Duration;

class CollectionDeadlineTest {
    @Test
    void blockedCollectionAbortsItsOwnConnection() throws Exception {
        var connection = mock(Connection.class);
        try (var deadline = new CollectionDeadline(connection, Duration.ofMillis(30))) {
            verify(connection, timeout(2000)).abort(any());
            assertThatThrownBy(deadline::check).isInstanceOf(CollectionException.class);
        }
    }

    @Test
    void finishedCollectionCancelsItsAbort() throws Exception {
        var connection = mock(Connection.class);
        try (var deadline = new CollectionDeadline(connection, Duration.ofMillis(150))) {
            deadline.check();
        }
        Thread.sleep(200);
        verify(connection, never()).abort(any());
    }
}
