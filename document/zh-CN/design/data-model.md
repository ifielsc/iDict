# 当前数据模型

[English](../../en/design/data-model.md) · [设计首页](README.md)

模型对应 D02、D03、D04、D05、D06、D10、D12。平台保存当前采集结构、独立人工资料、权限和运行配置。差异只进入日志，不建立结构版本表。本节定义逻辑表和关键约束，实际五库 DDL 在 P1 起按功能分阶段实现。

## 对象身份

平台实体使用独立 Long ID，管理 API 将其作为字符串传输。同步按逻辑对象标识匹配，而不是按列表顺序或数据库内部 OID 匹配。

`resource_key` 是规范元组 `[sourceId,catalog,schema,objectType,objectName,routineSignature]` 的 SHA-256 小写十六进制值。元组采用固定字段顺序的 UTF-8 JSON 编码，null 与空串区分，不直接拼接字符串。适配器按照源库标识符规则产生比较用名称，同时保存原始名称；不能统一转小写。发生哈希匹配时仍核验元组一致。

表和视图的 routineSignature 为 null；重载例程包含用于区分身份的参数类型及所属包等信息。字段的 `column_key` 由 resource_key 与规范字段名称生成。同一数据源内同名同类型重建沿用人工资料和对象授权，重命名视为新身份。删除整个数据源后重新添加产生新的 sourceId，所有关联都重新开始。

人工说明、分类关联及对象授权引用 sourceId 和 resource_key，不以采集行 ID 为唯一关联。源端移除对象时，当前结构删除，人工资料暂留但不展示、不参与有效授权；同身份重现可关联。它们不是历史结构。删除整个数据源时这些资料全部删除。

## 数据源和当前结构

以下表默认具有 id；可修改配置具有 created_at、updated_at，全部使用系统本地时间。row_revision 只用于防止并发覆盖配置，不代表保留历史版本。

| 逻辑表 | 关键字段 | 约束及关系 |
| --- | --- | --- |
| ifd_datasource | name、enabled、catalog_scope、schema_scope、account_mode、sample_store、last_sync_at、row_revision | 每条记录代表一个逻辑业务库；目标换成另一业务库时新建数据源 |
| ifd_connection | source_id、purpose、db_type、host、port、database_name、username、credential_cipher、options | source_id + purpose 唯一；purpose 固定为 METADATA；平台连接不进入此表 |
| ifd_read_account | source_id, username, credential_cipher | 同源独立读取账号，无地址或映射字段 |
| ifd_meta_object | source_id、resource_key、原始定位字段、object_type、source_comment、definition_text、definition_status、structure_hash、source_properties | source_id + resource_key 唯一；只保存当前定义 |
| ifd_meta_column | object_id、column_key、name、ordinal、raw_type、normalized_type、length、precision、scale、nullable、default_expr、identity_expr、source_comment | object_id + column_key 唯一；保留生成列、时区及字符语义等属性 |
| ifd_meta_constraint | object_id、name、kind、expression、referenced_resource_key、update_rule、delete_rule | 主键、唯一、外键和 CHECK；名称为空时使用适配器生成的稳定比较键 |
| ifd_meta_constraint_column | constraint_id、ordinal、column_name、referenced_column_name | constraint_id + ordinal 唯一；保留复合约束顺序 |
| ifd_meta_index | object_id、name、unique_flag、method、predicate、source_properties | 普通、唯一、函数及过滤索引保留原始信息 |
| ifd_meta_index_column | index_id、ordinal、column_name、expression、direction、included_flag | index_id + ordinal 唯一；不能只存逗号列表 |
| ifd_meta_parameter | object_id、ordinal、name、mode、raw_type、default_expr | 例程参数及返回类型；支持函数重载 |
| ifd_meta_dependency | object_id、referenced_locator、dependency_kind | 记录当前已知依赖；未知或不可见的依赖显式标记 |

基础对象类型为 TABLE、VIEW、TRIGGER、FUNCTION、PROCEDURE。序列、物化视图、包和其他专有对象通过适配器能力扩展，不能因为没有统一字段就丢弃原文。定义状态区分 AVAILABLE、NOT_APPLICABLE、NO_PERMISSION、UNSUPPORTED；读取错误属于任务失败，不应伪装为无定义。授权不足时不覆盖已有有效定义。

## 人工资料和分类

| 逻辑表 | 关键字段 | 约束及关系 |
| --- | --- | --- |
| ifd_object_note | source_id、resource_key、comment_mode、comment_override、description、update_frequency、business_updated_at | source_id + resource_key 唯一；description 为受控富文本/Markdown 内容；business_updated_at 从正式 V2 起为可空 128 字符文本 |
| ifd_column_note | source_id、resource_key、column_key、comment_mode、comment_override、description | source_id + column_key 唯一 |
| ifd_attachment | source_id、owner_resource_key、storage_key、mime_type、size、original_name | 文件在运行目录；下载按归属对象鉴权，不提供公开物理路径 |
| ifd_category | source_id、parent_id、name、sort_order | 分类树最多四级；禁止环和跨数据源父子关系 |
| ifd_object_category | source_id、resource_key、category_id、assignment_origin | 每个对象一个主分类；origin 为 MANUAL 或 RULE |
| ifd_rule | source_id、kind、name、priority、enabled、condition_json、action_json | kind 为 CATEGORY 或 SAMPLE；仅当前配置，无历史规则表 |

comment_mode 为 INHERIT 或 OVERRIDE。INHERIT 展示源备注；OVERRIDE 展示人工文本，包括主动设置为空。Oracle 空串行为不能让空覆盖误变成继承；覆盖标志与内容分别保存。同步只写 source_comment，不修改人工记录。

U1–U6 补充：字段资料在 V6 增加 field_label_override、field_remark_override 和 field_pair_set；数据源级 ifd_comment_policy 保存 parse_type、parse_rule 及修订。INHERIT 按当前策略从原文派生中文名/备注，OVERRIDE 保存独立双列，已有长说明和扩展资料保留。规则调整固定旧人工覆盖并增加来源内容版本；全源删除清理规则。V7 修正历史导出编号 0 并保留关联。具体模型、接口、迁移和实际验证范围见[优化实施记录](../development/ui-optimization.md)。

更新时间分为业务更新时间、最近同步时间、样例采集时间和人工编辑时间，禁止相互代替。更新频率是业务说明，不自动成为 Cron。业务资料采用明确字段，不保留退役扩展属性。

分类规则使用结构化条件，支持名称、Schema、类型、备注及字段条件的 all/any/not 组合。按 priority 和规则 ID 稳定排序，首条命中生效；人工分类优先，规则只替换 RULE 结果。未命中进入虚拟“未分类”，不创建固定分类记录。移动子树校验移动后的最大深度。

## 权限和运行数据

| 逻辑表 | 关键字段 | 约束及关系 |
| --- | --- | --- |
| ifd_instance_guard | id=1 | V13 固定单行；非 SQLite 平台独立连接持有启动归属锁，无租约/心跳字段 |
| ifd_user | login_name、password_hash、enabled、locale、display_name、department、phone、email、remark | 登录名唯一；首次部署创建管理员，无通用默认密码 |
| ifd_role | code、name、enabled、system_admin | code 唯一；系统管理员是明确身份，其余角色可配置 |
| ifd_user_role | user_id、role_id | 联合唯一 |
| ifd_grant | role_id、action、effect、scope_type、source_id、schema_key、resource_key | ALLOW/DENY；按范围验证目标字段，整库授权不展开成表清单 |
| ifd_schedule | source_id、task_type、cron、enabled、row_revision | source_id + task_type 唯一；仅结构和样例同步；没有同步模式或时区字段 |
| ifd_task_run | source_id、task_type、trigger_type、requested_by、status、started_at、finished_at、total_count、success_count、failure_count、error_code、error_args、warning_code、diff_log_ref | 只存执行记录；无心跳、租约、恢复游标或取消标记 |
| ifd_sample | source_id、resource_key、store_type、schema_hash、rule_hash、sampled_at、row_count、status、payload_or_key | source_id + resource_key 唯一；覆盖当前样例，不追加历史快照 |
| ifd_export_file | requested_by、source_ids、resource_keys、format、locale、status、started_at、finished_at、error_code、storage_key、expires_at | 后台导出保存自身状态；下载再次鉴权；其中任一数据源删除时整个文件失效 |
| ifd_audit_log | actor_id、action、target_type、target_id、occurred_at、result_code、summary | 不保存凭据、查询结果或可恢复的完整结构 |
| ifd_setting | setting_key、value_json | setting_key 唯一；仅非秘密系统设置 |
| ifd_id_alloc | entity_key、next_value | 沿用逐表发号思路；具体实现五库验证后固定 |

角色和用户是全局资源；删除一个数据源只删除指向它的授权，不删除用户、角色或其他数据源的授权。其他数据源不能共享此数据源的 connection 行或附件归属。完整删除范围见[同步和任务](synchronization-and-tasks.md)。

## 五种平台数据库的类型约定

| 逻辑类型 | SQLite | MySQL | Oracle | SQL Server | PostgreSQL |
| --- | --- | --- | --- | --- | --- |
| Long ID | INTEGER | BIGINT | NUMBER(19,0) | BIGINT | BIGINT |
| 布尔值 | INTEGER 0/1 | TINYINT 0/1 | NUMBER(1) 0/1 | BIT | BOOLEAN |
| 本地日期时间 | 固定格式 TEXT | DATETIME | TIMESTAMP | DATETIME2 | TIMESTAMP WITHOUT TIME ZONE |
| 长 Unicode 文本/JSON | TEXT | LONGTEXT，Unicode 字符集 | NCLOB | NVARCHAR(MAX) | TEXT |

逻辑枚举保存稳定字符串；JSON 使用普通文本并在应用校验，首版不依赖数据库专有 JSON 查询。短文本长度、索引长度、字符集、精度与驱动绑定在迁移实现时按五库共同能力落实。配置唯一键以规范键实现，不依赖不同平台默认排序规则。

表结构子表可通过技术父 ID 外键级联，人工资料和对象授权不能外键级联到 meta_object。source_id 归属验证必须覆盖所有读写。SQL 参数绑定处理值，标识符通过适配器验证和引用。长整数、Decimal、二进制及带时区的源样例使用明确类型描述，不能因 JSON/JavaScript 转换丢失精度或源时间语义。



样例采集和受控查询使用同一结构源的类型、主机、端口、数据库、Schema、TLS 与原表/视图名称。INHERIT 使用结构账号，SEPARATE 只保存独立用户名与加密密码；不再配置独立地址或对象映射。账号可以相同。RECONFIGURE 只表示必须重新选择账号，不保留旧连接。读取失败不回退其他账号、对象或平台连接。

普通用户可见（visibleToUsers）是表/视图级属性，默认 true，仍需正常授权。只有系统管理员可修改。false 对所有普通用户优先于整库、Schema 和单对象授权，统一排除目录、搜索、统计、详情、字段、附件、样例、查询和导出。管理员可维护隐藏对象。所有导出默认排除隐藏对象；只有管理员显式 includeHidden=true 才包含。修改可见性增加内容修订，使旧导出下载失效。

V9 清理 owner/businessDomain JSON 字段、旧 SAMPLE 连接、映射表和 default_target_schema；新增 ifd_read_account 与 visible_to_users，connection_mode 改名 account_mode。详细迁移见[当前契约](../development/read-accounts-and-visibility.md)。
