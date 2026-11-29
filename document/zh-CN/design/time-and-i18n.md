# 系统时间和中英文

[English](../../en/design/time-and-i18n.md) · [设计首页](README.md)

本约定落实 D08、D09。平台时间统一采用部署服务器系统本地时间；中文和英文共享同一业务数据、状态值和错误码。

## 时间契约

- Java 使用 LocalDateTime 及可注入的系统本地 Clock；数据库写入时间由应用产生，不混用远端数据库的当前时间。
- 服务器与 JVM 系统时区一致，应用启动时记录实际时间配置供诊断；不提供用户或任务时区选择，不转换 UTC。
- 平台日期时间 API 使用 `yyyy-MM-dd HH:mm:ss`，日期使用 `yyyy-MM-dd`。数据库按同样的本地时间语义保存，排序使用时间及 ID 作为稳定次序。
- 前端按本地时间字符串直接显示，不使用会进行时区推断的 Date 解析或 ISO/UTC 转换。语言切换只改变文字，不改变时间值。
- Cron 使用系统时间。服务启动后只注册未来触发，不恢复中断任务、不补执行错过的任务；系统时间调整也不提供历史触发补偿。
- 耗时和超时使用单调时钟/持续时间计算，不用可被校时改变的业务时间相减作为唯一依据。

示例：服务器返回 `2026-11-06 09:30:00`，浏览器无论运行于哪个时区，中文和英文界面都显示相同数字。源端带时区时间、业务日期、原始样例值保留自身语义，不套用平台时间格式。

业务更新时间由管理员维护或明确规则读取；最近同步时间、人工编辑时间和样例采集时间由各自操作更新。不得用一次结构同步时间冒充源表数据最后更新时间。

## 语言契约

界面 locale 为 `zh-CN` 和 `en`，默认 `zh-CN`。用户可保存偏好；未登录用户使用本机偏好，无可用值时回退中文。语言切换保留草稿、焦点、选中对象和查询状态。管理员及普通入口共用消息资源。

API 使用 Accept-Language，识别 zh-CN/en 及其常见语言变体，未知语言回退 zh-CN。错误响应使用稳定 code、messageKey、messageArgs、displayMessage 和 traceId；调用逻辑判断 code，不判断翻译后的文字。

```json
{
  "code": "SOURCE_BUSY",
  "messageKey": "error.sourceBusy",
  "messageArgs": { "name": "demo" },
  "displayMessage": "数据源 demo 正在执行任务，请稍后重试。",
  "traceId": "example-trace"
}
```

系统任务状态和数据库类型保存稳定枚举，不保存翻译后的名称。任务错误保存 code/key/安全参数，查看时按请求语言渲染；技术原因保留脱敏英文日志。未知错误显示通用消息与 traceId，不透传连接信息或堆栈。

## 用户可见文字

| 键或内容 | 简体中文 | English |
| --- | --- | --- |
| action.sync | 同步 | Synchronize |
| task.RUNNING | 运行中 | Running |
| task.SUCCESS | 成功 | Succeeded |
| task.PARTIAL_SUCCESS | 部分成功 | Partially succeeded |
| task.FAILED | 失败 | Failed |
| category.uncategorized | 未分类 | Uncategorized |
| sample.invalid | 样例已失效，请重新采集。 | This sample is no longer valid. Collect it again. |
| error.sourceBusy | 数据源 {name} 正在执行任务，请稍后重试。 | Source {name} is busy. Try again later. |

数据源删除弹窗需包含源名称、影响数量和明确后果：“将删除此数据源的结构、样例、人工说明、图片、分类、授权及计划。重新添加不会恢复这些资料。”英文表达相同后果，按钮使用“删除数据源 / Delete source”。同步按钮不提供模式选择。

数据库、表、字段名称以及用户输入的备注、分类名、说明和规则名保持原文，不自动翻译。业务内容在中英文环境使用同一份记录。

## 导出和文档

导出请求显式携带 locale，默认使用当前用户语言；任务开始后固定语言，不随用户切换改变。目录、表头、空态、页码说明和系统标签本地化；业务原文保留。Word 使用标题层级和目录域，由排版软件更新目录页码。PDF 嵌入许可合适的中文字体并实际验证分页和图片。

中英文手册采用同名相对路径并互相链接；字段、API、配置、枚举、示例和验收 ID 保持一致。代码注释和技术日志按工程规范使用英文。维护页面/导出消息时检查双语键集合和占位符集合一致，避免把英文界面仅实现为菜单翻译。
