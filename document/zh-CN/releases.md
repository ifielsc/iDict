# iDict 1.0.0 发布说明

[English](../en/releases.md) · [项目首页](../../README.md)

首个正式版本，数据库安装基线 V1。提供 Windows/Linux 原生安装和 Linux/amd64 Docker 离线安装，完整支持中文、英文与深浅主题。

## 获取与校验

安装包、项目源码、适用的第三方源码、发行清单和 SHA256SUMS.txt 在 [GitHub Release](https://github.com/ifielsc/iDict/releases/tag/v1.0.0) 一起提供。安装前核对归档哈希，按[安装手册](deployment/README.md)准备独立数据目录。官网为 [idict.ifielsc.com](https://idict.ifielsc.com)。

## 主要能力

四类来源只读增量采集；当前表、视图、字段和定义；分类规则、备注解析与人工说明；角色与资源授权；搜索、受控样例和只读查询；PDF、Word、Excel 及单文件 DDL 导出；审计与可配置的文件保留策略。完整使用方法见[使用指南](guide/README.md)。

## 兼容性与限制

永久单实例，仅保存当前元数据和样例，差异写日志。首次导入同样增量；重建删除整个数据源。平台支持五类数据库，来源支持四类，SQLite 不作来源。仅支持同源查询与导出；文档不含样例。DDL 转换需核对不支持和有损项目。系统采用服务器本地时间。

具体版本与已验证场景见[验证范围](development/p6.md)。记录中的通过、环境跳过及复用证据分别说明，不代表每个数据库补丁或所有硬件均已验证。

## 第三方组件

自有代码采用 MIT。保留第三方许可证、组件清单与适用源码材料；外置 MySQL/Oracle 驱动由部署者自行取得。原生 Java/LibreOffice 由环境提供；Docker 镜像包含对应运行组件。发行清单记录文件与镜像身份。
