# 工作区和环境

源码维护在 `iDict-repo/`。本机工具和运行环境位于同级目录，产品仓库内不写个人绝对路径。

```text
<workspace>/
  AGENTS.md
  iDict-repo/
  tooling/
  runtime/<env-id>/
    resources.md
    environment.yaml
    config/
    secrets/
    data/
    runs/<run-id>/reports/
    runs/<run-id>/temp/
```

创建测试数据库、账号、端口或 Redis 服务前，记录用途、数据库类型、目标身份、数据位置和秘密文件引用。不要隐式复用 iJob、iDictionary 或旧环境的连接及服务。只读工具和依赖缓存可共享。

真实密码、密钥和含秘密的完整配置放在 `secrets/`；资源清单只引用文件，不包含秘密。日志、测试报告和导出验证文件保存在本轮 `runs/` 目录。旧环境不属于默认清理范围。

P0 仅需要文档检查环境：登记 `resources_created: false`，无需创建数据库、账号、端口或外部服务。文档检查不等于后端编译、数据库验收或浏览器验收。

部署服务器和 JVM 使用一致的系统本地时间。平台写入时间由应用产生，避免远端平台数据库的系统时区不同造成偏差。每套测试环境记录系统时间配置，不继承 iJob 的 UTC 转换约定。
