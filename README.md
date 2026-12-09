# iDict

[English](README.en.md) · [官网](https://idict.ifielsc.com) · [下载 1.1.0](https://github.com/ifielsc/iDict/releases/tag/v1.1.0)

iDict 是轻量、单实例的数据字典管理工具，支持中文、英文和深浅主题。只读连接 MySQL、PostgreSQL、Oracle 和 SQL Server，增量采集当前表、视图、字段和定义；结合分类、备注解析与人工资料，按权限提供搜索、样例、受控查询和导出。

## 下载与安装

| 环境 | 安装包 | 运行要求 |
| --- | --- | --- |
| Windows | [Native ZIP](https://github.com/ifielsc/iDict/releases/download/v1.1.0/idict-1.1.0-native.zip) | Java 21；包含 WinSW 服务管理 |
| Linux | [Native TAR.GZ](https://github.com/ifielsc/iDict/releases/download/v1.1.0/idict-1.1.0-native.tar.gz) | Java 21、Bash、coreutils、util-linux；支持 systemd |
| Docker | [Docker ZIP](https://github.com/ifielsc/iDict/releases/download/v1.1.0/idict-1.1.0-docker.zip) / [TAR.GZ](https://github.com/ifielsc/iDict/releases/download/v1.1.0/idict-1.1.0-docker.tar.gz) | Linux/amd64 Docker Engine 与 Compose；包含离线镜像 |

Windows 与 Linux 原生包内容相同，仅归档格式不同。先下载并核对 [SHA256SUMS.txt](https://github.com/ifielsc/iDict/releases/download/v1.1.0/SHA256SUMS.txt)，再阅读[安装与运行](document/zh-CN/deployment/README.md)。原生安装的 Word 导出需要单独配置 LibreOffice；Docker 镜像已包含运行环境。MySQL/Oracle 驱动由部署者自行取得，放入独立数据目录的 `drivers/`。

一个 JAR 包含前端，默认 SQLite。首次运行使用 `configure` 创建独立配置和随机管理员密码，然后 `start`；管理入口为 `/admin`，阅读入口为 `/portal`。完整步骤、系统服务和备份说明以安装手册为准。

## 使用与边界

- [使用指南](document/zh-CN/guide/README.md)：连接、分类、人工说明、授权、样例、查询与导出。
- [1.1.0 发布说明](document/zh-CN/releases.md)：安装包、许可材料与版本边界。
- [兼容性与验证范围](document/zh-CN/development/release-1.1.0.md)：本版五平台升级、四来源及具体实测版本；[1.0.0 历史记录](document/zh-CN/development/p6.md)单独保留。
- [DDL 类型转换参考](document/zh-CN/guide/ddl-types.md)：四库映射、Oracle 字符策略、容量及损失说明。

平台存储支持 SQLite、MySQL、PostgreSQL、Oracle、SQL Server。来源不包含 SQLite；MySQL 8+、PostgreSQL 12+、Oracle 11g+、SQL Server 2016+ 是支持基线，具体实测版本见验证范围。

系统仅保存当前元数据和样例；差异写日志。首次导入也执行增量同步。完整重建需删除整个数据源及关联资料后重新添加。PDF、Word、Excel 不包含样例；DDL 为同一数据源所选对象的单个 UTF-8 SQL 文件，转换需检查不支持或有损项目。时间采用服务器本地时间。

## 开发

采用 Java 21、Spring Boot、九个 Maven 模块、Vue 3、TypeScript 和 Naive UI。源码位于 `develop/api/idict` 和 `develop/web/idict`。

[开发指南](document/zh-CN/development/README.md) · [设计契约](document/zh-CN/design/README.md) · [API 契约](document/zh-CN/development/api.md) · [工程规范](document/standards/README.md)

```sh
python tools/docs/check.py
```

运行配置、连接密钥、数据库、附件和验证产物保存在源码树之外。独立官网工程不包含在本仓库或源码包内。

## 许可

自有内容采用 [MIT License](LICENSE)，Copyright (c) 2026 ifielsc。第三方组件保留各自许可，见[第三方声明](THIRD_PARTY_NOTICES.md)和[依赖清单](document/reference/dependencies-1.1.0.json)。发行附件提供适用的第三方源码及构建材料。
