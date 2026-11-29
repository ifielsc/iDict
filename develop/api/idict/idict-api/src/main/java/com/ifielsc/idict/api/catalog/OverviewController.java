// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.api.catalog;

import com.ifielsc.idict.api.security.Access;
import com.ifielsc.idict.api.security.Sessions;
import com.ifielsc.idict.common.ApiResponse;
import com.ifielsc.idict.contract.catalog.OverviewDTO;
import com.ifielsc.idict.core.catalog.OverviewService;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Access(Access.Level.ADMIN)
public class OverviewController {
    private final OverviewService overview;
    private final Sessions sessions;

    public OverviewController(OverviewService overview, Sessions sessions) {
        this.overview = overview;
        this.sessions = sessions;
    }

    @GetMapping("/api/admin/overview")
    public ApiResponse<OverviewDTO> read(HttpServletRequest request) {
        return ApiResponse.success(overview.read(sessions.actor(request)));
    }
}
