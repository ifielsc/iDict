// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.contract.permission;

import java.util.List;

public record PermissionTarget(
        String id, String name, List<Schema> schemas, List<Resource> objects) {
    public record Schema(String key, String name) {}

    public record Resource(
            String id, String resourceKey, String name, String type, String schemaKey) {}
}
