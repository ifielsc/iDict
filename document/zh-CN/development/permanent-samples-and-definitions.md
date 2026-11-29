# 永久样例与结构定义

[English](../../en/development/permanent-samples-and-definitions.md) · [设计首页](../design/README.md)

2026-11-19 用户确认的调整取代早期有效期与附加信息设计。

- 表、视图及字段不再具有“含敏感信息”。删除 Note DTO/请求和数据库中的 `extensions` 列；资料描述、字段标签/说明、可见性不受影响。脱敏继续由样例规则的 REDACT/DENY 控制。
- 样例规则不再具有 `ttlSeconds`，样例 DTO/存储删除 `expiresAt`/`expires_at`。平台和 Redis 样例均不按时间过期；Redis 新记录不设置 TTL。结构、规则、读取账号变化继续使缓存失效，缺失 Redis 内容显示存储不可用。手动或计划采集替换当前样例。导出文件的有效期保持原规则。
- V10 实际删除字段并清理规则 JSON。迁移使旧样例失效，平台旧内容清空，Redis 所属键保留引用以供既有清理流程删除；不会恢复已经过期或失效的样例。再次采集后适用永久样例行为。
- 导出范围仅为全部字典、指定数据源、勾选对象。移除分类范围和请求字段 `categoryId`/`uncategorized`，普通目录分类筛选继续有效。旧导出请求去除退役字段，旧文件标记失效，清单不扩大；请重新生成文件。未知旧字段由 API 拒绝。
- 主分类保留完整路径，末级蓝色、上级灰色，长路径换行。移除备注弹窗和新建导出的重复标题；导出复选项共用 8px 间隔。读取权限测试的成功/错误信息紧随按钮，修改输入后清除旧结果。

## 管理端样例表格密度

管理端“当前样例”的普通数据行高为 30px，双行表头约 40px；保留字段名和中文名，压缩单元格上下留白。长值和换行值保持单行省略，通过原有悬浮提示查看完整内容；NULL 标签保持在同一行高内。此样式仅用于管理端样例表格。

## 结构定义和演示

MySQL 表通过只读 `SHOW CREATE TABLE` 获取定义，省略会随插入变化的自增运行计数，避免误判结构变化。PostgreSQL 根据当前元数据组合字段、默认值、标识/生成列、约束、外键及原生索引定义；序列根据配置参数显示 CREATE SEQUENCE，不采集运行计数。Oracle、SQL Server 提供已采集常规结构的参考定义。生成内容标注“根据当前结构生成”：分区、继承、权限、安全策略、物理存储及特殊索引/约束不保证完整，执行前须核对源库。结构详情仍要求 DDL_EXPORT 权限；此展示不扩展已有 DDL 导出转换器的支持范围。应用不会执行任何生成语句。

依据：[MySQL SHOW CREATE TABLE](https://dev.mysql.com/doc/refman/8.4/en/show-create-table.html)、[PostgreSQL 系统目录信息函数](https://www.postgresql.org/docs/18/functions-info.html)、[PostgreSQL CREATE TABLE](https://www.postgresql.org/docs/18/sql-createtable.html)。

独立合成 PostgreSQL 示例：`commerce.customers`、`orders`、`order_items`、`order_view`；外键 `fk_orders_customer` / `fk_items_order`；触发器 `trg_orders_updated_at`；函数 `fn_set_updated_at` / `fn_order_total`；存储过程 `sp_customer_order_summary`；序列 `seq_order_no` 以及明细标识列序列。产品账号只读，演示库通过普通增量同步进入字典。源库账号、端口、数据目录及测试报告仅记录在工作区 runtime。

## 验证

升级测试检查旧字段实际删除、业务资料与不可见标记保留、规则脱敏策略保留、旧样例及导出失效。时间推进测试验证采集一年后样例仍可读取；Redis 内容缺失不能成为空结果。另验证真实 MySQL/PostgreSQL 定义、各类示例对象和增量稳定性，以及不同窗口尺寸、125%/150% 原生缩放、中英文、深浅主题的界面。执行结果以本次 runtime 报告为准；Oracle/SQL Server 未因本次参考定义实现而宣称真实源验证通过。

本轮已执行：103 项 Java 测试、16 项前端单元测试、18 项 Edge 浏览器检查通过；8 项外部环境测试跳过。真实 SQLite 升级、MySQL 与 PostgreSQL 18 增量同步/样例/查询通过；PostgreSQL 生成定义已在独立演示库事务内执行并回滚。窗口宽度覆盖 390、1024、1366、1440、1920；原生缩放 125%/150% 通过 devicePixelRatio 核验。
