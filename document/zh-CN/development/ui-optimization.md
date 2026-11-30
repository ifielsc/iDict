# 字段资料与备注解析

[English](../../en/development/ui-optimization.md) · [开发指南](README.md)

## 字段资料契约

源原始备注始终完整保留。源字段名、类型及结构只读。字段详情的 Note 新增 fieldLabel、fieldRemark、sourceComment、parseStatus，以及用于恢复继承的 sourceFieldLabel/sourceFieldRemark；对象级备注与长说明/图片不变。

OVERRIDE 请求可以提交 fieldLabel 与 fieldRemark 两个非 null 字符串，任一或两者均可为空。不能同时提交旧 commentOverride；两个值的总长度最多 4000。每字段仍只有一个 INHERIT/OVERRIDE 模式；修改其中一项时保留另一项当前值。INHERIT 清除两项覆盖值，并在读取时按当前规则解析源原文。revision 继续参与乐观并发校验。

旧 commentOverride 请求仍被接受：字段值按当时解析规则拆为两项并单独保存，原始人工文本保留。兼容响应 effectiveComment/commentOverride 可组合展示，但新客户端以 fieldLabel/fieldRemark 为准，不能将组合文本作为两项存储。旧对象级请求保持原义。

## 解析规则

数据源级配置参考 iDictionary 的类型/规则设计，由当前 DATASOURCE_MANAGE 权限管理。未配置时使用 NONE，规则为空，完整文本作为中文名。当前帮助采用[校园公共资源示例](campus-public-resources.md)，房间类型使用 SPLIT、中文或英文逗号（，|,）。旧数据不会因缺少配置而被丢弃。

SPLIT 用竖线分隔多个字面分隔符，选源文本中最早的匹配位置，只拆一次，后半部分中的分号、逗号和换行全部保留。同一位置匹配多个分隔符时以配置顺序为准。

BRACKET 用英文逗号列出成对括号，例如 (),（）,[]。仅解析唯一、完整、不嵌套、右括号后无非空内容的配对；中文名是括号前文本，备注是括号内文本。复杂/不配对输入返回 AMBIGUOUS，并完整保留文本在中文名，备注为空。未命中返回 UNMATCHED；空文本返回 EMPTY；NONE 返回 UNSPLIT。两端空白修整，用户内容不翻译。

规则预览不保存。保存时检查配置 revision，固定旧人工覆盖，增加源内容版本，使相关导出失效；不重置元数据，不改已人工覆盖的双列值。删除整个数据源时同时删除规则。

## 接口增量

| 方法与路径 | 行为 |
| --- | --- |
| GET /api/sources/{id}/comment-policy | 读取 parseType、rule、revision |
| PUT /api/sources/{id}/comment-policy | 保存配置，默认配置首次保存 revision 为 null |
| POST /api/sources/{id}/comment-policy/preview | 传 parseType、rule、comment，返回两项文本及状态 |

三条接口均要求登录及对应来源的 DATASOURCE_MANAGE，写操作沿用 CSRF。原字段备注保存路径不变。

## 页面与操作

管理员字段区按源字段名、字段中文名、原始类型、可为空、备注展示；普通入口仅显示有权查看的资料。点击中文名或备注进入行内编辑，Enter/F2 可进入，Escape 撤回单元格修改。底部汇总待保存数量，逐项提交；成功项移除草稿，失败项保留，冲突必须选择读取新值或保留草稿后再次保存，不能强制覆盖。恢复跟随源库使用当前解析结果，长说明和自定义扩展资料继续保留。

页头统一语言和明暗主题；抽屉不重复出现开关。用户/角色提供只读详情和紧凑编辑抽屉，授权使用较宽抽屉。切换语言/主题保留输入焦点和草稿，普通离开有未保存保护；撤权清理受限资料并终止剩余保存。

工作区分为“字典／采集与调度／配置与规则”。概览使用统计和入口，来源、Schema 及跨源同名对象在浏览中明确区分。查询参数按顺序填写类型和值；简单规则使用表单，复杂规则保留高级 JSON。Cron 预览与保存分开；查询区分运行、取消、零行和有结果。外层分组支持方向键、Home/End、Enter/Space。

搜索先在 SQL 中限制授权候选，再按有效的双列值过滤，最后统计和分页；分类计数使用相同结果。当前带关键词搜索在应用内检查候选集合，尚未做大规模数据容量基准。空人工覆盖不能继续匹配旧原文，分隔边界不能产生虚假连续匹配。

Excel/Word/PDF 使用相同五列表头（后续按确认的导出效果图移除序号列，详见 [P5 文件布局](p5.md)）；保留中文内容，长文本自动换行，PDF 重复跨页表头，Excel 附图避免被打印分页切开。导出任务区分成功、部分成功、失败和失效；失败后“重新选择”使用当前选择和权限，不重放过期请求。资料或规则修改使旧导出失效。DDL 继续独立生成文件，不向源库执行。
