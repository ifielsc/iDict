// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
export const p5Messages = {
  'zh-CN': {
    export: {
      oracleOptions: 'Oracle 字符设置（高级）',
      oracleCharacters: '字符类型策略',
      oracleStandard: '常规 VARCHAR2 / CHAR / CLOB（推荐）',
      oracleUnicode: 'Unicode 兼容 NVARCHAR2 / NCHAR / NCLOB',
      oracleStandardHint:
        '目标数据库字符集须覆盖源字符，建议 AL32UTF8。来源明确的国家字符类型仍保留 N 类型。',
      oracleUnicodeHint:
        '适用于目标数据库字符集受限的情况，使用国家字符集保存 Unicode；仍受长度及字节容量限制。',
      ddlWarnings: '转换警告',
      ddlErrors: '未生成的对象',
      ddlNotes: '转换说明',
      ddlGroupCount: '{count} 类',
      ddlAffected: '涉及 {objects} 个对象 · {members} 处',
      ddlGroupedCounts: '可生成 {generated}/{total} 个对象 · 跳过 {skipped} · 警告 {warnings} 类',

      title: '导出',
      intro:
        '按当前权限导出字典。语言在创建时固定，文件有效期以导出记录为准；权限或资料变化后，请重新生成。',
      scope: '导出范围',
      chooseSource: '请选择一个数据源',
      sourceLabel: '数据源',
      sourceSummary: '{source} · 共 {count} 个对象',
      ddlCheck: '生成前检查',
      ddlCounts: '可生成 {generated}/{total} 个对象 · 跳过 {skipped} · 提醒 {warnings}',
      ddlCountsShort: '生成 {generated}/{total}，查看详情',
      ddlDetails: '查看检查详情',
      ddlIssue: {
        TYPE_CHARACTERSET_REVIEW:
          '目标字符集须覆盖源字符：Oracle 常规类型建议 AL32UTF8；PostgreSQL 使用 UTF8；SQL Server 补充字符需支持 SC 的排序规则。',
        TYPE_NATIONAL_CHARSET:
          'Oracle 使用国家字符类型，按国家字符集容量生成；来源长度单位已换算，实际国家字符集需支持所用字符。',
        TYPE_EMPTY_STRING_NULL: 'Oracle 将普通字符列的空字符串视为 NULL；与来源的空串语义不同。',
        TYPE_TIME_RANGE_REDUCED: '来源可表示 24:00:00，目标日内时间类型不能表示该边界值。',

        ON_UPDATE_OMITTED: '已省略自动更新时间逻辑，字段正常生成。',
        DEFAULT_OMITTED: '已省略无法转换的默认表达式，字段正常生成。',
        IDENTITY_OMITTED: '已省略无法转换的自增设置，字段正常生成。',
        GENERATED_OMITTED: '已省略无法转换的计算表达式，按普通字段生成。',
        COLLATION_OMITTED: '已省略无法生成的字段字符集或排序规则，字段正常生成。',

        OBJECT_UNSUPPORTED: '对象类型不支持。',
        DEFINITION_UNAVAILABLE: '缺少结构或视图定义。',
        DEFINITION_UNSUPPORTED: '无法解析该定义。',
        IDENTITY_UNSUPPORTED: '该自增设置或跨库自增转换尚不支持。',
        GENERATED_UNSUPPORTED: '该生成列尚不支持转换。',
        CONSTRAINT_UNSUPPORTED: '该约束尚不支持。',
        DEPENDENCY_MISSING: '请同时选择所需的依赖对象。',
        DEPENDENCY_FAILED: '依赖对象未能生成，请查看其原因。',
        VIEW_UNSUPPORTED_OR_DEPENDENCY_MISSING: '视图语法不支持或缺少已选依赖。',
        NAME_COLLISION: '目标对象名称重复。',
        EXPRESSION_UNSUPPORTED: '该表达式尚不支持。',
        DEFAULT_UNSUPPORTED: '该默认值尚不支持。',
        DEFAULT_TIME_REVIEW: '已映射为目标库当前时间，请核对时区、取值时点和精度。',
        ON_UPDATE_UNSUPPORTED: 'MySQL ON UPDATE 自动更新时间需在目标库另行实现，当前未自动转换。',
        TYPE_LOSSY: '没有满足范围或语义要求的可靠类型映射，未生成该对象。',
        TYPE_APPROXIMATE: '已保留字段并转换为近似数值，部分有效数字可能丢失。',
        TYPE_SCALE_REDUCED: '已降低小数位或秒精度，写入目标库时可能舍入。',
        TYPE_RULES_RELAXED: '已保留可表示的数值，原类型的取值限制或舍入规则不再完全一致。',
        TYPE_LENGTH_SEMANTICS:
          '字节、字符或 Unicode 长度单位存在差异，请复核字符集及尾随空格行为。',
        TYPE_STORAGE_CHANGED: '字段已生成，存储表示、定长行为或专用类型操作发生变化。',
        TYPE_CAPACITY_REVIEW: '已转换为目标大字段类型，最大容量可能不同。',
        TYPE_TIMEZONE_REVIEW: '时区名称、偏移或会话时区换算行为不能完全保留。',
        TYPE_DATE_RANGE_REVIEW: '日期时间字段已生成，请复核目标日期范围及零日期等特殊值。',
        ROW_SHAPE_UNSUPPORTED: '字段数量或估算行长度超出目标常规表限制，未生成该对象。',
        TYPE_UNSUPPORTED: '该字段类型尚不支持。',
        IDENTIFIER_UNSUPPORTED: '名称超过目标限制或含无效字符。',
        INDEXES_NOT_EXPORTED: '索引未生成。',
        INDEX_UNSUPPORTED: '该索引的类型、表达式或选项尚不支持。',
        COLLATION_REVIEW: '请核对目标排序规则和大小写语义。',
        COLLATION_UNSUPPORTED: '无法可靠生成该排序规则。',
        CYCLIC_DEPENDENCY: '存在循环依赖。',
        CYCLIC_VIEW_DEPENDENCY: '视图之间存在循环依赖，无法生成。',
        COMMENT_TOO_LONG: '注释超过目标限制，该注释未写入。',
        COMMENT_SCHEMA_REQUIRED: '缺少目标 Schema，无法生成该注释。',
      },
      ddlHelp:
        '每次只导出一个数据源，支持源内跨页选表。直接下载一份 SQL，提醒和未生成对象的原因写在文件开头，最大 50 MB。',
      selected: '已勾选对象（{count}）',
      source: '当前数据源内可导出的对象',
      format: '文件格式',
      language: '文件语言',
      XLSX: 'Excel',
      DOCX: 'Word',
      PDF: 'PDF',
      DDL: 'DDL（SQL）',
      samples: '包含当前样例（所有对象均需样例查看权限）',
      create: '生成文件',
      history: '我的导出记录',
      download: '下载',
      downloadSize: '下载（{size}）',
      pdfHelp:
        '每次只导出一个数据源，支持源内跨页选表，直接下载一份 PDF。文件不包含样例数据，最大 50 MB。',
      wordHelp:
        '每次只导出一个数据源，支持源内跨页选表，直接下载一份 Word。文件不包含样例数据，最大 50 MB。',
      excelHelp:
        '每次只导出一个数据源，支持源内跨页选表，直接下载一份 Excel。文件不包含样例数据，最大 50 MB。',
      objects: '对象数',
      expires: '失效时间',
      ddlHint:
        'DDL 仅支持已声明的表和视图子集。请同时选择所需依赖；生成前检查支持范围，提醒和未生成原因写入 SQL 开头。不会生成 DROP，也不会执行 SQL。',
      mode: 'DDL 模式',
      NATIVE: '同方言重建',
      CONVERT: '跨库转换',
      target: '目标数据库',
      schema: '目标库或模式（选填）',
      schemaHint: '留空时，对象名不带库名或模式前缀',
      ddlGlobal: '整体提醒',
      status: {
        RUNNING: '生成中',
        SUCCESS: '已完成',
        SUCCESS_WITH_WARNINGS: '完成（有提醒）',
        PARTIAL_SUCCESS: '部分完成',
        FAILED: '失败',
        INVALID: '已失效',
      },
    },
    error: {
      EXPORT_INVALID: '导出范围或选项无效，或超过导出限制。',
      EXPORT_STALE: '权限、结构或资料已变化，或文件已过期。请重新生成。',
      EXPORT_BUSY: '导出任务繁忙，请稍后重试。',
      WORD_ENGINE_UNAVAILABLE: 'Word 分页引擎未配置或不可用，请联系管理员。',
      EXPORT_FAILED: '文件生成失败，请联系管理员查看追踪信息。',
      EXPORT_NO_SQL: '所选对象均未能生成 SQL，请查看检查结果中的原因。',
      EXPORT_INTERRUPTED: '导出因服务重启中断，请重新生成。',
    },
  },
  en: {
    export: {
      oracleOptions: 'Oracle character settings (advanced)',
      oracleCharacters: 'Character type strategy',
      oracleStandard: 'Standard VARCHAR2 / CHAR / CLOB (recommended)',
      oracleUnicode: 'Unicode compatibility NVARCHAR2 / NCHAR / NCLOB',
      oracleStandardHint:
        'The database character set must cover source characters; AL32UTF8 is recommended. Explicit source national types remain national.',
      oracleUnicodeHint:
        'Use the national character set when the database character set is limited. Length and byte capacity limits still apply.',
      ddlWarnings: 'Conversion warnings',
      ddlErrors: 'Skipped objects',
      ddlNotes: 'Conversion notes',
      ddlGroupCount: '{count} groups',
      ddlAffected: 'Affects {objects} objects · {members} locations',
      ddlGroupedCounts:
        'Can generate {generated}/{total} objects · Skipped {skipped} · Warning groups {warnings}',

      title: 'Export',
      intro:
        'Export the dictionary with your current permissions. Language is fixed at creation; each export record shows its expiry time. Regenerate after permissions or content change.',
      scope: 'Export scope',
      chooseSource: 'Select one data source',
      sourceLabel: 'Data source',
      sourceSummary: '{source} · {count} objects',
      ddlCheck: 'Preflight check',
      ddlCounts: 'Ready {generated}/{total} objects · Skipped {skipped} · Warnings {warnings}',
      ddlCountsShort: 'Generated {generated}/{total}, details',
      ddlDetails: 'Review diagnostics',
      ddlIssue: {
        TYPE_CHARACTERSET_REVIEW:
          'The target character set must cover the source: AL32UTF8 for Oracle standard types, UTF8 for PostgreSQL, and an SC-capable collation for SQL Server supplementary characters.',
        TYPE_NATIONAL_CHARSET:
          'Oracle national character types are sized for the national encoding; source length units are converted and the national character set must support the characters used.',
        TYPE_EMPTY_STRING_NULL:
          'Oracle treats empty strings in scalar character columns as NULL; source empty-string semantics differ.',
        TYPE_TIME_RANGE_REDUCED:
          'The source accepts 24:00:00, which the target time-of-day type cannot represent.',

        ON_UPDATE_OMITTED: 'Automatic update behavior was omitted; the column was generated.',
        DEFAULT_OMITTED:
          'The unsupported default expression was omitted; the column was generated.',
        IDENTITY_OMITTED:
          'The unsupported identity configuration was omitted; the column was generated.',
        GENERATED_OMITTED:
          'The unsupported generation expression was omitted; an ordinary column was generated.',
        COLLATION_OMITTED:
          'The unsupported column character set or collation was omitted; the column was generated.',

        OBJECT_UNSUPPORTED: 'Unsupported object type.',
        DEFINITION_UNAVAILABLE: 'Structure or view definition is unavailable.',
        DEFINITION_UNSUPPORTED: 'The definition cannot be parsed.',
        IDENTITY_UNSUPPORTED:
          'The identity configuration or cross-database identity conversion is unsupported.',
        GENERATED_UNSUPPORTED: 'This generated column cannot be converted.',
        CONSTRAINT_UNSUPPORTED: 'This constraint is unsupported.',
        DEPENDENCY_MISSING: 'Select the required dependency as well.',
        DEPENDENCY_FAILED: 'A dependency failed; review its diagnostics.',
        VIEW_UNSUPPORTED_OR_DEPENDENCY_MISSING:
          'Unsupported view syntax or a missing selected dependency.',
        NAME_COLLISION: 'Target object names collide.',
        EXPRESSION_UNSUPPORTED: 'This expression is unsupported.',
        DEFAULT_UNSUPPORTED: 'This default value is unsupported.',
        DEFAULT_TIME_REVIEW:
          'Mapped to target current time; review time zone, evaluation timing and precision.',
        ON_UPDATE_UNSUPPORTED:
          'MySQL ON UPDATE timestamps require target-specific behavior, which is not automatically converted.',
        TYPE_LOSSY:
          'No reliable mapping meets the range or semantic requirements; the object was skipped.',
        TYPE_APPROXIMATE:
          'The column uses an approximate numeric representation; significant digits may be lost.',
        TYPE_SCALE_REDUCED:
          'Fractional or temporal precision was reduced; target values may be rounded.',
        TYPE_RULES_RELAXED:
          'Representable values are retained, but source range restrictions or rounding rules differ.',
        TYPE_LENGTH_SEMANTICS:
          'Byte, character or Unicode length units differ; review character sets and trailing spaces.',
        TYPE_STORAGE_CHANGED:
          'The column was generated with a different representation, fixed-length behavior or type-specific operations.',
        TYPE_CAPACITY_REVIEW: 'The target large-object type may have a different maximum capacity.',
        TYPE_TIMEZONE_REVIEW:
          'Time-zone region, offset or session-zone conversion semantics may differ.',
        TYPE_DATE_RANGE_REVIEW:
          'The date/time column was generated; review the target date range and special values such as zero dates.',
        ROW_SHAPE_UNSUPPORTED:
          'The column count or estimated row length exceeds ordinary target table limits; the object was skipped.',
        TYPE_UNSUPPORTED: 'This column type is unsupported.',
        IDENTIFIER_UNSUPPORTED: 'A name exceeds target limits or contains invalid characters.',
        INDEXES_NOT_EXPORTED: 'Indexes were omitted.',
        INDEX_UNSUPPORTED: 'The index type, expression or options are unsupported.',
        COLLATION_REVIEW: 'Review target collation and case semantics.',
        COLLATION_UNSUPPORTED: 'The collation cannot be generated reliably.',
        CYCLIC_DEPENDENCY: 'A cyclic dependency exists.',
        CYCLIC_VIEW_DEPENDENCY: 'Cyclic view dependencies prevent generation.',
        COMMENT_TOO_LONG: 'The comment exceeds the target limit and was omitted.',
        COMMENT_SCHEMA_REQUIRED: 'A target schema is required for this comment.',
      },
      ddlHelp:
        'Export one source at a time, with selections across pages within that source. Download one SQL file directly, with warnings and skipped-object diagnostics in its header. Maximum size: 50 MB.',
      selected: 'Selected objects ({count})',
      source: 'Exportable objects in the current source',
      format: 'File format',
      language: 'File language',
      XLSX: 'Excel',
      DOCX: 'Word',
      PDF: 'PDF',
      DDL: 'DDL (SQL)',
      samples: 'Include current samples (sample permission required for every object)',
      create: 'Generate file',
      history: 'My exports',
      download: 'Download',
      downloadSize: 'Download ({size})',
      pdfHelp:
        'Export one source at a time, with selections across pages within that source. Download one PDF directly. Files exclude samples. Maximum file size: 50 MB.',
      wordHelp:
        'Export one source at a time, with selections across pages within that source. Download one Word document directly. Files exclude samples. Maximum file size: 50 MB.',
      excelHelp:
        'Export one source at a time, with selections across pages within that source. Download one Excel workbook directly. Files exclude samples. Maximum file size: 50 MB.',
      objects: 'Objects',
      expires: 'Expires',
      ddlHint:
        'DDL supports the declared subset of tables and views. Select required dependencies together; preflight checks support, and diagnostics are included in the SQL header. No DROP is generated and no SQL is executed.',
      mode: 'DDL mode',
      NATIVE: 'Same dialect reconstruction',
      CONVERT: 'Cross database conversion',
      target: 'Target database',
      schema: 'Target database or schema (optional)',
      schemaHint: 'Leave blank for unqualified object names',
      ddlGlobal: 'General notice',
      status: {
        RUNNING: 'Generating',
        SUCCESS: 'Completed',
        SUCCESS_WITH_WARNINGS: 'With warnings',
        PARTIAL_SUCCESS: 'Partially completed',
        FAILED: 'Failed',
        INVALID: 'Invalidated',
      },
    },
    error: {
      EXPORT_INVALID: 'The export scope or options are invalid, or an export limit was exceeded.',
      EXPORT_STALE:
        'Permissions, structure or content changed, or the file expired. Generate it again.',
      EXPORT_BUSY: 'Export capacity is busy. Try again later.',
      WORD_ENGINE_UNAVAILABLE:
        'The Word pagination engine is unavailable. Contact your administrator.',
      EXPORT_FAILED:
        'File generation failed. Contact your administrator with the trace information.',
      EXPORT_NO_SQL: 'None of the selected objects could generate SQL. Review the diagnostics.',
      EXPORT_INTERRUPTED: 'The export was interrupted by a service restart. Generate it again.',
    },
  },
} as const
