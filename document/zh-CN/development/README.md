# P1 基础工程

[English](../../en/development/README.md) · [设计首页](../design/README.md) · [API 契约](api.md)

本页保留对应阶段的历史实现与测试范围。当前 1.0.0、正式 V1 和集中验收结果见 [P6 交付记录](p6.md)；本页旧迁移和未运行措辞不表示当前状态。

当前阶段为 [P5 字典和 DDL 导出](p5.md)，P1–P4 为历史阶段记录。
[P4](p4.md) 的样例、调度与查询和 [P3](p3.md) 的资料、分类与权限继续有效；当前行为以 P5 与 API 契约为准。

[P2 数据源与结构](p2.md)，该文档补充采集、密钥、迁移和验证边界；下文保留 P1 基础工程记录。

P1 提供可运行的 Java/Vue 基础工程：会话认证、管理员用户与角色 CRUD、双入口布局、中英文和深浅色主题、五库迁移目录，以及隔离的本地初始化和验证工具。结构采集、资源级授权、分类、搜索、样例、查询和导出继续按 P2–P6 实现；查看端目前明确显示功能待开放。

## 工程入口

```text
develop/
  api/idict/
    pom.xml
    idict-common/      # 响应、分页、错误码和基础校验
    idict-contract/    # API 请求响应；同步与删除数据源命令契约
    idict-spi/         # 中立数据库类型、对象身份和只读采集接口
    idict-infra/       # MyBatis Mapper、平台实体、时间处理
    idict-core/        # 账户、角色、事务、发号和审计
    idict-connector/   # 方言标识符引用；P2 补采集适配
    idict-framework/   # 数据源、迁移保护、系统时钟、单实例锁
    idict-api/         # 控制器、鉴权、CSRF、错误本地化
    idict-starter/     # 装配、配置、迁移和集成测试
  web/idict/
    src/app/          # 路由、布局、应用装配与主题
    src/modules/      # auth、identity、catalog；public 入口
    src/shared/       # HTTP、消息、偏好、表单保护和 UI
    tests/            # 单元与浏览器测试
    packages/         # 从 iJob 复用的 MIT UI directives
tools/
  dev/init.py         # 注册环境并生成独立初始化凭据
  dev/check.py        # 格式、结构、前端、Java 和打包检查
  dev/structure.py    # 模块方向、迁移结构与源码边界
  docs/check.py       # 双语设计和链接检查
```

固定版本见[工具链清单](../../reference/toolchain.json)。验证使用 JDK 21.0.10、Maven 3.9.11、Node 24.14.1、pnpm 11.25.0、Python 3；Java 使用 google-java-format 1.24.0 的 AOSP 格式。工具可执行文件的本机路径只记录在环境目录。

## 初始化与启动

在仓库根目录运行：

```sh
python tools/dev/init.py --env local-dev --port 8080
```

工具先登记资源，再创建源码树外的 `../runtime/local-dev/`。已有数据库或初始化凭据时拒绝覆盖。初始登录名为 `administrator`，随机密码只写入 `secrets/bootstrap.properties`，终端不打印；Windows 限制 secrets 目录 ACL，其他系统设置目录与文件权限。数据库由应用首次启动迁移创建，不使用 iJob 或 iDictionary 的账号和数据库。

在环境的 `config/toolchain.json` 配置工具位置；不提交本机路径：

```json
{
  "java": "<Java 21 executable>",
  "maven": "<Maven executable>",
  "pnpm": "<pnpm executable>",
  "java_formatter": "<google-java-format-1.24.0-all-deps.jar>",
  "maven_settings": "<optional environment-owned Maven settings.xml>"
}
```

`java/maven/pnpm` 可省略并使用 PATH；`maven_settings` 无需镜像时省略。格式工具路径必须提供。本次环境 Maven Central 下载遇到 HTTP 403，镜像仅配置在环境的 settings.xml，产品 POM 不绑定私人或本机仓库。

```sh
python tools/dev/check.py --env local-dev
java -jar develop/api/idict/idict-starter/target/idict-starter-1.0.0.jar --spring.config.additional-location=file:<absolute-runtime-path>/config/application.properties
```

检查工具先验证前端，再将 dist 放入 Maven 的生成目录，执行测试和打包；得到的单个 JAR 包含前端，可访问 `http://127.0.0.1:8080`，路由刷新也由后端处理。首次启动必须提供初始化配置；已存在用户时不会重设账号或密码。初始化完成后可将 secrets 文件中的 `idict.bootstrap.enabled` 设为 false，并删除其中的 username/password 行；保留文件及配置引用即可。

开发时可分别启动 Java 与 Vite，在 `develop/web/idict` 执行 `pnpm dev`。默认 Vite 端口 5173、代理后端 8080；使用 `IDICT_WEB_PORT`、`IDICT_API_URL` 覆盖。默认只监听回环地址。对外部署时显式配置绑定地址和 HTTPS，启用 `IDICT_COOKIE_SECURE=true`。

## 后端和平台库约定

认证采用 Servlet HttpSession，适合固定单实例且会话重启失效的范围；保留 iJob 的分层和接口规范，不复制集群认证设施。浏览器仅持有 HttpOnly/SameSite=Strict Cookie，CSRF token 在内存中；登录更换会话，写操作校验 CSRF。密码采用 BCrypt，至少 12 字符且 UTF-8 不超过 72 字节，不进入 DTO 返回值或日志。失败登录有有界的本机限流。

每次请求重新校验用户启用状态、认证版本和角色。用户修改会撤销其现有会话；角色启停在下次请求生效。用户和角色写事务在单实例内串行，锁覆盖提交，避免并发删除最后一个管理员。系统管理员角色不可修改或删除；普通角色仍被引用时不能删除。删除批次必须全部成功，否则回滚。管理员 CRUD 提交后单独记录不含内容正文的审计，审计失败不重试已提交业务。

平台表为 `ifd_id_alloc/ifd_user/ifd_role/ifd_user_role/ifd_audit_log`，迁移从每个方言的 `db/release/<vendor>/V1__foundation.sql` 开始。P0 的其余逻辑表随业务阶段增补，不预建空实现。使用逐实体发号、ID/revision 字符串、乐观修订校验和有上限分页。默认池大小 1；SQLite 每个连接启用外键。迁移前核对实际 JDBC 产品与配置方言，所有迁移只作用于平台连接。

| 平台 | 配置值 | P1 验证与驱动 |
| --- | --- | --- |
| SQLite | sqlite | 3.49.1.0 驱动；空库迁移、CRUD、约束、分页、事务回滚、时间和重启验证 |
| MySQL | mysql | 迁移与 Mapper 方言已组织；需自行提供 Connector/J，真实数据库测试留至 P6 |
| Oracle | oracle | 迁移与 Mapper 方言已组织；需自行提供 Java 21 兼容的 Oracle JDBC，真实数据库测试留至 P6 |
| SQL Server | sqlserver | 包含 mssql-jdbc 13.4.0.jre11；真实数据库测试留至 P6 |
| PostgreSQL | postgresql | 包含 postgresql 42.7.13；真实数据库测试留至 P6 |

服务器库配置使用 `IDICT_PLATFORM_DB` 与 `IDICT_JDBC_URL/USERNAME/PASSWORD`，或同名对应的 Spring 外部配置。MySQL/Oracle 驱动不随本地 JAR 再分发，放入环境自有 drivers 目录，以 `java -Dloader.path=<absolute-driver-directory> -jar ...` 加载；ZIP 布局使用 PropertiesLauncher。五库脚本结构检查不是五库兼容性验收。SQLite、MySQL、Oracle、SQL Server、PostgreSQL 的完整真实矩阵仍在 P6。

## 前端约定

Pinia 保存登录上下文和本机语言/主题；TanStack Query 管理列表、详情与统计。跨账号切换清空服务器缓存。密码写入直接调用 HTTP，不放入查询缓存或 localStorage，不自动重试。编辑抽屉提供语言与主题切换，保留表单；离开前确认未保存修改。服务器本地时间字符串直接展示，不调用 Date 做时区换算。

管理端提供概览、用户与角色；查看端为独立布局。P1 只校验系统管理员与已登录用户的边界，不提前宣称库/表资源授权已完成。自定义角色在 P1 仅维护基本信息，不会凭名称获得管理权限。

## 验证和后续衔接

`python tools/dev/check.py --env <env-id>` 的报告位于 `../runtime/<env-id>/runs/verify-001/reports/`，包括日志、JUnit、依赖清单和 gate.json。可用 `--run` 指定另一个运行目录；`--format` 主动修复 Java 格式。源码树不保存测试数据库、账号、截图或报告。

浏览器测试以真实后端运行；先设置 `IDICT_REPORT_ROOT`、`IDICT_CREDENTIAL_FILE` 和 `IDICT_WEB_URL`，再在前端目录运行 `pnpm test:e2e`。当前使用已安装的 Microsoft Edge；测试只用环境账号创建临时合成资料，成功后删除。失败时按环境登记检查残留，不清空数据库。禁用含凭据的 trace/video。

P1 记录：9 项 Java 集成测试、4 项前端单元测试，以及 2 项真实浏览器测试；类型、Lint、格式、模块边界、双语消息键和占位符、依赖锁文件安装与生产打包检查。AC01 已通过；AC02 只完成 SQLite；AC22、AC23 和 AC30 完成本阶段的时间/语言/双入口部分，其余在后续阶段验证。全量验收状态以[设计验收清单](../design/acceptance.md)和环境证据共同判断。

P2 从数据源管理和四库只读元数据采集进入。只实现单一增量命令；首次导入同样执行增量。已固定空的同步请求和绑定删除预览 token 的数据源删除契约，未知字段拒绝。P1 没有开放这些业务接口，P2 实现数据源整组删除和差异合并后再验收。

