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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** SQL and its human-readable diagnostics are delivered as one bounded UTF-8 text file. */
public final class DdlSql {
    private DdlSql() {}

    private static final Set<String> NOTES =
            Set.of(
                    "COLLATION_REVIEW",
                    "NOT_NULL_NAME_OMITTED",
                    "TYPE_LENGTH_SEMANTICS",
                    "TYPE_CHARACTERSET_REVIEW",
                    "TYPE_NATIONAL_CHARSET");

    private static String family(String type) {
        return type == null
                ? ""
                : type.toUpperCase(java.util.Locale.ROOT)
                        .replaceAll("\\([^)]*\\)", "")
                        .replace("CHARACTER VARYING", "VARCHAR")
                        .replaceAll("\\s+", " ")
                        .strip();
    }

    private static List<DdlReport.Group> groups(List<DdlReport.Issue> issues) {
        var grouped = new LinkedHashMap<List<String>, List<DdlReport.Issue>>();
        for (var issue : issues) {
            var key =
                    List.of(
                            issue.severity(),
                            issue.code(),
                            family(issue.sourceType()),
                            family(issue.targetType()));
            grouped.computeIfAbsent(key, k -> new ArrayList<>()).add(issue);
        }
        return grouped.entrySet().stream()
                .map(
                        e ->
                                new DdlReport.Group(
                                        e.getKey().get(1),
                                        e.getKey().get(0),
                                        e.getValue().getFirst().message(),
                                        e.getKey().get(2),
                                        e.getKey().get(3),
                                        List.copyOf(e.getValue())))
                .toList();
    }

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
                String severity =
                        !success ? "ERROR" : NOTES.contains(issue.code()) ? "INFO" : "WARNING";
                if (severity.equals("WARNING")) warnings++;
                issues.add(
                        new DdlReport.Issue(
                                names.get(output.key()),
                                issue.member(),
                                issue.code(),
                                severity,
                                labels.get(issue.code()),
                                issue.sourceType(),
                                issue.targetType()));
            }
        }
        if (collationReview) {
            issues.addFirst(
                    new DdlReport.Issue(
                            null,
                            null,
                            "COLLATION_REVIEW",
                            "INFO",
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
                status,
                outputs.size(),
                exported,
                skipped,
                warnings,
                List.copyOf(issues),
                groups(issues));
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
        long warningGroups =
                report.groups().stream().filter(g -> g.severity().equals("WARNING")).count();
        comment(out, (zh ? "警告分类：" : "Warning groups: ") + warningGroups);
        if ("CONVERT".equals(request.ddlMode()) && "ORACLE".equals(request.targetType()))
            comment(
                    out,
                    (zh ? "Oracle 字符策略：" : "Oracle character strategy: ")
                            + ("UNICODE".equals(request.oracleCharacterMode())
                                    ? (zh
                                            ? "Unicode 兼容（N 类型）"
                                            : "Unicode compatibility (national types)")
                                    : (zh
                                            ? "常规 VARCHAR2/CHAR/CLOB，来源国家字符类型保持 N 类型"
                                            : "Standard VARCHAR2/CHAR/CLOB; source national types"
                                                    + " retained")));
        for (String severity : List.of("ERROR", "WARNING", "INFO")) {
            var selected =
                    report.groups().stream().filter(g -> g.severity().equals(severity)).toList();
            if (selected.isEmpty()) continue;
            comment(out, "");
            comment(
                    out,
                    severity.equals("ERROR")
                            ? (zh ? "未生成的对象：" : "Skipped objects:")
                            : severity.equals("WARNING")
                                    ? (zh ? "转换警告：" : "Conversion warnings:")
                                    : (zh ? "转换说明：" : "Conversion notes:"));
            int index = 0;
            for (var group : selected) {
                comment(out, (++index) + ". " + group.message() + " [" + group.code() + "]");
                for (var issue : group.issues()) {
                    if (issue.object() == null && issue.member() == null) continue;
                    comment(
                            out,
                            "  - "
                                    + (issue.object() == null ? "" : issue.object())
                                    + (issue.member() == null || issue.member().isBlank()
                                            ? ""
                                            : " / " + issue.member())
                                    + (issue.sourceType() == null
                                            ? ""
                                            : " — "
                                                    + issue.sourceType()
                                                    + " → "
                                                    + issue.targetType()));
                }
            }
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
