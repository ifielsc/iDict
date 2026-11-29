// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.contract.source;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** P2 command contract: the token binds actor, source and the entire previewed deletion scope. */
public record DeleteSourceRequest(@NotBlank @Size(max = 128) String confirmationToken) {}
