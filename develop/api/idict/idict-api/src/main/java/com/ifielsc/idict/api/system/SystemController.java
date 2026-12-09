// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.api.system;

import com.ifielsc.idict.api.security.Access;
import com.ifielsc.idict.common.ApiResponse;
import com.ifielsc.idict.contract.SystemInfo;
import com.ifielsc.idict.core.support.ManagementValues;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.info.BuildProperties;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Clock;
import java.time.LocalDateTime;

@RestController
@Access(Access.Level.AUTHENTICATED)
public class SystemController {
    private final String vendor;
    private final Clock clock;
    private final BuildProperties build;

    public SystemController(
            @Value("${idict.platform-db}") String vendor, Clock clock, BuildProperties build) {
        this.vendor = vendor;
        this.clock = clock;
        this.build = build;
    }

    @GetMapping("/api/system")
    public ApiResponse<SystemInfo> getDetail() {
        return ApiResponse.success(
                new SystemInfo(
                        build.getVersion(),
                        vendor,
                        ManagementValues.time(LocalDateTime.now(clock)),
                        true));
    }
}
