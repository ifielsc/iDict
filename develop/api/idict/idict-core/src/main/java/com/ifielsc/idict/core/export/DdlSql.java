// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.export;

import com.ifielsc.idict.common.BusinessException;
import com.ifielsc.idict.common.ErrorCode;
import com.ifielsc.idict.contract.export.DdlReport;
import com.ifielsc.idict.contract.export.ExportRequest;
import com.ifielsc.idict.spi.DatabaseType;
import com.ifielsc.idict.spi.DdlExporter;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** SQL and its human-readable diagnostics are delivered as one bounded UTF-8 text file. */
public final class DdlSql {
    private DdlSql() {}

    public static DdlReport report(
            List<DdlExporter.Output> outputs, Map<String, String> names, String locale) {
        var labels = new ExportLabels(locale);
        var issues = new ArrayList<DdlReport.Issue>();
        int exported = 0, warnings = 0;
        boolean collationReview = false;
        for (var output : outputs) {
            boolean success = output.sql() != null && !output.sql().isBlank();
            if (success) exported++;
            for (var issue : output.issues()) {
                if (success && issue.code().equals("COLLATION_REVIEW")) {
                    collationReview = true;
                    continue;
                }
                if (success) warnings++;
                issues.add(
                        new DdlReport.Issue(
                                names.get(output.key()),
                                issue.member(),
                                issue.code(),
                                success ? "WARNING" : "ERROR",
                                labels.get(issue.code())));
            }
        }
        if (collationReview) {
            warnings++;
            issues.addFirst(
                    new DdlReport.Issue(
                            null,
                            null,
                            "COLLATION_REVIEW",
                            "WARNING",
                            labels.get("COLLATION_REVIEW")));
        }
        int skipped = outputs.size() - exported;
        String status =
                exported == 0
                        ? "FAILED"
                        : skipped > 0
                                ? "PARTIAL_SUCCESS"
                                : warnings > 0 ? "SUCCESS_WITH_WARNINGS" : "SUCCESS";
        return new DdlReport(
                status, outputs.size(), exported, skipped, warnings, List.copyOf(issues));
    }

    public static ExportRenderer.Result render(
            List<DdlExporter.Output> outputs,
            Map<String, String> names,
            String source,
            DatabaseType sourceType,
            ExportRequest request,
            String generatedAt) {
        var report = report(outputs, names, request.locale());
        if (report.exportedCount() == 0) return new ExportRenderer.Result(new byte[0], "FAILED");
        boolean zh = request.locale().equals("zh-CN");
        var out = new StringBuilder();
        comment(out, "iDict DDL");
        comment(out, (zh ? "数据源：" : "Data source: ") + source);
        comment(out, (zh ? "来源数据库：" : "Source database: ") + sourceType);
        comment(
                out,
                (zh ? "模式：" : "Mode: ")
                        + (request.ddlMode().equals("NATIVE")
                                ? (zh ? "同方言重建" : "Same dialect reconstruction")
                                : (zh ? "跨库转换" : "Cross database conversion")));
        if (request.ddlMode().equals("CONVERT")) {
            comment(out, (zh ? "目标数据库：" : "Target database: ") + request.targetType());
        }
        comment(
                out,
                (zh ? "目标库或模式：" : "Target database or schema: ")
                        + (request.targetSchema() == null || request.targetSchema().isBlank()
                                ? (zh ? "未指定（对象名不带前缀）" : "Not specified (unqualified object names)")
                                : request.targetSchema().strip()));
        comment(out, (zh ? "生成时间（服务器本地）：" : "Generated (server local time): ") + generatedAt);
        comment(
                out,
                zh
                        ? "导出结果：选择 "
                                + report.objectCount()
                                + " 个对象，生成 "
                                + report.exportedCount()
                                + " 个，跳过 "
                                + report.skippedCount()
                                + " 个，提醒 "
                                + report.warningCount()
                                + " 项"
                        : "Result: selected "
                                + report.objectCount()
                                + ", generated "
                                + report.exportedCount()
                                + ", skipped "
                                + report.skippedCount()
                                + ", warnings "
                                + report.warningCount());
        for (String severity : List.of("WARNING", "ERROR")) {
            var selected =
                    report.issues().stream().filter(i -> i.severity().equals(severity)).toList();
            if (selected.isEmpty()) continue;
            comment(out, "");
            comment(
                    out,
                    severity.equals("WARNING")
                            ? (zh ? "需注意：" : "Warnings:")
                            : (zh ? "未生成的对象：" : "Skipped objects:"));
            int index = 0;
            for (var issue : selected)
                comment(
                        out,
                        (++index)
                                + ". "
                                + (issue.object() == null ? "" : issue.object())
                                + (issue.member() == null || issue.member().isBlank()
                                        ? ""
                                        : " / " + issue.member())
                                + (issue.object() == null ? "" : " — ")
                                + issue.message()
                                + " ["
                                + issue.code()
                                + "]");
        }
        comment(out, "");
        comment(
                out,
                zh
                        ? "基于已采集的结构生成；不包含数据或 DROP 语句，iDict 不执行此文件。"
                        : "Generated from collected metadata; no data or DROP statements. iDict"
                                + " does not execute this file.");
        out.append('\n');
        DatabaseType target =
                request.ddlMode().equals("NATIVE")
                        ? sourceType
                        : DatabaseType.valueOf(request.targetType());
        for (var output : outputs) if (output.sql() != null) appendSql(out, output.sql(), target);
        for (var output : outputs)
            if (output.sql() != null
                    && output.deferredSql() != null
                    && !output.deferredSql().isBlank())
                appendSql(out, output.deferredSql(), target);
        var bytes = out.toString().getBytes(StandardCharsets.UTF_8);
        if (bytes.length > ExportFiles.MAX_BYTES)
            throw new BusinessException(ErrorCode.EXPORT_INVALID);
        return new ExportRenderer.Result(bytes, report.status());
    }

    private static void appendSql(StringBuilder out, String sql, DatabaseType type) {
        out.append(sql.strip()).append('\n');
        if (type == DatabaseType.SQLSERVER) out.append("GO\n");
        out.append('\n');
        if (out.length() > ExportFiles.MAX_BYTES)
            throw new BusinessException(ErrorCode.EXPORT_INVALID);
    }

    private static void comment(StringBuilder out, String text) {
        // All user-controlled metadata stays on a single SQL comment line.
        out.append("-- ").append(text.replaceAll("[\\p{Cntrl}\\p{Zl}\\p{Zp}]", " ")).append('\n');
        if (out.length() > ExportFiles.MAX_BYTES)
            throw new BusinessException(ErrorCode.EXPORT_INVALID);
    }
}
