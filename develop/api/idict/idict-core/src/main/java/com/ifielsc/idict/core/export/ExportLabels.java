// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.export;

import java.util.Map;

final class ExportLabels {
    private static final Map<String, String[]> LABELS =
            Map.ofEntries(
                    Map.entry(
                            "TYPE_CHARACTERSET_REVIEW",
                            new String[] {
                                "目标字符集须覆盖源字符：Oracle 常规类型建议 AL32UTF8；PostgreSQL 使用 UTF8；SQL Server"
                                        + " 补充字符需支持 SC 的排序规则。",
                                "The target character set must cover the source: AL32UTF8 for"
                                        + " Oracle standard types, UTF8 for PostgreSQL, and an"
                                        + " SC-capable collation for SQL Server supplementary"
                                        + " characters."
                            }),
                    Map.entry(
                            "TYPE_NATIONAL_CHARSET",
                            new String[] {
                                "Oracle 使用国家字符类型，按国家字符集容量生成；来源长度单位已换算，实际国家字符集需支持所用字符。",
                                "Oracle national character types are sized for the national"
                                    + " encoding; source length units are converted and the"
                                    + " national character set must support the characters used."
                            }),
                    Map.entry(
                            "TYPE_EMPTY_STRING_NULL",
                            new String[] {
                                "Oracle 将普通字符列的空字符串视为 NULL；与来源的空串语义不同。",
                                "Oracle treats empty strings in scalar character columns as NULL;"
                                        + " source empty-string semantics differ."
                            }),
                    Map.entry(
                            "TYPE_TIME_RANGE_REDUCED",
                            new String[] {
                                "来源可表示 24:00:00，目标日内时间类型不能表示该边界值。",
                                "The source accepts 24:00:00, which the target time-of-day type"
                                        + " cannot represent."
                            }),
                    Map.entry(
                            "TYPE_APPROXIMATE",
                            new String[] {
                                "已保留字段并转换为近似数值，部分有效数字可能丢失。",
                                "The column uses an approximate numeric representation; significant"
                                        + " digits may be lost."
                            }),
                    Map.entry(
                            "TYPE_SCALE_REDUCED",
                            new String[] {
                                "已降低小数位或秒精度，写入目标库时可能舍入。",
                                "Fractional or temporal precision was reduced; target values may be"
                                        + " rounded."
                            }),
                    Map.entry(
                            "TYPE_RULES_RELAXED",
                            new String[] {
                                "已保留可表示的数值，原类型的取值限制或舍入规则不再完全一致。",
                                "Representable values are retained, but source range restrictions"
                                        + " or rounding rules differ."
                            }),
                    Map.entry(
                            "TYPE_LENGTH_SEMANTICS",
                            new String[] {
                                "字节、字符或 Unicode 长度单位存在差异，请复核字符集及尾随空格行为。",
                                "Byte, character or Unicode length units differ; review character"
                                        + " sets and trailing spaces."
                            }),
                    Map.entry(
                            "TYPE_STORAGE_CHANGED",
                            new String[] {
                                "字段已生成，存储表示、定长行为或专用类型操作发生变化。",
                                "The column was generated with a different representation,"
                                        + " fixed-length behavior or type-specific operations."
                            }),
                    Map.entry(
                            "TYPE_CAPACITY_REVIEW",
                            new String[] {
                                "已转换为目标大字段类型，最大容量可能不同。",
                                "The target large-object type may have a different maximum"
                                        + " capacity."
                            }),
                    Map.entry(
                            "TYPE_TIMEZONE_REVIEW",
                            new String[] {
                                "时区名称、偏移或会话时区换算行为不能完全保留。",
                                "Time-zone region, offset or"
                                        + " session-zone conversion semantics may differ."
                            }),
                    Map.entry(
                            "TYPE_DATE_RANGE_REVIEW",
                            new String[] {
                                "日期时间字段已生成，请复核目标日期范围及零日期等特殊值。",
                                "The date/time column was generated; review the target date range"
                                        + " and special values such as zero dates."
                            }),
                    Map.entry(
                            "ROW_SHAPE_UNSUPPORTED",
                            new String[] {
                                "字段数量或估算行长度超出目标常规表限制，未生成该对象。",
                                "The column count or estimated row length exceeds ordinary target"
                                        + " table limits; the object was skipped."
                            }),
                    Map.entry(
                            "ON_UPDATE_OMITTED",
                            new String[] {
                                "已省略自动更新时间逻辑，字段正常生成。",
                                "Automatic update behavior was omitted; the column was generated."
                            }),
                    Map.entry(
                            "DEFAULT_OMITTED",
                            new String[] {
                                "已省略无法转换的默认表达式，字段正常生成。",
                                "The unsupported default expression was omitted; the column was"
                                        + " generated."
                            }),
                    Map.entry(
                            "IDENTITY_OMITTED",
                            new String[] {
                                "已省略无法转换的自增设置，字段正常生成。",
                                "The unsupported identity configuration was omitted; the column was"
                                        + " generated."
                            }),
                    Map.entry(
                            "GENERATED_OMITTED",
                            new String[] {
                                "已省略无法转换的计算表达式，按普通字段生成。",
                                "The unsupported generation expression was omitted; an ordinary"
                                        + " column was generated."
                            }),
                    Map.entry(
                            "COLLATION_OMITTED",
                            new String[] {
                                "已省略无法生成的字段字符集或排序规则，字段正常生成。",
                                "The unsupported column character set or collation was omitted; the"
                                        + " column was generated."
                            }),
                    Map.entry("NAME_COLLISION", new String[] {"目标名称冲突。", "Target names collide."}),
                    Map.entry(
                            "OBJECT_UNSUPPORTED",
                            new String[] {"不支持此对象类型。", "This object type is unsupported."}),
                    Map.entry(
                            "DEFINITION_UNAVAILABLE",
                            new String[] {"对象定义不可用。", "The object definition is unavailable."}),
                    Map.entry(
                            "DEFINITION_UNSUPPORTED",
                            new String[] {
                                "定义不在支持的语法范围内。", "The definition is outside the supported syntax."
                            }),
                    Map.entry(
                            "IDENTITY_UNSUPPORTED",
                            new String[] {"不转换自增或标识列。", "Identity columns are not converted."}),
                    Map.entry(
                            "GENERATED_UNSUPPORTED",
                            new String[] {"不转换生成列。", "Generated columns are not converted."}),
                    Map.entry(
                            "NOT_NULL_NAME_OMITTED",
                            new String[] {
                                "保留字段非空约束，未保留其独立约束名称。",
                                "Column NOT NULL is preserved; its separate constraint name is"
                                        + " omitted."
                            }),
                    Map.entry(
                            "CONSTRAINT_UNSUPPORTED",
                            new String[] {
                                "约束语义不在支持范围内。", "The constraint semantics are unsupported."
                            }),
                    Map.entry(
                            "DEPENDENCY_MISSING",
                            new String[] {"缺少已选依赖对象。", "A required dependency was not selected."}),
                    Map.entry(
                            "VIEW_UNSUPPORTED_OR_DEPENDENCY_MISSING",
                            new String[] {
                                "视图语法不支持，或缺少已选依赖表。",
                                "The view syntax is unsupported or a required selected table is"
                                        + " missing."
                            }),
                    Map.entry(
                            "EXPRESSION_UNSUPPORTED",
                            new String[] {"表达式不支持。", "The expression is unsupported."}),
                    Map.entry(
                            "DEFAULT_UNSUPPORTED",
                            new String[] {
                                "该默认值或其跨库转换尚不支持。",
                                "This default or its cross-database conversion is unsupported."
                            }),
                    Map.entry(
                            "DEFAULT_TIME_REVIEW",
                            new String[] {
                                "已映射为目标库当前时间，请核对时区、取值时点和精度。",
                                "Mapped to target current time; review time zone, evaluation timing"
                                        + " and precision."
                            }),
                    Map.entry(
                            "ON_UPDATE_UNSUPPORTED",
                            new String[] {
                                "MySQL ON UPDATE 自动更新时间需在目标库另行实现，当前未自动转换。",
                                "MySQL ON UPDATE timestamps require target-specific behavior, which"
                                        + " is not automatically converted."
                            }),
                    Map.entry(
                            "TYPE_LOSSY",
                            new String[] {
                                "没有满足范围或语义要求的可靠类型映射，未生成该对象。",
                                "No reliable mapping meets the range or semantic requirements; the"
                                        + " object was skipped."
                            }),
                    Map.entry(
                            "TYPE_UNSUPPORTED",
                            new String[] {"字段类型不支持。", "The column type is unsupported."}),
                    Map.entry(
                            "IDENTIFIER_UNSUPPORTED",
                            new String[] {"标识符不符合目标限制。", "The identifier exceeds target limits."}),
                    Map.entry(
                            "INDEXES_NOT_EXPORTED",
                            new String[] {
                                "索引未导出，请单独审阅。", "Indexes were not exported; review them separately."
                            }),
                    Map.entry(
                            "COLLATION_REVIEW",
                            new String[] {
                                "请核对目标排序规则和大小写语义。", "Review target collation and case semantics."
                            }),
                    Map.entry(
                            "CYCLIC_DEPENDENCY",
                            new String[] {
                                "存在循环外键依赖，已拒绝。", "Cyclic foreign-key dependencies were rejected."
                            }),
                    Map.entry("EXPORTED", new String[] {"已导出", "Exported"}),
                    Map.entry(
                            "DEPENDENCY_FAILED",
                            new String[] {
                                "依赖对象未能生成，请检查该对象的原因。",
                                "A dependency could not be generated; check its diagnostics."
                            }),
                    Map.entry(
                            "CYCLIC_VIEW_DEPENDENCY",
                            new String[] {
                                "存在循环视图依赖，未生成该视图。", "A cyclic view dependency prevented generation."
                            }),
                    Map.entry(
                            "INDEX_UNSUPPORTED",
                            new String[] {
                                "该索引的类型、表达式或选项尚不支持。",
                                "The index type, expression or options are unsupported."
                            }),
                    Map.entry(
                            "COMMENT_TOO_LONG",
                            new String[] {
                                "注释超过目标数据库限制，未写入该注释。",
                                "The comment exceeds the target database limit and was omitted."
                            }),
                    Map.entry(
                            "COMMENT_SCHEMA_REQUIRED",
                            new String[] {
                                "缺少目标 Schema，未生成注释。",
                                "A target schema is required to generate the comment."
                            }),
                    Map.entry(
                            "COLLATION_UNSUPPORTED",
                            new String[] {
                                "无法可靠生成此排序规则。", "The collation cannot be generated reliably."
                            }),
                    Map.entry("UNSUPPORTED", new String[] {"不支持", "Unsupported"}),
                    Map.entry("title", new String[] {"数据字典", "Data dictionary"}),
                    Map.entry("contents", new String[] {"目录", "Contents"}),
                    Map.entry("back", new String[] {"返回目录", "Back to contents"}),
                    Map.entry("generated", new String[] {"生成时间", "Generated"}),
                    Map.entry("objectCount", new String[] {"对象数量", "Object count"}),
                    Map.entry("objectLabel", new String[] {"对象中文名", "Chinese object name"}),
                    Map.entry("fieldName", new String[] {"字段名称", "Field name"}),
                    Map.entry("uniqueIndex", new String[] {"唯一约束 / 索引", "Unique keys / indexes"}),
                    Map.entry("continued", new String[] {"（续）", "(continued)"}),
                    Map.entry(
                            "scope",
                            new String[] {
                                "当前授权对象的结构与人工资料。生成时间",
                                "Structure and maintained information for the selected authorized"
                                        + " objects. Generated"
                            }),
                    Map.entry("uncategorized", new String[] {"未分类", "Uncategorized"}),
                    Map.entry("source", new String[] {"数据源", "Source"}),
                    Map.entry("category", new String[] {"分类", "Category"}),
                    Map.entry("object", new String[] {"对象", "Object"}),
                    Map.entry("kind", new String[] {"类型", "Kind"}),
                    Map.entry("TABLE", new String[] {"表", "Table"}),
                    Map.entry("VIEW", new String[] {"视图", "View"}),
                    Map.entry("fields", new String[] {"字段", "Columns"}),
                    Map.entry("ordinal", new String[] {"序号", "No."}),
                    Map.entry("name", new String[] {"名称", "Name"}),
                    Map.entry("type", new String[] {"数据类型", "Data type"}),
                    Map.entry("nullable", new String[] {"可空", "Nullable"}),
                    Map.entry("yes", new String[] {"是", "Yes"}),
                    Map.entry("no", new String[] {"否", "No"}),
                    Map.entry("comment", new String[] {"备注", "Comment"}),
                    Map.entry("fieldLabel", new String[] {"字段中文名", "Chinese field name"}),
                    Map.entry("fieldRemark", new String[] {"备注", "Remark"}),
                    Map.entry("description", new String[] {"说明", "Description"}),
                    Map.entry("frequency", new String[] {"更新频率", "Update frequency"}),
                    Map.entry("updated", new String[] {"业务更新时间", "Business updated"}),
                    Map.entry("constraints", new String[] {"约束", "Constraints"}),
                    Map.entry("PRIMARY_KEY", new String[] {"主键", "Primary key"}),
                    Map.entry("UNIQUE", new String[] {"唯一约束", "Unique constraint"}),
                    Map.entry("FOREIGN_KEY", new String[] {"外键", "Foreign key"}),
                    Map.entry("CHECK", new String[] {"检查约束", "Check constraint"}),
                    Map.entry("images", new String[] {"图片附件", "Image attachments"}),
                    Map.entry("samples", new String[] {"当前样例", "Current sample"}),
                    Map.entry("omitted", new String[] {"未包含样例数据。", "Sample data is not included."}),
                    Map.entry("empty", new String[] {"无", "None"}),
                    Map.entry("page", new String[] {"页", "Page"}),
                    Map.entry("of", new String[] {"共", "of"}),
                    Map.entry("READY", new String[] {"可用", "Ready"}),
                    Map.entry(
                            "STALE",
                            new String[] {
                                "上次采集成功，最近采集失败", "Last successful sample; latest collection failed"
                            }),
                    Map.entry("INVALID", new String[] {"样例已失效", "Sample invalid"}),
                    Map.entry("NOT_CONFIGURED", new String[] {"未配置样例", "Sample not configured"}),
                    Map.entry("NOT_COLLECTED", new String[] {"尚未采集样例", "Sample not collected"}),
                    Map.entry("UNAVAILABLE", new String[] {"样例暂不可用", "Sample unavailable"}),
                    Map.entry("FAILED", new String[] {"采集失败", "Collection failed"}),
                    Map.entry(
                            "truncated",
                            new String[] {
                                "采集结果受到行数或大小限制。", "Collection was limited by row or size bounds."
                            }),
                    Map.entry(
                            "ddlIntro",
                            new String[] {
                                "DDL 导出仅包含声明支持的对象。请先阅读 report.json，检查依赖、类型和排序规则；在隔离环境中验证后再使用。文件不包含"
                                        + " DROP，也不会由 iDict 执行。NATIVE 按当前结构重建同方言 DDL，并非完整数据库备份。",
                                "DDL includes only objects within the declared supported subset."
                                    + " Read report.json and review dependencies, types and"
                                    + " collations before validating in an isolated target. No DROP"
                                    + " is generated and iDict never executes this file. NATIVE"
                                    + " reconstructs same-dialect DDL from current metadata; it is"
                                    + " not a complete database backup."
                            }));
    private final boolean zh;

    ExportLabels(String locale) {
        zh = "zh-CN".equals(locale);
    }

    String get(String key) {
        var values = LABELS.get(key);
        return values == null ? key : values[zh ? 0 : 1];
    }
}
