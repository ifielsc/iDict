# 系统架构

[English](../../en/design/architecture.md) · [设计首页](README.md)

iDict 使用单进程模块化单体、一个 Vue 工程和管理员及普通用户两套入口。数据库适配隔离四类来源差异，平台存储独立选择五种数据库之一。业务设计对应 D01、D02、D11、D12、D13、D14。

## 运行边界

| 连接或存储 | 用途 | 约束 |
| --- | --- | --- |
| 平台数据库 | 账号、权限、当前元数据、规则、计划、记录等 | 应用有正常 CRUD 和迁移权限；每次部署仅使用一种平台库 |
| 结构连接 | 读取目录、表字段、约束、定义等 | 只读，不执行平台迁移，不执行写回 |
| 样例连接 | 抽取样例及受控查询 | 仅账号可独立配置，地址和对象与结构连接相同；任何失败不得回退到平台库 |
| 样例存储 | 当前样例正文 | 平台数据库或 Redis 二选一；平台库保留当前索引和状态 |
| 文件存储 | 附件、导出文件、差异日志 | 源码目录外；附件及导出下载经过鉴权 |

SQLite 仅作为平台存储；MySQL、Oracle、SQL Server、PostgreSQL 同时是平台选项、采集来源及 DDL 导出目标。样例和查询与结构连接使用同一类型、地址和对象，仅账号可独立配置。一次查询仅连接一个数据源。

## Maven 模块

| 模块 | 直接内部依赖 | 职责 |
| --- | --- | --- |
| idict-common | 无 | 通用响应、异常、分页及基础工具 |
| idict-contract | common | 管理请求、DTO、稳定枚举 |
| idict-spi | common | 数据库适配接口及内部元数据模型，不引用管理 DTO |
| idict-infra | common、contract、spi | 平台 Entity/Mapper、连接配置存储、样例和文件存储 |
| idict-core | common、contract、spi、infra | 业务服务、权限、同步、分类、查询、导出、简单调度 |
| idict-connector | common、spi | 四库结构读取、样例 SQL、查询执行适配、DDL 方言 |
| idict-framework | common、spi、infra | MyBatis、认证技术配置、线程池、调度器和监控配置 |
| idict-api | common、contract、core | Controller、边界校验、接口鉴权和审计入口 |
| idict-starter | api、core、connector、framework、infra | 应用启动、装配、平台数据库迁移 |

starter 装配 SPI 实现。core 通过接口使用 connector，不依赖具体实现；connector 不引用 core/infra，不读取平台账号和权限表。framework 负责技术配置，业务授权由 core 执行。导出文档渲染和计划调度分包放在 core，初始化脚本位于 tools/setup。

```text
develop/api/idict/
  pom.xml
  idict-common/       idict-contract/      idict-spi/
  idict-infra/        idict-core/          idict-connector/
  idict-framework/    idict-api/           idict-starter/

develop/web/idict/src/
  app/               # 两套布局、路由、运行环境
  modules/           # datasource/catalog/category/sample/query/sync/export/search/security
  shared/            # api/auth/forms/ui/theme/i18n/time
  assets/
```

Java 根包 `com.ifielsc.idict`；Maven groupId `com.ifielsc`；产品版本 `1.0.0`。具体依赖版本在 P1 固定。基础分层使用 iJob 的 CRUD 和 DTO 规范，迁移库和数据不复用其他项目。

## 前端入口和状态

`/admin` 提供连接、规则、分类、人工资料、计划、任务记录、用户和权限管理。`/portal` 默认提供搜索及只读详情，通过动作权限开放样例、查询和导出。两者共享登录会话、基础组件和 API 契约；管理员权限不能仅依赖路由入口。

Pinia 管理主题、语言及页面状态；TanStack Query 管理服务器状态。用户变更、退出及授权更新使相关缓存失效，缓存键包含会话身份。秘密不进入持久客户端状态；提交写请求不自动重试。状态更新采用普通轮询。

## 同步和存储接口

SPI 按能力拆分结构枚举与详情读取、样例 SQL、受控查询执行、DDL 生成。结果同时携带原始类型、统一类型和采集状态。未知类型保存原文及 UNKNOWN 标识，不悄悄映射成其他业务类型。

应用内部持有每个数据源的运行互斥对象和有界执行池。仅本进程负责执行，不提供集群协调。元数据和样例任务互斥；查询、导出与同步的冲突行为由[同步契约](synchronization-and-tasks.md)决定。

## 导出和搜索

文档导出先生成权限过滤后的公共字典模型，再渲染 xlsx/docx/pdf；分类层级、未分类节点、图片和语言由同一模型提供。样例默认不随文档导出，显式包含时还需 SAMPLE_READ。

DDL 导出支持四类目标类型。同类型优先保留原生定义，跨类型按结构或 SQL 语法树转换。每个对象返回可转换、有差异或不支持的结果；不能把原 SQL 换个目标标签视作成功。表的类型精度、约束和默认值，以及视图中的数据库专有语法，需要目标库测试。默认不生成 DROP 语句，也不执行导出的 SQL。程序对象本期只要求采集和原生定义导出。

全局搜索使用平台库中的当前元数据与人工备注，先应用权限，再分页和统计；搜索字段需使用 EXISTS 或去重策略，避免字段匹配导致重复表记录。首版不引入独立搜索服务。

## 复用边界

iJob 的响应、认证接入、审计、加密、分页、格式、模块边界和交互组件按依赖审查后迁入。固定角色枚举替换为可配置角色；集群、UTC、多阶段任务运行协议及历史迁移不迁入。

iDictionary 的采集 SQL、分类思路和导出模型作为参考，逐项验证。旧全量同步模式不迁入；同步只做增量合并，普通同步保留人工资料。完全重建必须删除整个数据源及关联资料再重新添加。内存样例缓存不能作为持久化；直接执行 SQL 和未完成 DDL 工厂需要重写。P0 不引入外部库或随包驱动；许可在实际引入时登记。
