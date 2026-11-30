# 永久样例与结构定义

[English](../../en/development/permanent-samples-and-definitions.md) · [设计首页](../design/README.md)

2026-11-19 用户确认的调整取代早期有效期与附加信息设计。

- 表、视图及字段不再具有“含敏感信息”。删除 Note DTO/请求和数据库中的 `extensions` 列；资料描述、字段标签/说明、可见性不受影响。脱敏继续由样例规则的 REDACT/DENY 控制。
- 样例规则不再具有 `ttlSeconds`，样例 DTO/存储删除 `expiresAt`/`expires_at`。平台和 Redis 样例均不按时间过期；Redis 新记录不设置 TTL。结构、规则、读取账号变化继续使缓存失效，缺失 Redis 内容显示存储不可用。手动或计划采集替换当前样例。导出文件的有效期保持原规则。
- 导出一次只选择一个数据源，可选择该源全部或指定表/视图；PDF、Word、Excel 不含样例，DDL 为单个 SQL。见 [导出契约](p5.md)。
- 主分类保留完整路径，末级蓝色、上级灰色，长路径换行。移除备注弹窗和新建导出的重复标题；导出复选项共用 8px 间隔。读取权限测试的成功/错误信息紧随按钮，修改输入后清除旧结果。

## 管理端样例表格密度

管理端“当前样例”的普通数据行高为 30px，双行表头约 40px；保留字段名和中文名，压缩单元格上下留白。长值和换行值保持单行省略，通过原有悬浮提示查看完整内容；NULL 标签保持在同一行高内。此样式仅用于管理端样例表格。

## 结构定义和演示

MySQL 表通过只读 `SHOW CREATE TABLE` 获取定义，省略会随插入变化的自增运行计数，避免误判结构变化。PostgreSQL 根据当前元数据组合字段、默认值、标识/生成列、约束、外键及原生索引定义；序列根据配置参数显示 CREATE SEQUENCE，不采集运行计数。Oracle、SQL Server 提供已采集常规结构的参考定义。生成内容标注“根据当前结构生成”：分区、继承、权限、安全策略、物理存储及特殊索引/约束不保证完整，执行前须核对源库。结构详情仍要求 DDL_EXPORT 权限；此展示不扩展已有 DDL 导出转换器的支持范围。应用不会执行任何生成语句。

依据：[MySQL SHOW CREATE TABLE](https://dev.mysql.com/doc/refman/8.4/en/show-create-table.html)、[PostgreSQL 系统目录信息函数](https://www.postgresql.org/docs/18/functions-info.html)、[PostgreSQL CREATE TABLE](https://www.postgresql.org/docs/18/sql-createtable.html)。

合成示例统一使用 [校园公共资源](campus-public-resources.md)。
