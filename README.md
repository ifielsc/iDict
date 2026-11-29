# iDict

[English](README.en.md) · [P0 设计入口](document/zh-CN/design/README.md) · [维护规范](document/standards/README.md)

iDict 是一个面向单实例部署的数据字典管理系统，采用 Java 21、Spring Boot 多 Maven 模块、Vue 3 和 Naive UI，支持中文和英文。

从 MySQL、Oracle、SQL Server、PostgreSQL 只读增量采集数据库结构，管理当前字典、人工说明、最多四级分类、样例数据和资源权限，并提供搜索、受控查询及 Excel、Word、PDF 与 SQL 导出。平台数据库可选择 SQLite 或上述四类服务器数据库。

首个正式版本为 **1.0.0**，平台安装基线为 **V1**。Windows、Linux 和 Docker 的部署入口、五平台 × 四来源 20 组核心组合、16 组 DDL 支持子集及双入口验证见 [1.0.0 集中验收](document/zh-CN/development/p6.md)。Oracle 从 11g 起，当前实测锚点为 11.2.0.4；其它具体版本与限制在验收记录中逐项列出。

## 开始使用

先看[使用指南](document/zh-CN/guide/README.md)和 [Windows / Linux / Docker 部署说明](document/zh-CN/deployment/README.md)。一个 JAR 包含前端，默认 SQLite；初始密码随机生成并保存在数据目录中。开发构建与接口分别见[开发入口](document/zh-CN/development/README.md)和 [API 契约](document/zh-CN/development/api.md)。

## 设计与开发

从 [P0 范围和决策](document/zh-CN/design/README.md)进入架构、数据模型、同步任务、权限查询及时间国际化设计。[验收清单](document/zh-CN/design/acceptance.md)将需求关联到后续测试阶段。

文档结构检查：

```sh
python tools/docs/check.py
```

源码入口为 `develop/api/idict` 和 `develop/web/idict`。本机环境配置、数据库、附件、样例外部存储和日志放在源码树外，详见[环境规范](document/operations/workspace-and-environments.md)。

## 许可

自有内容采用 [MIT License](LICENSE)，Copyright (c) 2026 ifielsc。第三方组件保留自身许可和版权，见[第三方声明](THIRD_PARTY_NOTICES.md)与[实际依赖清单](document/reference/dependencies-1.0.0.json)。当前源码仓库保持私有，公开发布另行安排；独立官网不包含在本仓库。
