# P1/P2/P3 API 契约

[English](../../en/development/api.md) · [开发首页](README.md) · [设计首页](../design/README.md)

所有业务响应为 JSON。成功返回 `{ "code": "OK", "data": ... }`；失败返回稳定的 `code/messageKey/messageArgs/displayMessage/traceId`，HTTP 状态与错误类型一致。通过 Accept-Language 选择 zh-CN/en，默认中文。ID 和 revision 必须是十进制字符串；数量、分页和布尔值保留 JSON 原类型。

2026-11-21权限契约更新：本文出现的USER_MANAGE、AUDIT_READ、ANNOTATION_EDIT、CATEGORY_MANAGE、DATASOURCE_MANAGE、SYNC_EXECUTE、RULE_MANAGE均为内部操作标识，统一要求系统管理员身份，不再接受普通角色授权。对外globalActions、managementActions和资源actions统一返回SYSTEM_MANAGE管理能力。用户/本人资料请求locale改为可选：创建缺省zh-CN，更新缺省保留；界面不提交该字段，顶部切换使用/auth/preferences。

## 会话

| 方法与路径 | 权限及行为 |
| --- | --- |
| GET /api/auth/session | 匿名可用；建立会话，返回 csrfToken 和可空 user |
| POST /api/auth/login | 匿名可用但需要 CSRF；loginName/password；成功更换会话和 token |
| POST /api/auth/logout | 登录 + CSRF；销毁会话 |
| GET /api/auth/me | 返回当前用户及 systemAdmin、roleCodes、locale |
| PUT /api/auth/preferences | 登录 + CSRF；仅接受 locale=zh-CN/en |
| GET /api/system | 登录；版本、平台类型、系统本地时间、catalogAvailable=true |

所有非安全方法使用 `X-Idict-CSRF` 请求头。会话闲置超时默认 1 天（24 小时），由 server.servlet.session.timeout 配置。没有默认密码、匿名注册或源码内置账号。禁用账号、修改密码或角色分配导致认证版本变化，旧会话在下一次请求失效。

## 管理 CRUD

概览只读汇总：GET /api/admin/overview，仅系统管理员。统计口径、来源选择和任务摘要见[管理端概览](overview.md)。不连接源库或读取样例值。

下面的 `{collection}` 为 users 或 roles，均要求 USER_MANAGE/GLOBAL；系统管理员直接通过，写操作还要求 CSRF。

| 方法与路径 | 名称与结果 |
| --- | --- |
| GET /api/admin/{collection} | queryPage；pageNo 默认 1，pageSize 默认 20，最大 100；keywords 最长 128 |
| GET /api/admin/{collection}/{id} | getDetail；返回 DTO，不包含密码或哈希 |
| POST /api/admin/{collection} | create；201、Location、data.id |
| PUT /api/admin/{collection}/{id} | update；携带最新 revision，成功返回 data=null |
| DELETE /api/admin/{collection}/{id} | delete；成功返回 data=null |
| DELETE /api/admin/{collection} | deleteBatch；body 为 ids 字符串数组，1–100 个且不能重复 |

分页结构为 `list/total/pageNo/pageSize`。查询使用绑定参数和转义 LIKE 通配符；结果按 ID 稳定排序。创建失败不分配持久记录；更新 revision 不匹配返回 CONFLICT；批次任何一项失败回滚全部。

用户请求字段：loginName、password、enabled、locale、roleIds、revision，以及displayName、department、phone、email、remark。登录名规范化为小写，创建后不可修改。创建必须设置密码；更新password只接受缺省/null，密码修改使用独立命令。enabled必须显式给出true/false；roleIds必须提供，可为空数组。角色ID不存在或停用时不能新增分配。资料长度和清空语义见[用户与角色管理](identity-management.md)。GET用户列表额外接受enabled与roleId筛选；keywords仅覆盖账号、显示名称、部门。

角色请求字段：code、name、enabled、revision。code 为 3–64 位大写字母/数字/下划线，以字母开头，创建后不可修改；name 最长 128 且不能为空。systemAdmin 由系统决定，不接受客户端设置。未知 JSON 字段统一返回 BAD_REQUEST。

## 错误与后续命令

基础错误码包括 BAD_REQUEST、INVALID_PASSWORD、INVALID_CREDENTIALS、UNAUTHENTICATED、FORBIDDEN、CSRF_INVALID、NOT_FOUND、CONFLICT、LAST_ADMIN、BUILTIN_ROLE、LOGIN_THROTTLED、INTERNAL_ERROR。程序判断 code，界面按消息键渲染；未知异常只显示通用消息和追踪编号。

P2 SynchronizeRequest 只接受空对象 `{}`，拒绝 mode/full/clearBeforeSync。DeleteSourceRequest 只接受 confirmationToken。同步不支持全量或独立结构清空。

## 数据源与结构（P2）

P3 已接入动作授权：数据源配置 CRUD/测试/删除预览要求 DATASOURCE_MANAGE（创建为 GLOBAL，其余可为对应 DATASOURCE）；列表在分页前筛选可管理源。同步和执行记录要求 SYNC_EXECUTE。结构列表/详情按 RESOURCE_READ 筛选，完整定义另需 DDL_EXPORT。写操作均要求 CSRF。

| 方法与路径 | 行为 |
| --- | --- |
| GET /api/datasources | 分页查询，pageNo/pageSize/keywords 同管理 CRUD |
| GET /api/datasources/{id} | 返回配置、revision、credentialConfigured、对象数量和最近同步时间 |
| POST /api/datasources | 创建，201 + Location + data.id |
| PUT /api/datasources/{id} | 配置更新，必须携带 revision |
| POST /api/datasources/test | GLOBAL/DATASOURCE_MANAGE；接收与创建相同的配置字段，测试未保存的新连接；200 + data=null |
| POST /api/datasources/{id}/test | DATASOURCE_MANAGE；无 body 时检查已保存连接；携带配置字段及 revision 时测试编辑草稿；200 + data=null |
| POST /api/datasources/{id}/sync | body={}；202 + Location + data.taskId |
| GET /api/datasources/{id}/objects | 分页；可选 kind、keywords（对象名、字段名及有效备注） |
| GET /api/catalog/objects/{id} | summary + structure + note + columnNotes + attachments + category + actions；按动作限制定义和敏感表达式 |
| GET /api/datasources/{id}/tasks | 分页执行记录，最新在前 |
| GET /api/task-runs/{id} | 状态、时间、计数、errorCode/warningCode |
| GET /api/task-runs/{id}/differences | 差异列表；文件不可用返回 DIFF_LOG_UNAVAILABLE |
| GET /api/datasources/{id}/delete-summary | 删除范围数量、revision 与五分钟一次性 confirmationToken |
| DELETE /api/datasources/{id} | token 确认整源删除；返回 deleted、cleanupComplete、warningCode |

配置请求字段为 name、enabled、databaseType、host、port、databaseName、schemaName、username、credentialAction、password、tls、revision。databaseType=MYSQL/POSTGRESQL/ORACLE/SQLSERVER；enabled/tls 必须显式传布尔值。KEEP/CLEAR 时 password 只能缺省/null；REPLACE 必须非空。创建不接受 KEEP，更新不接受类型或数据库变化。主机与数据库名称接受受限字符，不接受 JDBC URL/连接属性。Schema 保留大小写。

连接草稿测试沿用配置校验、CSRF 和只读连接适配器，检查完整目录读取但不分配 ID、不保存连接/密码、不创建任务或合并元数据。新连接测试不接受 KEEP；编辑测试在对应源互斥锁内校验 revision 和不可变类型/数据库，KEEP 读取该源已保存密码，REPLACE/CLEAR 仅改变本次测试所用凭据。测试成功不表示账号没有写权限；数据库端仍须配置只读账号。页面修改草稿后清除旧测试结果。

新增错误码为 SOURCE_BUSY、SOURCE_DISABLED、SOURCE_CONNECTION_FAILED、SOURCE_PERMISSION_DENIED、SOURCE_CHANGED、SOURCE_LIMIT_EXCEEDED、SOURCE_DRIVER_MISSING、SOURCE_UNSUPPORTED、CREDENTIAL_KEY_UNAVAILABLE、DELETE_PREVIEW_EXPIRED、DIFF_LOG_UNAVAILABLE。任务/删除警告为 DIFF_LOG_WRITE_FAILED、SERVICE_INTERRUPTED、EXTERNAL_CLEANUP_FAILED。只有已证明完整的采集才可合并，具体适配和限制见 [P2 说明](p2.md)。

## 人工资料、分类与资源权限（P3）

会话 user 增加 policyVersion、globalActions、managementActions。受保护响应提供 X-Idict-Policy 和 Cache-Control: no-store。P3 以同对象 RESOURCE_READ 作为 ANNOTATION_EDIT / DDL_EXPORT 等动作前提；不可读对象或附件返回 NOT_FOUND。

| 方法与路径 | 行为 |
| --- | --- |
| GET /api/catalog/sources | 安全查看源 DTO：名称、类型、Schema 标识、可见数量及动作，不含连接配置 |
| GET /api/catalog/search | pageNo/pageSize/keywords；可选 sourceId/kind/categoryId/uncategorized/includeDescendants（默认 false）；权限先于分页及总数 |
| GET /api/catalog/kinds | 可选 sourceId/keywords/categoryId/uncategorized/includeDescendants（默认 false）；返回 objectType/objectCount，统计整个可见范围，不受列表分页影响；分类和字段解析匹配语义与 search 一致，仅返回非零类型，不泄漏被拒绝对象 |
| PUT /api/catalog/objects/{id}/note | ANNOTATION_EDIT + RESOURCE_READ；表/视图人工资料 |
| PUT /api/catalog/objects/{id}/columns/{key}/note | 同上；key 为详情 columnNotes 中 columnKey |
| POST /api/catalog/objects/{id}/attachments | 同上；multipart 的 file 字段；201 + Location + 附件 DTO |
| GET /api/attachments/{id} | 当前归属对象 RESOURCE_READ；返回 PNG/JPEG 字节，no-store |
| DELETE /api/attachments/{id} | ANNOTATION_EDIT + RESOURCE_READ；返回 deleted/cleanupComplete/warningCode |
| GET /api/datasources/{sourceId}/categories | 可见分类及父节点/计数；manage=true 另需 CATEGORY_MANAGE 或 RULE_MANAGE；可选 keywords |
| GET/POST /api/datasources/{sourceId}/categories | POST 创建需要 CATEGORY_MANAGE，201 + Location + id |
| GET/PUT/DELETE /api/datasources/{sourceId}/categories/{id} | 管理详情/修改/删除；修改提交 revision，删除 query 参数 revision |
| PUT /api/catalog/objects/{id}/category | CATEGORY_MANAGE + RESOURCE_READ；categoryId/null、origin=MANUAL/RULE、revision/null |
| GET/POST /api/datasources/{sourceId}/rules | RULE_MANAGE；有界列表/创建，201 + Location + id |
| GET/PUT/DELETE /api/datasources/{sourceId}/rules/{id} | RULE_MANAGE；修订与分类 CRUD 一致 |
| POST /api/datasources/{sourceId}/rules/preview | RULE_MANAGE；返回 revision 和可见对象的规则计划 |
| POST /api/datasources/{sourceId}/rules/apply | RULE_MANAGE + CATEGORY_MANAGE；body={revision}，同计划函数再次验证 |
| GET/POST /api/admin/roles/{roleId}/grants | USER_MANAGE；有界角色授权列表/创建，201 + Location + id |
| GET/PUT/DELETE /api/admin/roles/{roleId}/grants/{id} | USER_MANAGE；修订并发控制，范围身份不可通过更新改变 |
| GET /api/admin/permissions/targets | USER_MANAGE；可供授权的源/Schema/对象安全标识列表 |
| GET /api/admin/permissions/preview | USER_MANAGE；userId/action，资源动作需 objectId；管理动作可选 sourceId；返回 allowed/reason/matching/readMatching |

note 字段为 commentMode、commentOverride、description、updateFrequency、businessUpdatedAt、revision。INHERIT 的 commentOverride 必须 null，OVERRIDE 必须字符串（允许空）；首次 revision 为 null，已有记录必须最新十进制修订。字段 note 不接受频率或业务时间。category 字段为 parentId/null、name、sortOrder、revision；rule 为 name、priority、enabled、condition、categoryId、revision；grant 为 action、effect、scopeType、sourceId/null、schemaKey/null、resourceKey/null、revision。字段缺省、null 和空值的边界及支持范围见 [P3](p3.md)。

U1–U6 对字段 note 增加双列形式：OVERRIDE 可用 fieldLabel 和 fieldRemark 两个非 null 字符串代替旧 commentOverride，不能同时提供两种形式；任一或两者均可为空。INHERIT 不提交覆盖值。响应同时提供源原文、源解析结果和有效双列值。对象 note 保持上一段契约；完整兼容、解析规则及上限见[字段资料增量契约](ui-optimization.md)。

新增稳定错误码：INVALID_DESCRIPTION、INVALID_ATTACHMENT、ATTACHMENT_STORAGE_FAILED、CATEGORY_INVALID、RULE_INVALID。并发/过期规则预览返回 CONFLICT，源互斥冲突返回 SOURCE_BUSY。前端自身拒绝旧权限代际的响应时显示 AUTHORIZATION_CHANGED。图片响应是业务 JSON 约定的明确二进制例外。

## 样例、调度和查询（P4）

| 方法与路径 | 行为 |
| --- | --- |
| GET/PUT /api/datasources/{id}/sample-config | DATASOURCE_MANAGE；连接、存储及 revision，更新返回 cleanupComplete/warningCode |
| GET/POST /api/datasources/{id}/sample-rules | RULE_MANAGE；列表/创建，201 + Location + data.id |
| GET/PUT/DELETE /api/datasources/{id}/sample-rules/{ruleId} | RULE_MANAGE；详情/带 revision 更新或删除 |
| POST /api/datasources/{id}/sample-rules/preview | RULE_MANAGE；已保存规则的当前可读对象命中 |
| GET /api/catalog/objects/{id}/sample | SAMPLE_READ + RESOURCE_READ；status、sampledAt、errorCode、result |
| POST /api/datasources/{id}/samples/sync | SYNC_EXECUTE；body={}，202 + Location + taskId |
| POST /api/datasources/{id}/queries | 每个依赖对象 QUERY_EXECUTE + RESOURCE_READ；同步返回 typed result |
| DELETE /api/datasources/{id}/queries/{requestId} | 同用户同源取消；无匹配运行返回 NOT_FOUND |
| GET/POST /api/datasources/{id}/schedules | SYNC_EXECUTE；列表/创建，201 + Location + data.id |
| GET/PUT/DELETE /api/datasources/{id}/schedules/{scheduleId} | SYNC_EXECUTE；详情/带 revision 更新或删除 |
| POST /api/datasources/{id}/schedules/preview | SYNC_EXECUTE；body={cron}，返回未来五次服务器本地时间 |

读取配置字段：accountMode=INHERIT/SEPARATE, storeType=PLATFORM/REDIS, revision, sourceRevision; SEPARATE: username, credentialAction=KEEP/REPLACE/CLEAR, password. 未知字段（包括旧地址、映射字段）拒绝。GET 返回只读的结构连接摘要；状态可为 RECONFIGURE。

```json
{
  "requestId": "acb0d0c9-7190-4e11-8e19-89367d244f52",
  "sql": "SELECT id, amount FROM orders WHERE id = ?",
  "parameters": [
    {
      "type": "INTEGER",
      "value": "9007199254740993"
    }
  ],
  "maxRows": 100,
  "timeoutSeconds": 10
}
```

结果包含 columns（name/type）、rows（单元格 type/value/truncated）、truncated、truncationReason、elapsedMillis。业务值为字符串或 null，数值参数也不接受 JSON 数字。未知字段、全量/重置模式和额外时区均拒绝。规则 action、语法子集、错误码、权限前提、容量与验证限制见 [P4 说明](p4.md)。

## P5 导出

| 路径 | 契约 |
| --- | --- |
| POST /api/exports | 201 + Location；返回 ExportDTO。逐对象 RESOURCE_READ 与 DOCUMENT_EXPORT/DDL_EXPORT；三种文档格式不含样例。 |
| POST /api/exports/preview | 与创建同一请求体；校验范围与权限，返回 objectCount、packaged、sources（id/name/objectCount/tables/views）；不创建任务。 |
| GET /api/exports/objects | sourceId 必填；kind/keywords/format/pageNo/pageSize；仅返回该源授权可见表和视图，先过滤后分页。 |
| GET /api/exports | 当前用户最近 100 条未过期记录。 |
| GET /api/exports/{id} | 仅请求者可查看状态。 |
| GET /api/exports/{id}/download | 仅请求者；再次验证所有对象与版本；二进制附件，no-store。 |

body 每次限定一个实际数据源，拒绝 allSources=true。sourceId 表示导出该源全部授权可见表/视图；objectIds 表示显式对象，可同时指定 sourceId 约束来源，所有对象必须同源且与 sourceId 一致。兼容仅 objectIds 的单源请求。format=XLSX/DOCX/PDF/DDL、locale=zh-CN/en 必填。XLSX/DOCX/PDF 的 includeSamples 允许缺省/false、拒绝 true；始终直接下载对应格式的一份文件，忽略 packageFiles 的打包偏好，超过 200 对象也不分包。DDL 需要 includeSamples=false、ddlMode=NATIVE/CONVERT，CONVERT 需要 targetType；NATIVE/CONVERT 的 targetSchema 均选填，缺省/null/空白表示对象名不带库名或模式前缀，非空去除首尾空白，不继承来源 Schema；文档拒绝 DDL 专属字段。DDL 直接返回一份 UTF-8 SQL，必要报告合并到文件头注释，不分包；preview.packaged=false，preview.ddl 返回生成计数、状态和对象级诊断，详见 [P5](p5.md)。历史跨源导出显示 INVALID 且不可下载，实际单源历史文件沿用原有下载校验。

1.1.0 新增 `oracleCharacterMode`：仅 `format=DDL`、`ddlMode=CONVERT`、`targetType=ORACLE` 可指定 `STANDARD` 或 `UNICODE`，缺省为 STANDARD。STANDARD 使用数据库字符集的 CHAR/VARCHAR2/CLOB，来源国家字符类型仍保留 NCHAR/NVARCHAR2/NCLOB；UNICODE 使用国家字符集兼容映射。其它组合拒绝该字段。完整类型和容量限制见[DDL 字段类型映射](../guide/ddl-types.md)。

DDL 报告保留 `issues` 明细，新增 `groups`：code、severity、message、sourceFamily、targetFamily、issues。同类风险汇总呈现，明细中的对象/字段以及 sourceType/targetType 不丢失；INFO 说明不计入 warningCount，警告数量仍按原始警告明细计算。旧报告缺少 groups 时前端兼容 issues 展示。

ExportDTO 包含 id、format、locale、status、startedAt、finishedAt、expiresAt、errorCode、objectCount、filename、fileSizeBytes、ddl。ddl 为新 DDL 任务的生成报告，其它格式/旧任务为 null。fileSizeBytes 在当前策略成功文档，以及 SUCCESS/SUCCESS_WITH_WARNINGS/PARTIAL_SUCCESS 的新 SQL 任务中提供最终字节数；其余为 null。旧策略 PDF/DOCX 显示 INVALID 且不可下载。时间是服务器本地字符串，未完成 finishedAt=null。错误码为 EXPORT_INVALID、EXPORT_STALE、EXPORT_BUSY、EXPORT_FAILED、EXPORT_INTERRUPTED、EXPORT_NO_SQL；状态与范围见 [P5 说明](p5.md)。

[字段中文名/备注双列及解析规则增量契约](ui-optimization.md)


普通用户可见（visibleToUsers）是表/视图级属性，默认 true，仍需正常授权。只有系统管理员可修改。false 对所有普通用户优先于整库、Schema 和单对象授权，统一排除目录、搜索、统计、详情、字段、附件、样例、查询和导出。管理员可维护隐藏对象。所有导出默认排除隐藏对象；只有管理员显式 includeHidden=true 才包含。修改可见性增加内容修订，使旧导出下载失效。

POST /api/datasources/{id}/sample-config/test: DATASOURCE_MANAGE; same request as PUT; returns checkedObjects/totalObjects, maximum 20 zero-row object checks.

[读取账号与可见性 / Reading accounts and visibility](read-accounts-and-visibility.md)

## 用户资料和密码命令

| 方法与路径 | 权限及请求 |
| --- | --- |
| GET /api/auth/profile | 登录；仅本人资料，不含管理备注 |
| PUT /api/auth/profile | 登录 + CSRF；displayName、phone、email、locale、revision |
| POST /api/auth/change-password | 登录 + CSRF；currentPassword、newPassword、confirmation |
| POST /api/admin/users/{id}/password | USER_MANAGE/GLOBAL + CSRF；newPassword、confirmation、revision；不接受本人目标 |

CurrentUser会话响应增加displayName。普通资料保存不使会话失效，密码或实际账号权限变化使旧会话失效。新增错误码：INVALID_PROFILE、CURRENT_PASSWORD_INCORRECT、PASSWORD_MISMATCH、PASSWORD_UNCHANGED、PASSWORD_CHANGE_THROTTLED。

## 批量资源授权

POST/PUT `/api/admin/roles/{roleId}/grants/batch`：系统管理员+CSRF。请求actions（1–5个唯一资源动作）、effect、scopeType、sourceId、schemaKey、resourceKey；PUT额外提供完整原始组originals（id/revision数组），POST不接受非空originals。响应created/removed/skipped。DELETE相同路径，请求体为完整组id/revision数组。组目标不可改，组成员或版本不符返回CONFLICT；任一校验或写入失败整体回滚。原单条接口保留，但仅五项资源动作可新增或编辑。

## 操作审计

系统管理员只读接口：`GET /api/admin/audits` 与 `GET /api/admin/audits/{id}`。列表接受 pageNo/pageSize、operator、action、result、sourceId、target、from/until；时间使用服务器本地 `yyyy-MM-dd HH:mm:ss`，结束秒包含在内，按 occurred_at/id 倒序，最多 100 条/页。旧事件缺失的上下文返回 null；页面显示未保存。没有修改、删除或导出接口。字段、事件和限速规则见[优化记录](optimization.md)。Word 引擎缺失返回 WORD_ENGINE_UNAVAILABLE，暂时文件读取失败返回 EXPORT_FAILED，不因暂时 IO 错误销毁有效文件。


审计分组参数 actionGroup：SECURITY、IDENTITY、SOURCE、COLLECTION、OUTPUT、OTHER；resultGroup：SUCCESS、ATTENTION、FAILED、OTHER。不传表示全部，未知分组返回 BAD_REQUEST，分组与原 action/result 条件取交集；target 匹配已保存的 targetName 或 sourceName。DTO 增加 targetKind（显示类型，旧事件可按稳定动作推导，不回填 targetType）和 resultGroup（显示分组）；原始名称、类型、编号和代码保持。具体界面与子孙分类语义见[六项收口](ui-refinement.md)。

## 第二轮优化的兼容增量

`GET /api/catalog/portal/sources/{sourceId}/objects/{resourceKey}` 按逻辑身份读取用户端对象；resourceKey 为 64 位小写十六进制摘要。复用按 ID 读取的登录、权限、隐藏对象与字段裁剪规则，错误返回 BAD_REQUEST、NOT_FOUND 或原授权错误；旧 `/api/catalog/portal/objects/{id}` 保留。

对象字段新增 `displayType`，用于完整源类型展示，rawType、length、precision、scale 不变。`businessUpdatedAt` 保持 String/null，自正式 V2 起接受最多 128 个 UTF-16 单元的单行描述文本，不再校验日期格式。DDL issues 新增可选 sourceType/targetType；旧报告可以缺省。具体行为和升级边界见[第二轮产品优化](product-optimization-2.md)。
