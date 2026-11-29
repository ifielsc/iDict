// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
export const readAccountMessages = {
  'zh-CN': {
    counterOmitted: ' · 已省略自增运行计数',
    generatedDefinition: '根据当前结构生成',
    sourceDefinition: '源数据库定义',
    definitionCoverage:
      ' · 包含已采集的常规字段、约束与索引。特殊索引/约束、分区、继承、权限、安全策略、存储选项及未采集属性不保证完整；执行前请核对源库。',
    title: '样例与查询账号',
    account: '读取账号',
    inherit: '使用结构读取账号',
    separate: '使用独立读取账号',
    sameSource: '样例与查询使用原数据源和对象；可单独设置读取账号。',
    sharedSource: '共用结构源',
    test: '测试读取权限',
    tested:
      '连接成功，已验证 {checked}/{total} 个对象（每次最多 20 个）。采集和查询时继续逐对象校验。',
    reconfigure:
      '旧样例配置与结构源不一致，已移除。请选择读取账号并保存；保存前会验证连接和读取权限。',
    visibility: '普通用户可见',
    visible: '可见（仍需授权）',
    hidden: '不可见 · 仅管理员',
    visibilityHint:
      '关闭后，即使已获得全部表和视图的授权，普通用户也无法查看、查询或导出此对象。管理员仍可维护；导出默认排除不可见对象。',
    exportHidden: '包含对普通用户不可见的对象（仅管理员）',
  },
  en: {
    counterOmitted: ' · Runtime auto-increment counter omitted',
    generatedDefinition: 'Generated from current structure',
    sourceDefinition: 'Source database definition',
    definitionCoverage:
      ' · Covers collected common columns, constraints and indexes. Special indexes/constraints, partitions, inheritance, grants, security policies, storage options and uncollected attributes are outside this scope; verify against the source before execution.',
    title: 'Sample and query account',
    account: 'Reading account',
    inherit: 'Use the structure account',
    separate: 'Use a separate reading account',
    sameSource:
      'Samples and queries use the original source and objects. A separate reading account is optional.',
    sharedSource: 'Shared structure source',
    test: 'Test read access',
    tested:
      'Connected; checked {checked}/{total} objects (up to 20 per test). Collection and queries continue checking each object.',
    reconfigure:
      'The old sample configuration differed from the structure source and was removed. Choose and save a reading account. Connection and read access are checked before saving.',
    visibility: 'Visible to regular users',
    visible: 'Visible (permission still required)',
    hidden: 'Hidden · administrators only',
    visibilityHint:
      'When off, regular users cannot view, query or export this object, even with access to all tables and views. Administrators can maintain it; exports exclude hidden objects by default.',
    exportHidden: 'Include objects hidden from regular users (administrators only)',
  },
} as const
