// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.api.system;

import com.ifielsc.idict.api.security.Access;
import com.ifielsc.idict.common.ApiResponse;
import com.ifielsc.idict.contract.SystemInfo;
import com.ifielsc.idict.core.support.ManagementValues;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Clock;
import java.time.LocalDateTime;

@RestController
@Access(Access.Level.AUTHENTICATED)
public class SystemController {
    private final String vendor;
    private final Clock clock;

    public SystemController(@Value("${idict.platform-db}") String vendor, Clock clock) {
        this.vendor = vendor;
        this.clock = clock;
    }

    @GetMapping("/api/system")
    public ApiResponse<SystemInfo> getDetail() {
        return ApiResponse.success(
                new SystemInfo(
                        "1.0.0", vendor, ManagementValues.time(LocalDateTime.now(clock)), true));
    }
}
