# 开发指南

[English](../../en/development/README.md) · [设计首页](../design/README.md) · [API 契约](api.md)

iDict 1.1.0 的功能和安装方式见[使用指南](../guide/README.md)及[部署说明](../deployment/README.md)。开发者应先阅读[工程规范](../../standards/README.md)和[设计基线](../design/README.md)；已执行的验证范围集中记录于[1.0.0 验收记录](p6.md)及[1.1.0 发布验证](release-1.1.0.md)。

## 工程结构

```text
develop/api/idict/     # Java 21 / Maven / 9 modules
develop/web/idict/     # Vue 3 / TypeScript / Naive UI
develop/deployment/   # Native controllers, services and Docker
document/             # Chinese/English guides, design and API contracts
tools/dev/            # Isolated initialization and engineering checks
tools/docs/           # Documentation checks
tools/distribution/   # Release package assembly
```

九模块依赖方向见[架构](../design/architecture.md)。业务逻辑在 core，接口模型在 contract，数据库采集方言在 connector，平台持久化在 infra，控制器在 api；starter 负责装配。前端按 app/modules/shared 组织，跨模块通过显式 public 接口访问。

固定版本见[工具链清单](../../reference/toolchain.json)：Java 21、Maven 3.9.11、Node 24.14.1、pnpm 11.25.0、Python 3；Java 使用 google-java-format 1.24.0 的 AOSP 格式。本机工具路径、凭据、数据库和报告置于源码树外。

## 初始化与构建

在仓库根目录运行：

```sh
python tools/dev/init.py --env local-dev --port 8080
```

工具先登记 `../runtime/local-dev/`，再生成独立 SQLite 开发环境。已有数据库或初始化凭据时拒绝覆盖。开发环境初始用户名为 `administrator`，随机密码只保存到该环境的 `secrets/bootstrap.properties`。正式安装包的初始化流程见部署说明。

在环境的 `config/toolchain.json` 配置工具位置：

```json
{
  "java": "<Java 21 executable>",
  "maven": "<Maven executable>",
  "pnpm": "<pnpm executable>",
  "java_formatter": "<google-java-format-1.24.0-all-deps.jar>"
}
```

java、maven、pnpm 可省略并使用 PATH；格式工具路径必填。可选的 `maven_settings` 指向环境自己的 Maven settings.xml，不在 POM 写入本机镜像或私有路径。

```sh
python tools/dev/check.py --env local-dev --milestone 1.1.0
java -jar develop/api/idict/idict-starter/target/idict-starter-1.1.0.jar --spring.config.additional-location=file:<absolute-runtime-path>/config/application.properties
```

门禁执行前端检查、复制构建资源、测试并打包带前端的应用 JAR。首次登录后，将初始化文件中的 `idict.bootstrap.enabled` 设为 false 并删除用户名和密码项，保留文件及 import 配置。应用不会重置既有账号。上例是前台开发启动；长期部署使用安装包控制脚本或系统服务。

前后端分开调试时，在前端目录运行 `pnpm dev`。Vite 默认绑定本机 5173 并代理后端 8080，可用 `IDICT_WEB_PORT` 和 `IDICT_API_URL` 覆盖。对外部署应明确配置监听地址、HTTPS 和 `IDICT_COOKIE_SECURE=true`。

## 维护约定

- 永久单实例，源数据库只读，只保留当前元数据及样例，所有采集使用增量同步；删除整个数据源后重加才是完整重建。
- 五种平台使用 `db/release/<vendor>/V1__platform_baseline.sql` 安装基线。已发布 V1 不改写；1.1.0 新增业务更新时间文本 V2，新安装依次运行 V1、V2，已有 1.0.0 只追加 V2。平台迁移不作用于源连接。
- MySQL 与 Oracle 驱动由环境提供。外置驱动、连接密钥、运行数据和 Word 引擎路径均不进入仓库。
- API 每次请求复核账号、角色与资源权限；写请求验证 CSRF。按钮显示不能替代后端鉴权。
- 使用服务器本地时间；中文和英文成对维护，主题及语言切换保留草稿和业务位置。

## 验证与贡献

`python tools/docs/check.py` 检查文档链接、双语配对及需求覆盖。完整工程门禁写入环境的 `runs/<run-id>/reports/`，使用 `--run` 指定新的运行编号；`--format` 主动修复 Java 格式。测试结果区分执行、跳过和失败，不能用结构检查代替真实数据库验证。

浏览器测试使用 `IDICT_REPORT_ROOT`、`IDICT_CREDENTIAL_FILE`、`IDICT_WEB_URL`，在前端目录运行 `pnpm test:e2e`。仅连接登记的合成测试环境；失败后检查其资源，不清空业务数据库。测试账号、截图和运行报告不得提交。

功能契约按主题查阅：[结构采集](p2.md)、[资料与权限](p3.md)、[样例与查询](p4.md)、[导出](p5.md)、[当前验收范围](p6.md)。提交修改时同步对应语言、API 契约和适用验证；自有代码保留 MIT 头，第三方声明保留原始许可。

[1.1.0 发布验收](release-1.1.0.md)

GitHub 完整 CI 使用 Maven 依赖缓存，并通过 [GCS Central 镜像](https://maven-central.storage.googleapis.com/index.html) 获取公开构件，减少共享出口限流及重复下载。该镜像由 Google Cloud Storage 托管，但不是 Google 官方支持产品。`tools/ci/prepare.py` 在仓库外生成临时 settings，启用构件校验和失败即停止，并按固定 SHA-256 核对 google-java-format 1.24.0；不修改产品 POM、依赖版本或开发者的 Maven settings。镜像不可用时检查会失败，不能跳过产品测试或许可检查。
