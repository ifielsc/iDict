// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.api.system;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class SpaController {
    @GetMapping({
        "/",
        "/login",
        "/admin",
        "/admin/users",
        "/admin/audits",
        "/admin/search",
        "/admin/roles",
        "/portal",
        "/admin/datasources",
        "/admin/catalog/{sourceId}"
    })
    public String index() {
        return "forward:/index.html";
    }
}
