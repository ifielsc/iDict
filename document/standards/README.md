# iDict 工程规范

本规范沿用 iJob 的分层、CRUD、模块边界、双语文档和环境隔离习惯，业务行为以 [iDict P0 决策](../zh-CN/design/README.md)为准。

## Java 和 API

- Java 21；根包 `com.ifielsc.idict`；Maven groupId `com.ifielsc`；产品版本 `1.1.0`。工具和依赖版本在 P1 固定，参考工程中的版本不等于 iDict 已验证版本。
- 使用构造器注入和 final 依赖；Controller 返回 contract DTO，不返回 Entity；Mapper 仅处理平台持久化；具体采集方言放在 connector。
- 管理 CRUD 使用 `queryPage/getDetail/create/update/delete/deleteBatch`；创建返回 `201 + Location`，删除及更新遵循统一响应契约。同步等命令单独命名。
- `common/contract/spi` 不依赖 MyBatis、Sa-Token 或具体驱动。避免泛型 BaseController/BaseService；不使用通配符 import。
- 管理 ID 定向序列化为字符串；业务数值保持精度；不修改全部 ObjectMapper 的通用语义。请求的缺省、null、空串和 false 含义必须明确。
- 使用稳定错误码、消息键和参数。SLF4J 参数化技术日志采用英文，用户内容保留原文；凭据、密钥和原始样例行不得进入日志。
- 保留 iJob 的统一 Java 格式思路，P1 固定格式工具。敏感 Entity 不生成泄密的 toString。

## 前端

Vue 3、TypeScript、Naive UI；使用 `app/modules/shared` 组织。业务模块跨模块只通过显式 `public/components.ts` 或 `public/contracts.ts` 访问。Pinia 保存客户端状态，TanStack Query 保存服务器状态。

管理员与普通用户共用一个工程、两套布局和路由。普通用户默认搜索查看，按权限开放导出查询。按钮隐藏不代替 API 鉴权。主题、语言变化保留草稿、焦点和当前业务位置，不用它们作为组件重建的 key。

复用统一列表、表单、抽屉和主题 token。默认浅色和简体中文，同时支持深色和英文。只读详情使用可复制文本。密码请求不持久化、不自动重试；秘密字段提供保留、替换、清除三种明确操作。

## 数据库

平台使用 MyBatis；五种平台数据库采用同一逻辑模型与独立迁移方言。表名小写 `ifd_` 前缀、snake_case；索引和约束采用 `pk/uk/idx/fk` 前缀。ID 沿用 iJob 的逐表发号思路，具体适配在 P1 验证，不能依赖源数据库 ID。

正式安装迁移从本项目的 `db/release/<vendor>/V1__*.sql` 开始；正式发布后已执行脚本冻结并追加演进。P0 不创建可执行 DDL。源库连接不运行 Flyway，也不能回退到平台连接。值使用参数绑定；标识符来自解析后的白名单并按方言引用。

采用服务器系统本地时间；不继承 iJob 的 UTC、集群、历史数据库版本及插件协议规则。详细类型映射见[数据模型](../zh-CN/design/data-model.md)。

## 文档和质量

中英文文件逐篇配对，提供语言切换和设计首页链接；状态、枚举、示例和验收编号一致。运行 `python tools/docs/check.py` 检查本地链接、双语配对和需求覆盖。

后续 Java、前端、真实数据库与浏览器检查随实现引入，不能把未执行项记为通过。只保存可公开的模板和合成示例；遵循[环境规范](../operations/workspace-and-environments.md)。

## 许可和复用

自有代码使用根 LICENSE 中的 MIT 许可，源码包含 `Copyright (c) 2026 ifielsc` 和 `SPDX-License-Identifier: MIT`。保留第三方声明，记录复用来源及实际依赖，不把上游组件重新标成 MIT。

iJob 提供通用工程实现参考，iDictionary 提供业务参考。迁移前检查依赖和未完成实现，尤其是资源权限、SQL 查询、增量合并和 DDL 转换。只提供增量同步；重建必须先删除整个数据源及关联资料，再重新添加，不迁入旧工程的全量同步模式。PDF 默认选型不直接引入旧工程的 iText；最终引入的库、字体及驱动在 P1/P5 登记版本和许可。
