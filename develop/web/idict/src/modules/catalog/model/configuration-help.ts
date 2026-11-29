// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
import { campusRoomCondition, campusTextbookCondition, campusSampleSql } from './campus-example'
export type HelpTopic = 'samples' | 'categories' | 'rules' | 'comments' | 'connection' | 'schedule'
export interface HelpSection {
  id: string
  title: string
  text?: string
  headers?: string[]
  rows?: string[][]
  items?: string[]
  code?: string
}
export interface HelpGuide {
  title: string
  intro: string
  steps: string[]
  fields: string[][]
  examples: HelpSection[]
  notices: string[]
  details: HelpSection[]
}
export const configurationHelp: Record<'zh-CN' | 'en', Record<HelpTopic, HelpGuide>> = {
  'zh-CN': {
    categories: {
      title: '分类管理',
      intro: '建立分类层级，便于浏览表和视图。',
      steps: ['创建父分类', '创建子分类', '用规则或人工归类'],
      fields: [
        ['分类名称', '同一父分类下不重名，例如“校园设施”。'],
        ['父分类', '留空为根分类；选择已有分类可建立下一级。'],
        ['排序', '数值小的靠前；相同时按 ID 升序。默认 0。'],
      ],
      examples: [
        {
          id: 'tree',
          title: '校园公共资源：两到三级分类',
          text: '数据源名称不计入分类层级。先建分类，再把表和视图归入末级分类。',
          code: '组织架构\n├─ 院系资料\n└─ 专业目录\n教学资源\n└─ 课程资料\n   ├─ 课程目录\n   └─ 教材资料\n校园设施\n├─ 空间资源\n│  └─ 楼宇房间\n└─ 设备资源',
        },
      ],
      notices: [
        '创建分类不会自动归类；人工指定优先，包括人工未分类。',
        '可见对象数包含本分类及全部子分类中的表和视图，每个对象只计一次。',
      ],
      details: [
        {
          id: 'tables',
          title: '分类与表的对应关系',
          headers: ['分类', '表 / 视图'],
          rows: [
            ['组织架构 / 院系资料', 'edu_college、edu_department'],
            ['组织架构 / 专业目录', 'edu_major、edu_major_type'],
            [
              '教学资源 / 课程资料 / 课程目录',
              'crs_course、crs_category、crs_course_overview（视图）',
            ],
            ['教学资源 / 课程资料 / 教材资料', 'crs_textbook、crs_course_textbook'],
            [
              '校园设施 / 空间资源 / 楼宇房间',
              'campus_building、campus_room、campus_room_overview（视图）',
            ],
            ['校园设施 / 设备资源', 'campus_equipment、campus_equipment_type'],
          ],
        },
        {
          id: 'limits',
          title: '维护与限制',
          items: [
            '最多 4 层、每源 1000 个分类；名称 1–128 字符；禁止循环父子关系。',
            '排序范围 0–1000000，与规则优先级无关。',
            '恢复跟随规则后，需重新预览并应用分类规则。分类不授予读取权限。',
            '有子分类、对象归属或引用规则时不能直接删除，需先移走关联。',
          ],
        },
      ],
    },
    rules: {
      title: '分类规则',
      intro: '按条件把表和视图归入指定分类。',
      steps: ['保存规则', '预览已保存规则', '应用预览结果'],
      fields: [
        ['规则名称 / 目标分类', '填写便于识别的名称；选择当前数据源内的分类。'],
        ['包含 / 排除', '先满足包含组，再排除命中排除组的对象；两组各自选择任一或全部。'],
        ['优先级', '默认 10；数值小的先匹配，相同时按 ID 升序。'],
        ['启用', '只有启用规则参与；每个对象只取首条命中。'],
      ],
      examples: [
        {
          id: 'rooms',
          title: '示例：楼宇房间归类',
          headers: ['配置 / 对象', '填写内容 / 结果'],
          rows: [
            ['目标分类', '校园设施 / 空间资源 / 楼宇房间'],
            ['包含 · 任一满足', '名称等于 campus_building、campus_room 或 campus_room_overview。'],
            ['排除', '留空。优先级 10，启用。'],
            ['命中', 'campus_building、campus_room 及视图 campus_room_overview。'],
            ['本规则不命中', 'campus_equipment；仍可能命中其它规则。'],
          ],
        },
      ],
      notices: [
        '人工分类保持不变，包括人工未分类；只处理当前可读的表和视图。',
        '原来由规则归类、现在未命中的对象，应用后归为未分类。',
        '保存和结构同步均不会自动应用分类；预览后资料变化需重新预览。',
      ],
      details: [
        {
          id: 'room-json',
          title: '楼宇房间规则 JSON',
          code: JSON.stringify(campusRoomCondition, null, 2),
        },
        {
          id: 'textbooks',
          title: '补充示例：全部满足与排除',
          headers: ['配置 / 对象', '填写内容 / 结果'],
          rows: [
            ['目标分类', '教学资源 / 课程资料 / 教材资料'],
            ['包含 · 全部满足', '开头是 crs_；结尾是 _textbook。'],
            ['排除 · 任一满足', '包含 _tmp_。'],
            ['命中', 'crs_textbook、crs_course_textbook。'],
            ['本规则不命中', 'crs_course；用于比较的临时名称 crs_tmp_textbook。'],
          ],
          code: JSON.stringify(campusTextbookCondition, null, 2),
        },
        {
          id: 'matching',
          title: '匹配字段与方式',
          headers: ['字段', '匹配内容'],
          rows: [
            ['NAME / SCHEMA', '对象名称 / Schema。'],
            ['TYPE', 'TABLE（表）或 VIEW（视图）。'],
            ['COMMENT', '当前生效的对象备注，不含业务说明正文。'],
            [
              'COLUMN_NAME / COLUMN_COMMENT',
              '任意字段的名称 / 生效备注；人工中文名与备注合成生效文本。',
            ],
          ],
        },
        {
          id: 'logic',
          title: '条件组合与限制',
          items: [
            '等于、包含、开头是、结尾是均不区分大小写；按原文匹配，不支持通配符或正则。',
            'all 全部满足，any 任一满足，not 取反。不同字段条件可由不同字段满足。',
            '简单配置仅匹配对象名称；不能等价转换的高级条件继续使用 JSON，保留原有条件。',
            '最大嵌套深度 8、总节点 64、每组 32 项；匹配值 1–128 字符。',
            '规则名 1–128 字符；优先级 0–1000000，表单默认 10；同值按 ID 升序。只有启用规则参与，每个对象仅用首条命中规则。',
            '每源各最多 200 条分类规则和样例规则；API 必填值不因省略而采用表单默认值。',
          ],
        },
      ],
    },
    samples: {
      title: '样例采集',
      intro: '决定哪些对象采集样例，以及采哪些字段和行。',
      steps: ['保存规则', '预览命中与读取配置', '手动或按计划采集'],
      fields: [
        ['匹配范围', '按条件匹配，或选择全部表和视图；全部匹配也按优先级参与。'],
        ['采集方式', 'FIRST 不排序；ORDERED 先排序；SQL 使用受控只读查询。'],
        ['行数 / 字段', '默认最多 20 行（可设 1–1000）；字段留空表示全部可读取字段。'],
        ['筛选 / 排序', '所有行筛选须同时满足；依次排序，建议末项加唯一键。'],
      ],
      examples: [
        {
          id: 'rooms',
          title: '示例：查看可容纳 40 人以上的房间',
          headers: ['配置', '填写内容'],
          rows: [
            ['匹配 / 方式', '名称等于 campus_room；ORDERED；20 行；优先级 10；启用。'],
            ['行筛选', 'capacity 大于等于 40，值类型为整数。'],
            ['采集字段', '留空。'],
            ['排序', 'building_id 升序 → room_code 升序 → 唯一键 room_id 升序。'],
          ],
        },
      ],
      notices: [
        '预览使用已保存规则，只检查命中与读取配置，不采集数据，也不保证 SQL 实际执行成功。',
        '保存或删除规则后，本源现有样例失效，需手动或按计划重新采集。',
      ],
      details: [
        {
          id: 'sql',
          title: '同一案例的 SQL 写法',
          text: '参数第 1 项：整数（INTEGER），值 40。普通字段、筛选、排序列表留空。campus_demo 为示例位置，使用时按实际对象位置填写。',
          code: campusSampleSql,
        },
        {
          id: 'protection',
          title: '字段保护示例',
          headers: ['配置', '效果'],
          rows: [
            ['对象', 'edu_department，FIRST，20 行，字段留空。'],
            ['contact_phone → REDACT', '整个值替换为 ***。'],
            ['contact_email → DENY', '全部字段读取时排除邮箱；显式引用会被拒绝。'],
          ],
          items: ['受保护字段不能用于筛选、排序、计算或聚合；保护策略同样用于受控查询。'],
        },
        {
          id: 'collection',
          title: '采集边界与限制',
          items: [
            '“全部表和视图”对应 condition=null，并非特殊兜底。建议设置更大的优先级数值，让专用规则先匹配。',
            '字段参考对象只提供字段候选，不限制规则范围。对象匹配条件与行筛选用途不同。',
            'FIRST 不保证最新或稳定顺序；ORDERED 至少配置一项排序；SQL 仅查询当前逻辑对象，不能与普通字段、筛选、排序混用。',
            '样例不按时间过期；结构、规则或读取配置变化后失效。读取或刷新样例不会重新采集，实际行数还受结果大小限制。',
            '行筛选支持 EQUALS、NOT_EQUALS、GT、GTE、LT、LTE、IS_NULL、IS_NOT_NULL；后两项不填值。',
            '筛选值和 SQL 参数类型：字符串、整数、小数、浮点、布尔、日期、时间、时间戳、NULL。SQL 参数按问号顺序绑定。',
            '最多 200 个字段、32 项筛选、16 项排序、100 个参数、200 项字段保护。',
          ],
        },
        {
          id: 'matching',
          title: '匹配字段与方式',
          headers: ['字段', '匹配内容'],
          rows: [
            ['NAME / SCHEMA', '对象名称 / Schema。'],
            ['TYPE', 'TABLE（表）或 VIEW（视图）。'],
            ['COMMENT', '当前生效的对象备注，不含业务说明正文。'],
            [
              'COLUMN_NAME / COLUMN_COMMENT',
              '任意字段的名称 / 生效备注；人工中文名与备注合成生效文本。',
            ],
          ],
        },
        {
          id: 'logic',
          title: '条件组合与限制',
          items: [
            '等于、包含、开头是、结尾是均不区分大小写；按原文匹配，不支持通配符或正则。',
            'all 全部满足，any 任一满足，not 取反。不同字段条件可由不同字段满足。',
            '简单配置仅匹配对象名称；不能等价转换的高级条件继续使用 JSON，保留原有条件。',
            '最大嵌套深度 8、总节点 64、每组 32 项；匹配值 1–128 字符。',
            '规则名 1–128 字符；优先级 0–1000000，表单默认 10；同值按 ID 升序。只有启用规则参与，每个对象仅用首条命中规则。',
            '每源各最多 200 条分类规则和样例规则；API 必填值不因省略而采用表单默认值。',
          ],
        },
      ],
    },
    comments: {
      title: '备注解析',
      intro: '把源字段备注拆成“中文名”和“备注”。',
      steps: ['选择解析类型', '用示例解析预览', '确认结果并保存'],
      fields: [
        ['分隔符', '多个分隔符用 | 连接，如 ，|,；只拆原文最先出现的一处。'],
        ['括号', '多组括号用英文逗号连接，如 (),（）,[]。括号前为中文名，括号内为备注。'],
        ['不拆分', '全文作为中文名，备注留空。'],
      ],
      examples: [
        {
          id: 'room-type',
          title: '示例：campus_room.room_type',
          headers: ['输入 / 输出', '内容'],
          rows: [
            ['规则', '分隔符：，|,'],
            ['原始备注', '房间类型，1=普通教室；2=实验室；3=会议室'],
            ['中文名', '房间类型'],
            ['备注', '1=普通教室；2=实验室；3=会议室'],
          ],
        },
      ],
      notices: [
        '仅影响跟随源库的字段资料；人工填写或明确清空的值保持不变。',
        '不会修改源数据库或原始备注。预览只处理输入示例，不保存规则。',
      ],
      details: [
        {
          id: 'variants',
          title: '其它输入会怎样？',
          headers: ['方式 / 原文', '中文名', '备注'],
          rows: [
            ['括号：房间类型（1=普通教室；2=实验室）', '房间类型', '1=普通教室；2=实验室'],
            ['分隔符未命中：房间类型', '房间类型', '空'],
            ['括号：房间类型（1=普通教室）补充说明', '房间类型（1=普通教室）补充说明', '空'],
            ['不拆分：房间类型，1=普通教室', '房间类型，1=普通教室', '空'],
          ],
        },
        {
          id: 'boundaries',
          title: '保留全文与人工资料',
          items: [
            '分隔符未命中时，完整原文作为中文名，备注为空；只拆一次，后续逗号、分号和换行保留。同一位置匹配多个分隔符时按配置顺序。',
            '括号仅接受唯一、完整、不嵌套且右括号后无正文的配对；其它情况保留全文。原文与结果修整首尾空白，空原文两项均空。',
            '例如人工中文名为“房间用途”、备注明确清空，展示仍为“房间用途 / 空”，不会回填源备注。',
            '每字段两项共用继承 / 人工覆盖模式；恢复跟随源库时，两项一起按当前规则解析。',
            '类型或规则变化后须重新预览。保存使继承资料使用新规则、相关旧导出失效；不会重采集元数据。',
            '每源一份配置；最多 16 个不重复分隔符或括号对；规则最长 500 字符，示例最长 4000 字符。',
          ],
        },
      ],
    },
    connection: {
      title: '读取配置',
      intro: '设置样例和查询使用的读取账号。',
      steps: ['选择账号方式', '按需测试读取权限', '保存配置'],
      fields: [
        ['使用结构账号', '沿用结构采集账号。'],
        ['使用独立账号', '仅填写用户名与密码，仍访问原数据源、Schema 和对象。'],
        ['密码操作', '保留、替换或清除；清除表示使用空密码连接。'],
      ],
      examples: [
        {
          id: 'same-source',
          title: '校园案例：同一对象，两种账号',
          headers: ['用途', '账号与对象'],
          rows: [
            ['结构采集', 'meta_reader → campus_demo.campus_room'],
            ['样例 / 查询', 'data_reader → 同一 campus_demo.campus_room'],
          ],
        },
      ],
      notices: [
        '新增或更换独立账号、处理需重配置状态时，保存前必须测试成功。',
        '配置变化使当前样例失效。',
      ],
      details: [
        {
          id: 'checks',
          title: '测试与连接边界',
          items: [
            '测试验证连接及最多 20 个已采集对象的零行读取，不保存样例；采集和查询仍逐对象校验。',
            '共用结构源的类型、主机、端口、数据库、Schema、TLS 和原表 / 视图名称；仅账号可不同。地址在数据源配置中修改。',
            '不支持跨库、跨 Schema 或改名映射。Redis 由部署环境配置。示例账号仅用于说明。',
          ],
        },
      ],
    },
    schedule: {
      title: '调度设置',
      intro: '按服务器本地时间安排结构同步或样例采集。',
      steps: ['选择任务类型与时间', '预览未来执行时间', '保存并按需启用'],
      fields: [
        ['任务类型', '结构增量同步、样例采集各有独立计划，每源各最多一条。'],
        ['执行时间', '按服务器本地时间；新计划默认关闭、每天 02:00。'],
        ['预览', '最多展示未来 5 次，不保存、不触发任务。'],
      ],
      examples: [
        {
          id: 'times',
          title: '校园案例：两类计划',
          headers: ['计划', '示例时间 / Cron'],
          rows: [
            ['结构增量同步', '每天 02:00 / 0 0 2 * * *'],
            ['样例采集', '每天 02:30 / 0 30 2 * * *'],
          ],
        },
      ],
      notices: [
        '两类计划独立，错开时间不构成先后依赖。',
        '停机错过不补跑；同源任务忙时跳过，不排队补执行。',
      ],
      details: [
        {
          id: 'cron',
          title: 'Cron 与维护',
          items: [
            '使用六字段：秒 分 时 日 月 星期；不配置用户或计划时区。',
            '关闭计划也可预览潜在执行时间；修改时间后应重新预览。',
            '编辑已有计划不能改变任务类型；删除计划不会删除字典数据。启用样例计划前完成规则和读取账号配置。',
          ],
        },
      ],
    },
  },
  en: {
    categories: {
      title: 'Categories',
      intro: 'Organize tables and views into a category hierarchy.',
      steps: ['Create a parent', 'Add child categories', 'Assign with rules or manually'],
      fields: [
        ['Category name', 'Unique under the same parent, e.g. Campus facilities.'],
        ['Parent', 'Leave empty for a root category; select a category to create a child.'],
        ['Sort order', 'Lower values come first; ties use ascending ID. Default 0.'],
      ],
      examples: [
        {
          id: 'tree',
          title: 'Campus public resources: two or three levels',
          text: 'The source name is outside the category hierarchy. Create categories, then assign tables and views to leaf categories.',
          code: 'Organization\n├─ Colleges and departments\n└─ Majors\nTeaching resources\n└─ Course resources\n   ├─ Course catalog\n   └─ Textbooks\nCampus facilities\n├─ Spaces\n│  └─ Buildings and rooms\n└─ Equipment',
        },
      ],
      notices: [
        'Creating categories does not assign objects. Manual assignments take priority, including manual unclassified.',
        'Counts include visible tables and views in this category and all descendants, counting each object once.',
      ],
      details: [
        {
          id: 'tables',
          title: 'Categories and objects',
          headers: ['Category', 'Tables / views'],
          rows: [
            ['Organization / Colleges and departments', 'edu_college, edu_department'],
            ['Organization / Majors', 'edu_major, edu_major_type'],
            [
              'Teaching resources / Course resources / Course catalog',
              'crs_course, crs_category, crs_course_overview (view)',
            ],
            [
              'Teaching resources / Course resources / Textbooks',
              'crs_textbook, crs_course_textbook',
            ],
            [
              'Campus facilities / Spaces / Buildings and rooms',
              'campus_building, campus_room, campus_room_overview (view)',
            ],
            ['Campus facilities / Equipment', 'campus_equipment, campus_equipment_type'],
          ],
        },
        {
          id: 'limits',
          title: 'Maintenance and limits',
          items: [
            'At most 4 levels and 1000 categories per source. Names contain 1–128 characters. Cycles are not allowed.',
            'Sort order is 0–1000000 and is independent of rule priority.',
            'After returning to rule assignment, preview and apply again. Categories do not grant read access.',
            'Move children, object assignments and referring rules before deleting a category.',
          ],
        },
      ],
    },
    rules: {
      title: 'Category rules',
      intro: 'Assign tables and views to a category using conditions.',
      steps: ['Save rules', 'Preview saved rules', 'Apply results'],
      fields: [
        ['Name / target category', 'Use a descriptive name and select a category in this source.'],
        [
          'Include / exclude',
          'Match the inclusion group, then remove excluded objects. Each group supports any or all.',
        ],
        ['Priority', 'Default 10. Lower numbers match first; ties use ascending ID.'],
        ['Enabled', 'Only enabled rules participate. The first match wins.'],
      ],
      examples: [
        {
          id: 'rooms',
          title: 'Example: classify buildings and rooms',
          headers: ['Setting / object', 'Value / result'],
          rows: [
            ['Target category', 'Campus facilities / Spaces / Buildings and rooms'],
            ['Include · any', 'Name equals campus_building, campus_room or campus_room_overview.'],
            ['Exclude', 'Leave empty. Priority 10; enabled.'],
            ['Matches', 'campus_building, campus_room and the campus_room_overview view.'],
            ['No match for this rule', 'campus_equipment; other rules may still match.'],
          ],
        },
      ],
      notices: [
        'Manual assignments stay unchanged, including manual unclassified. Only readable tables and views are processed.',
        'Previously rule-assigned objects with no current match become unclassified when applied.',
        'Saving and metadata synchronization do not apply categories automatically. Preview again if source content changes.',
      ],
      details: [
        {
          id: 'room-json',
          title: 'Buildings and rooms JSON',
          code: JSON.stringify(campusRoomCondition, null, 2),
        },
        {
          id: 'textbooks',
          title: 'More: match all and exclude',
          headers: ['Setting / object', 'Value / result'],
          rows: [
            ['Target category', 'Teaching resources / Course resources / Textbooks'],
            ['Include · all', 'Starts with crs_; ends with _textbook.'],
            ['Exclude · any', 'Contains _tmp_.'],
            ['Matches', 'crs_textbook, crs_course_textbook.'],
            [
              'No match for this rule',
              'crs_course; the illustrative temporary name crs_tmp_textbook.',
            ],
          ],
          code: JSON.stringify(campusTextbookCondition, null, 2),
        },
        {
          id: 'matching',
          title: 'Fields and operators',
          headers: ['Field', 'Matches'],
          rows: [
            ['NAME / SCHEMA', 'Object name / schema.'],
            ['TYPE', 'TABLE or VIEW.'],
            ['COMMENT', 'The effective object comment, excluding business descriptions.'],
            [
              'COLUMN_NAME / COLUMN_COMMENT',
              'Any column name / effective comment. Manual labels and remarks form the effective text.',
            ],
          ],
        },
        {
          id: 'logic',
          title: 'Groups and limits',
          items: [
            'Equals, contains, starts with and ends with are case-insensitive text operations. Wildcards and regular expressions are not supported.',
            'all requires every condition; any requires at least one; not negates a condition. Different column conditions can match different columns.',
            'Simple setup matches object names only. Expressions that cannot be represented exactly remain in the JSON editor.',
            'Maximum nesting depth 8, 64 nodes, 32 children per group; matching values contain 1–128 characters.',
            'Rule names contain 1–128 characters. Priority is 0–1000000, with form default 10; ties use ascending ID. Only enabled rules participate and the first match wins.',
            'At most 200 category rules and 200 sample rules per source. Required API values do not inherit form defaults when omitted.',
          ],
        },
      ],
    },
    samples: {
      title: 'Sample collection',
      intro: 'Choose which objects, columns and rows to sample.',
      steps: ['Save rules', 'Preview matches and config', 'Collect manually or on schedule'],
      fields: [
        [
          'Scope',
          'Match conditions or all tables and views. All-object rules still compete by priority.',
        ],
        [
          'Method',
          'FIRST has no ordering; ORDERED sorts first; SQL runs a controlled read-only query.',
        ],
        [
          'Rows / columns',
          'Default 20 rows, configurable from 1–1000. Empty columns means all readable columns.',
        ],
        [
          'Filters / ordering',
          'All row filters must match. Sort in configured order; end with a unique key.',
        ],
      ],
      examples: [
        {
          id: 'rooms',
          title: 'Example: rooms with capacity of at least 40',
          headers: ['Setting', 'Value'],
          rows: [
            ['Match / method', 'Name equals campus_room; ORDERED; 20 rows; priority 10; enabled.'],
            ['Row filter', 'capacity greater than or equal to 40, with INTEGER value.'],
            ['Columns', 'Leave empty.'],
            ['Ordering', 'building_id ascending → room_code ascending → unique room_id ascending.'],
          ],
        },
      ],
      notices: [
        'Preview checks saved rule matches and reading configuration. It does not collect data or prove that SQL will execute successfully.',
        'Saving or deleting a rule invalidates this source’s samples. Collect again manually or on schedule.',
      ],
      details: [
        {
          id: 'sql',
          title: 'SQL for the same example',
          text: 'Parameter 1: INTEGER, value 40. Leave normal columns, filters and ordering empty. Replace the illustrative campus_demo location with the actual object location.',
          code: campusSampleSql,
        },
        {
          id: 'protection',
          title: 'Column protection example',
          headers: ['Setting', 'Effect'],
          rows: [
            ['Object', 'edu_department; FIRST; 20 rows; empty column selection.'],
            ['contact_phone → REDACT', 'Replace the entire value with ***.'],
            [
              'contact_email → DENY',
              'Exclude email when selecting all columns; reject explicit references.',
            ],
          ],
          items: [
            'Protected columns cannot be filtered, sorted, calculated or aggregated. The same policies apply to controlled queries.',
          ],
        },
        {
          id: 'collection',
          title: 'Collection behavior and limits',
          items: [
            'All tables and views corresponds to condition=null, not a special fallback. Use a higher priority number so specific rules match first.',
            'The reference object supplies column suggestions only; it does not limit scope. Object conditions and row filters have different purposes.',
            'FIRST does not guarantee recent or stable rows. ORDERED needs at least one sort item. SQL is restricted to the current logical object and cannot use normal columns, filters or ordering.',
            'Samples do not expire with time. Structure, rule or reading configuration changes invalidate them. Reading or refreshing samples does not recollect them; a result-size limit also applies.',
            'Row filters support EQUALS, NOT_EQUALS, GT, GTE, LT, LTE, IS_NULL and IS_NOT_NULL. The last two need no value.',
            'Filter/parameter types: STRING, INTEGER, DECIMAL, FLOAT, BOOLEAN, DATE, TIME, TIMESTAMP, NULL. SQL parameters bind to question marks in order.',
            'Limits: 200 columns, 32 filters, 16 sort items, 100 parameters and 200 column policies.',
          ],
        },
        {
          id: 'matching',
          title: 'Fields and operators',
          headers: ['Field', 'Matches'],
          rows: [
            ['NAME / SCHEMA', 'Object name / schema.'],
            ['TYPE', 'TABLE or VIEW.'],
            ['COMMENT', 'The effective object comment, excluding business descriptions.'],
            [
              'COLUMN_NAME / COLUMN_COMMENT',
              'Any column name / effective comment. Manual labels and remarks form the effective text.',
            ],
          ],
        },
        {
          id: 'logic',
          title: 'Groups and limits',
          items: [
            'Equals, contains, starts with and ends with are case-insensitive text operations. Wildcards and regular expressions are not supported.',
            'all requires every condition; any requires at least one; not negates a condition. Different column conditions can match different columns.',
            'Simple setup matches object names only. Expressions that cannot be represented exactly remain in the JSON editor.',
            'Maximum nesting depth 8, 64 nodes, 32 children per group; matching values contain 1–128 characters.',
            'Rule names contain 1–128 characters. Priority is 0–1000000, with form default 10; ties use ascending ID. Only enabled rules participate and the first match wins.',
            'At most 200 category rules and 200 sample rules per source. Required API values do not inherit form defaults when omitted.',
          ],
        },
      ],
    },
    comments: {
      title: 'Comment parsing',
      intro: 'Split a source column comment into a label and remarks.',
      steps: ['Choose a method', 'Preview an example', 'Confirm and save'],
      fields: [
        ['Delimiters', 'Separate delimiters with |, e.g. ，|,. Split once at the earliest match.'],
        [
          'Brackets',
          'List pairs with commas, e.g. (),（）,[]. The prefix is the label; the interior is the remark.',
        ],
        ['No splitting', 'Use the full text as the label and leave remarks empty.'],
      ],
      examples: [
        {
          id: 'room-type',
          title: 'Example: campus_room.room_type',
          headers: ['Input / output', 'Value'],
          rows: [
            ['Rule', 'Delimiters: ，|,'],
            ['Source comment', 'Room type，1=Classroom;2=Laboratory;3=Meeting room'],
            ['Label', 'Room type'],
            ['Remarks', '1=Classroom;2=Laboratory;3=Meeting room'],
          ],
        },
      ],
      notices: [
        'Only inherited field values are affected. Manual values and explicit blanks stay unchanged.',
        'The source database and raw comments stay unchanged. Preview parses the input example without saving the policy.',
      ],
      details: [
        {
          id: 'variants',
          title: 'Other input examples',
          headers: ['Method / comment', 'Label', 'Remarks'],
          rows: [
            [
              'Brackets: Room type(1=Classroom;2=Laboratory)',
              'Room type',
              '1=Classroom;2=Laboratory',
            ],
            ['No delimiter match: Room type', 'Room type', 'Empty'],
            [
              'Brackets: Room type(1=Classroom) extra text',
              'Room type(1=Classroom) extra text',
              'Empty',
            ],
            ['No splitting: Room type，1=Classroom', 'Room type，1=Classroom', 'Empty'],
          ],
        },
        {
          id: 'boundaries',
          title: 'Preserved text and manual values',
          items: [
            'Unmatched delimiters preserve the full text as the label, with empty remarks. Split only once, retaining subsequent punctuation and newlines. Configuration order breaks ties at the same position.',
            'Only one complete, non-nested bracket pair with no trailing prose is parsed. Other input preserves the full text. Trim boundaries; empty input produces two empty values.',
            'For a manual label Room use and explicitly empty remarks, keep Room use / empty instead of filling values from the source.',
            'The two values share one inherit / override mode. Restoring inheritance parses both values using the current policy.',
            'Preview again after changing the method or rule. Saving changes inherited values and invalidates related old exports; it does not recollect metadata.',
            'One policy per source; up to 16 distinct delimiters or bracket pairs; rule length 500 and example length 4000 characters.',
          ],
        },
      ],
    },
    connection: {
      title: 'Reading configuration',
      intro: 'Choose the account used for samples and queries.',
      steps: ['Choose an account', 'Test access when required', 'Save configuration'],
      fields: [
        ['Structure account', 'Reuse the metadata account.'],
        [
          'Separate account',
          'Enter a username and password; keep the original source, schema and objects.',
        ],
        ['Password', 'Keep, replace or clear. Clear means connect with an empty password.'],
      ],
      examples: [
        {
          id: 'same-source',
          title: 'Campus example: one object, two accounts',
          headers: ['Purpose', 'Account and object'],
          rows: [
            ['Metadata', 'meta_reader → campus_demo.campus_room'],
            ['Samples / queries', 'data_reader → the same campus_demo.campus_room'],
          ],
        },
      ],
      notices: [
        'New or changed separate accounts and reconfiguration must pass the access test before saving.',
        'Configuration changes invalidate current samples.',
      ],
      details: [
        {
          id: 'checks',
          title: 'Access checks and connection scope',
          items: [
            'Test the connection and zero-row reads for up to 20 collected objects without saving samples. Collection and queries still validate each object.',
            'Share the structure source type, host, port, database, schema, TLS and original table/view names. Only the account can differ. Edit addresses in source settings.',
            'Cross-database, cross-schema and renamed mappings are not supported. Redis is deployment-managed. Accounts shown are illustrative.',
          ],
        },
      ],
    },
    schedule: {
      title: 'Schedules',
      intro: 'Schedule metadata or sample collection using server local time.',
      steps: ['Choose task and time', 'Preview upcoming times', 'Save and enable as needed'],
      fields: [
        [
          'Task',
          'One independent incremental metadata schedule and one sample schedule per source.',
        ],
        ['Time', 'Server local time. New schedules default to disabled, daily at 02:00.'],
        ['Preview', 'Up to five future times; no saving or task execution.'],
      ],
      examples: [
        {
          id: 'times',
          title: 'Campus example: independent schedules',
          headers: ['Schedule', 'Time / Cron'],
          rows: [
            ['Incremental metadata', 'Daily at 02:00 / 0 0 2 * * *'],
            ['Sample collection', 'Daily at 02:30 / 0 30 2 * * *'],
          ],
        },
      ],
      notices: [
        'Schedules are independent; different times do not establish a dependency.',
        'Missed runs are not replayed. Busy-source triggers are skipped rather than queued.',
      ],
      details: [
        {
          id: 'cron',
          title: 'Cron and maintenance',
          items: [
            'Six fields: second minute hour day month weekday. No user or schedule timezone.',
            'Disabled schedules can preview potential times. Preview again after changes.',
            'Existing schedules cannot change task type. Deleting a schedule does not delete dictionary data. Configure rules and reading accounts before enabling sample collection.',
          ],
        },
      ],
    },
  },
}
