// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.common;

import java.util.List;

public record PageResult<T>(List<T> list, long total, int pageNo, int pageSize) {}
