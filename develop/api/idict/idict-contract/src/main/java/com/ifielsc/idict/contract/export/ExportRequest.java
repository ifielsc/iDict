// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.contract.export;

import java.util.List;

public record ExportRequest(
        List<String> objectIds,
        String sourceId,
        String format,
        String locale,
        Boolean includeSamples,
        String ddlMode,
        String targetType,
        String targetSchema,
        Boolean allSources,
        Boolean packageFiles,
        Boolean includeHidden,
        String oracleCharacterMode) {
    public ExportRequest(
            List<String> objectIds,
            String sourceId,
            String format,
            String locale,
            Boolean includeSamples,
            String ddlMode,
            String targetType,
            String targetSchema,
            Boolean allSources,
            Boolean packageFiles,
            Boolean includeHidden) {
        this(
                objectIds,
                sourceId,
                format,
                locale,
                includeSamples,
                ddlMode,
                targetType,
                targetSchema,
                allSources,
                packageFiles,
                includeHidden,
                null);
    }

    public ExportRequest(
            List<String> objectIds,
            String sourceId,
            String format,
            String locale,
            Boolean includeSamples,
            String ddlMode,
            String targetType,
            String targetSchema,
            Boolean allSources,
            Boolean packageFiles) {
        this(
                objectIds,
                sourceId,
                format,
                locale,
                includeSamples,
                ddlMode,
                targetType,
                targetSchema,
                allSources,
                packageFiles,
                false);
    }

    public ExportRequest(
            List<String> objectIds,
            String sourceId,
            String format,
            String locale,
            Boolean includeSamples,
            String ddlMode,
            String targetType,
            String targetSchema) {
        this(
                objectIds,
                sourceId,
                format,
                locale,
                includeSamples,
                ddlMode,
                targetType,
                targetSchema,
                false,
                false);
    }
}
