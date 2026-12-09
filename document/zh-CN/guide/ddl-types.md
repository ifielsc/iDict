# DDL 类型转换参考（1.1.0）

[English](../../en/guide/ddl-types.md) · [使用指南](README.md)

本清单覆盖四种来源和四种目标的类型规则、未支持类型及参数边界；不是所有数据库版本、扩展类型或任意数据值的迁移保证。SQLite 仅为平台库，不是来源或 DDL 目标。iDict 只导出单个 UTF-8 SQL 文件，不迁移数据或执行到源库。类型可转换后仍需检查完整对象的约束、索引、整行容量和依赖。

## 参数与字符策略

`—` 表示无可靠映射，拒绝所属对象，不静默丢字段。`n` 为采集的长度，`p/s` 为 precision/scale，`f′` 为来源小数秒位数与目标上限的较小者（MySQL/PG 6，SQL Server 7，Oracle 9）；减少位数会警告。别名按数据库实际采集形式归一。

Oracle 默认 STANDARD：普通来源 CHAR/VARCHAR2/CLOB，明确的国家字符来源保持 NCHAR/NVARCHAR2/NCLOB；UNICODE 策略对所有字符串使用 N 类型。普通类型依赖目标数据库字符集，建议 AL32UTF8；N 类型依赖国家字符集。离线导出没有连接验证目标字符集。Oracle 短字符串空串视为 NULL，N 类型也不能消除此差异。

下表 `u` 是换算后的目标长度单位。未知/可含补充字符的字符计数转 SQL Server 或 Oracle N 类型时按最多 2 个单位核算；来源已用国家字符单位或字节预算时不盲目翻倍。已知 BMP 字符集不重复扩大。Oracle 优先 char_length，保留 BYTE/CHAR 区别。

| 规则 | MySQL | PostgreSQL | Oracle 普通 / 国家字符 | SQL Server |
| --- | --- | --- | --- | --- |
| C：定长文本 | u≤255 CHAR(u)，否则 V | u≤10485760 CHAR(u)，否则 TEXT | u≤500 CHAR(u CHAR) / u≤666 NCHAR(u)，否则 V | u≤4000 NCHAR(u)，否则 V |
| V：变长文本 | u≤16383 VARCHAR(u)，仍需整行≤65535 字节；更长按 utf8mb4 容量选 MEDIUMTEXT/LONGTEXT | u≤10485760 VARCHAR(u)，否则 TEXT | u≤1000 VARCHAR2(u CHAR) / u≤1333 NVARCHAR2(u)，否则 CLOB/NCLOB | u≤4000 NVARCHAR(u)，否则 NVARCHAR(MAX) |
| T：大/无界文本 | LONGTEXT | TEXT | CLOB / NCLOB | NVARCHAR(MAX) |
| B：有长度二进制 | n≤4000 VARBINARY(n)，否则 LONGBLOB | BYTEA | n≤2000 RAW(n)，否则 BLOB | n≤8000 VARBINARY(n)，否则 VARBINARY(MAX) |
| B∞：大/无界二进制 | LONGBLOB | BYTEA | BLOB | VARBINARY(MAX) |
| F32 / F64 | FLOAT / DOUBLE | REAL / DOUBLE PRECISION | BINARY_FLOAT / BINARY_DOUBLE | REAL / FLOAT(53) |

Oracle 阈值按普通 4 字节/字符、国家字符 3 字节/单位保守预算，不等于所有配置下的法定最大值。源固定 BINARY 在 MySQL≤255 或 SQL Server≤8000 时优先保留 BINARY(n)。定长扩展、变长化、LOB 升级及实际容量风险保留警告，普通长度换算与字符集前提归并为说明。大二进制仍使用上述保守阈值。

## 定点数 D

按整数位 max(p−s,0) 和小数位 max(s,0) 计算。目标 precision 上限为 MySQL 65、PG 1000、Oracle/SQL Server 38；MySQL scale 上限 30。Oracle 能容纳 p≤38、−84≤s≤127、p−s≤126 时优先保留 NUMBER(p,s)，包括负 scale 和 scale>p。

超出小数容量时减少 scale 并预留舍入进位空间，明确警告；超出整数容量时仅在可靠值域内退为近似浮点或 Oracle 无参 NUMBER，仍超界则拒绝。其他目标展开负 scale/高 scale 会提示舍入或范围规则放宽。无参 Oracle NUMBER 转 PG NUMERIC，转 MySQL DOUBLE/SQL Server FLOAT(53) 提示近似损失；无界 PG NUMERIC 继续拒绝，不猜固定精度。

## MySQL 来源

| 来源类型 | PostgreSQL | Oracle | SQL Server | 说明 |
| --- | --- | --- | --- | --- |
| TINYINT | SMALLINT | NUMBER(3,0) | SMALLINT | SQL Server TINYINT 无符号，不能承载来源负数。 |
| TINYINT UNSIGNED | SMALLINT | NUMBER(3,0) | TINYINT | 扩大类型时提示非负规则放宽。 |
| SMALLINT | SMALLINT | NUMBER(5,0) | SMALLINT | — |
| SMALLINT UNSIGNED | INTEGER | NUMBER(5,0) | INTEGER | 保留容量，提示无符号限制放宽。 |
| MEDIUMINT / MEDIUMINT UNSIGNED | INTEGER | NUMBER(8,0) | INTEGER | 目标范围可能更宽。 |
| INT / INTEGER | INTEGER | NUMBER(10,0) | INTEGER | 显示宽度不是数值精度。 |
| INT UNSIGNED | BIGINT | NUMBER(10,0) | BIGINT | — |
| BIGINT | BIGINT | NUMBER(19,0) | BIGINT | — |
| BIGINT UNSIGNED / SERIAL 基础类型 / SERIAL base type | DECIMAL(20,0) | NUMBER(20,0) | DECIMAL(20,0) | 自增等属性另行处理，不能用 DOUBLE 保留所有整数。 |
| BOOL / BOOLEAN → TINYINT(1) | SMALLINT | NUMBER(3,0) | SMALLINT | 不凭显示宽度 (1) 推断只能有 0/1。 |
| DECIMAL / NUMERIC / DEC / FIXED(p,s) | D | D | D | 按实际采集的 DECIMAL 归一；UNSIGNED 放宽会警告。 |
| FLOAT / FLOAT(0..24) | REAL | BINARY_FLOAT | REAL | FLOAT(24) 已按单精度修正。 |
| DOUBLE / DOUBLE PRECISION / FLOAT(25..53) | DOUBLE PRECISION | BINARY_DOUBLE | FLOAT(53) | REAL 别名以实际存储类型为准。 |
| FLOAT(M,D) / DOUBLE(M,D), UNSIGNED, ZEROFILL | F32 / F64 | F32 / F64 | F32 / F64 | 按基础浮点宽度，警告 M,D/范围规则放宽。 |
| BIT(1) | BOOLEAN | NUMBER(1,0)+CHECK | BIT | 位值与布尔的应用表示仍可能不同。 |
| CHAR(n) / VARCHAR(n) | C / V | C / V | C / V | NATIONAL 别名按实际字符类型及字符集采集。 |
| TINYTEXT / TEXT / MEDIUMTEXT / LONGTEXT | T | T | T | 小文本不泛泛警告；LONGTEXT 转较小容量目标保留提醒。 |
| BINARY(n) / VARBINARY(n) | B | B | B | 固定 BINARY 在 SQL Server 容量内保留，否则提示存储变化。 |
| TINYBLOB / BLOB / MEDIUMBLOB / LONGBLOB | B∞ | B∞ | B∞ | 二进制容量与文本编码无关，容量提醒单独保留。 |
| DATE | DATE | DATE | DATE | 零日期及目标范围需核对。 |
| DATETIME(f) | TIMESTAMP(f′) | TIMESTAMP(f′) | DATETIME2(f′) | — |
| TIMESTAMP(f) | TIMESTAMP(f′) | TIMESTAMP(f′) | DATETIME2(f′) | 保留 MySQL 会话时区行为变化警告。 |
| TIME(f) | — | — | — | 可为负数和超过 24 小时；不自动截成日内时间。 |
| YEAR | SMALLINT | NUMBER(4,0) | SMALLINT | 警告年份范围和特殊 0 值规则放宽。 |
| JSON | JSON | CLOB / NCLOB | NVARCHAR(MAX) | Oracle 按字符策略选择；保留 JSON 存储/校验变化警告。 |
| BIT(2..64), ENUM, SET, GEOMETRY/POINT/LINESTRING/POLYGON/MULTI*/GEOMETRYCOLLECTION | — | — | — | 位串、枚举集合、空间语义无可靠通用自动映射。 |

## Oracle 来源

| 来源类型 | MySQL | PostgreSQL | SQL Server | 说明 |
| --- | --- | --- | --- | --- |
| NUMBER(p,s) | D | D | D | 包括负 scale 和 scale>precision；按目标容量保留或警告。 |
| NUMBER / NUMBER(*,s), p=null | DOUBLE | NUMERIC | FLOAT(53) | 近似目标明确警告；固定 scale 舍入规则可能放宽。 |
| INTEGER / INT / SMALLINT / DECIMAL / NUMERIC | D | D | D | 按实际 NUMBER 元数据，不按别名猜整数宽度。 |
| FLOAT(p) / REAL / DOUBLE PRECISION | DOUBLE | NUMERIC | FLOAT(53) | Oracle FLOAT 是 NUMBER 子类型，p 是二进制精度；近似目标可能损失有效数字。 |
| BINARY_FLOAT | FLOAT | REAL | REAL | 特殊 NaN/Infinity 值不能假设跨目标等价。 |
| BINARY_DOUBLE | DOUBLE | DOUBLE PRECISION | FLOAT(53) | — |
| CHAR(n BYTE/CHAR) / VARCHAR2(n BYTE/CHAR) / VARCHAR | C / V | C / V | C / V | 使用 char_length 并保留字节/字符单位区别。 |
| NCHAR(n) / NVARCHAR2(n) | C / V | C / V | C / V | 国家字符长度单位不能盲目视为任意字符数。 |
| CLOB / NCLOB / LONG | T | T | T | LONG 已接入；大容量缩小仍警告。 |
| RAW(n) | B | B | B | — |
| BLOB / LONG RAW | B∞ | B∞ | B∞ | LONG RAW 已接入，不作为字符文本。 |
| DATE | DATETIME(0) | TIMESTAMP(0) | DATETIME2(0) | Oracle DATE 含时分秒。 |
| TIMESTAMP(f) | DATETIME(f′) | TIMESTAMP(f′) | DATETIME2(f′) | — |
| TIMESTAMP(f) WITH TIME ZONE / WITH LOCAL TIME ZONE | — | TIMESTAMP(f′) WITH TIME ZONE | DATETIMEOFFSET(f′) | 区域名、偏移、数据库/会话时区显示并不完全等价。 |
| INTERVAL YEAR TO MONTH / DAY TO SECOND, ROWID/UROWID, BFILE | — | — | — | 时长、行定位器和外部文件引用不自动改为普通文本。 |
| XMLTYPE, ANYTYPE/ANYDATA/ANYDATASET, URI*, SDO_GEOMETRY, OBJECT/REF/VARRAY/nested table/UDT | — | — | — | 新采集标记类型 owner；复杂依赖和语义需专项规则。 |
| 新版 SQL BOOLEAN / JSON / VECTOR / newer SQL BOOLEAN / JSON / VECTOR | — | — | — | 不在 Oracle 11g SQL 基线的保证内。 |

## PostgreSQL 来源

| 来源类型 | MySQL | Oracle | SQL Server | 说明 |
| --- | --- | --- | --- | --- |
| SMALLINT / INT2 | SMALLINT | NUMBER(5,0) | SMALLINT | — |
| INTEGER / INT / INT4 | INTEGER | NUMBER(10,0) | INTEGER | — |
| BIGINT / INT8 | BIGINT | NUMBER(19,0) | BIGINT | — |
| SMALLSERIAL / SERIAL / BIGSERIAL | 对应整数 / integer | 对应 NUMBER / NUMBER | 对应整数 / integer | 实际采集为整数及默认值；序列行为不随基本类型自动保留。 |
| NUMERIC / DECIMAL(p,s) | D | D | D | 新版负 scale 等按源元数据处理，目标仍兼容 PG12 基线。 |
| NUMERIC / DECIMAL, p/s=null | — | — | — | 无界数值范围不能任意猜成固定 DECIMAL。 |
| MONEY | DECIMAL(19,s) | NUMBER(19,s) | DECIMAL(19,s) | 需采集 money_scale；旧快照缺失时拒绝，正常增量同步补齐。 |
| REAL / FLOAT4 | FLOAT | BINARY_FLOAT | REAL | — |
| DOUBLE PRECISION / FLOAT8 / resolved FLOAT(p) | DOUBLE | BINARY_DOUBLE | FLOAT(53) | — |
| BOOLEAN / BOOL / BIT(1) | TINYINT(1)+CHECK | NUMBER(1,0)+CHECK | BIT | MySQL 8.0.16 前 CHECK 不执行；位串应用表示需核对。 |
| CHARACTER(n) / CHAR(n) / VARCHAR(n) / CHARACTER VARYING(n) | C / V | C / V | C / V | — |
| TEXT / unbounded VARCHAR / CHARACTER VARYING | T | T | T | 无界声明仍有数据库容量上限。 |
| NAME / internal "char" | — | — | — | 内部类型身份和长度不同，不套用普通 CHAR(n)。 |
| BYTEA | B∞ | B∞ | B∞ | — |
| DATE | DATE | DATE | DATE | infinity、BC 和目标日期范围需核对。 |
| TIMESTAMP(f) WITHOUT TIME ZONE | DATETIME(f′) | TIMESTAMP(f′) | DATETIME2(f′) | — |
| TIMESTAMP(f) WITH TIME ZONE / TIMESTAMPTZ | — | TIMESTAMP(f′) WITH TIME ZONE | DATETIMEOFFSET(f′) | 保存时间点不等于保存原输入区域名/偏移。 |
| TIME(f) WITHOUT TIME ZONE | TIME(f′) | — | TIME(f′) | 转 SQL Server 警告 24:00:00 边界缩小。 |
| TIME(f) WITH TIME ZONE / TIMETZ / INTERVAL | — | — | — | 不静默丢弃时区或混合月/日/秒语义。 |
| UUID | CHAR(36) | CHAR(36) | UNIQUEIDENTIFIER | 排序、自动生成及二进制排列不保证相同。 |
| JSON / JSONB | JSON | CLOB / NCLOB | NVARCHAR(MAX) | 保留结构校验和存储差异提醒。 |
| BIT(n>1) / BIT VARYING / VARBIT, JSONPATH, XML, INET/CIDR/MACADDR/MACADDR8 | — | — | — | 不以文本兜底掩盖操作、校验和依赖差异。 |
| POINT/LINE/LSEG/BOX/PATH/POLYGON/CIRCLE, TSVECTOR/TSQUERY, *RANGE/*MULTIRANGE | — | — | — | 几何、全文和范围类型需专门规则。 |
| ARRAY, ENUM, DOMAIN, composite/extension types, OID/REG*/XID/XID8/CID/TID/PG_LSN | — | — | — | 不保留数组维度/依赖/系统对象身份时不假装完整转换。 |
| RECORD / VOID / ANY* / CSTRING / INTERNAL / TRIGGER | — | — | — | 伪类型不作为普通表字段转换。 |

## SQL Server 来源

| 来源类型 | MySQL | PostgreSQL | Oracle | 说明 |
| --- | --- | --- | --- | --- |
| TINYINT | TINYINT UNSIGNED | SMALLINT | NUMBER(3,0) | 来源范围 0..255。 |
| SMALLINT | SMALLINT | SMALLINT | NUMBER(5,0) | — |
| INT / INTEGER | INTEGER | INTEGER | NUMBER(10,0) | — |
| BIGINT | BIGINT | BIGINT | NUMBER(19,0) | — |
| BIT | TINYINT(1)+CHECK | BOOLEAN | NUMBER(1,0)+CHECK | — |
| DECIMAL / NUMERIC(p,s) | D | D | D | — |
| MONEY / SMALLMONEY | DECIMAL(19,4) / (10,4) | NUMERIC(19,4) / (10,4) | NUMBER(19,4) / (10,4) | 保留采集的小数位，不推断币种。 |
| REAL / FLOAT(1..24) | FLOAT | REAL | BINARY_FLOAT | — |
| FLOAT(25..53) / FLOAT | DOUBLE | DOUBLE PRECISION | BINARY_DOUBLE | — |
| CHAR(n) / VARCHAR(n) | C / V | C / V | C / V | 源长度为字节预算。 |
| NCHAR(n) / NVARCHAR(n) | C / V | C / V | C / V | 源长度为 UTF-16 单元；Oracle 默认保留 N 类型。 |
| VARCHAR(MAX) / NVARCHAR(MAX) / TEXT / NTEXT | T | T | T | Oracle 普通来源 CLOB，国家字符来源 NCLOB；普通字节文本转 MySQL 仍警告编码展开容量。 |
| BINARY(n) / VARBINARY(n) | B | B | B | MySQL n≤255 可保留 BINARY；其他固定转变长提示。 |
| VARBINARY(MAX) / IMAGE | B∞ | B∞ | B∞ | — |
| ROWVERSION / TIMESTAMP | VARBINARY(8) | BYTEA | RAW(8) | 二进制行版本，不是日期；自动变化行为丢失会警告。 |
| DATE | DATE | DATE | DATE | — |
| DATETIME / SMALLDATETIME | DATETIME(f′) | TIMESTAMP(f′) | TIMESTAMP(f′) | 警告原 1/300 秒或整分钟舍入规则放宽。 |
| DATETIME2(f) | DATETIME(f′) | TIMESTAMP(f′) | TIMESTAMP(f′) | — |
| DATETIMEOFFSET(f) | — | TIMESTAMP(f′) WITH TIME ZONE | TIMESTAMP(f′) WITH TIME ZONE | 有时区目标仍需核对偏移和显示语义。 |
| TIME(f) | TIME(f′) | TIME(f′) | — | Oracle 无独立日内 TIME。 |
| UNIQUEIDENTIFIER | CHAR(36) | UUID | CHAR(36) | — |
| SYSNAME, XML/typed XML, SQL_VARIANT, GEOMETRY/GEOGRAPHY/HIERARCHYID, alias/CLR UDT | — | — | — | 不猜用户别名的基础类型，也不省略复杂定义依赖。 |
| CURSOR / TABLE / newer native JSON / VECTOR | — | — | — | 前两项不是普通字段；新版能力不在 2016 基线承诺内。 |

## 同方言重建与边界

同库方向优先保留源类型，不使用上述跨库映射；它是受支持子集重建，不是数据库完整备份。

| 方言 | 类型白名单概要 | 主要未支持项 |
| --- | --- | --- |
| MySQL | 整数、定点/浮点、BIT/BOOL、字符/二进制及 TEXT/BLOB、日期时间/YEAR、JSON、允许的数字参数与 UNSIGNED/ZEROFILL | ENUM/SET、空间和未知扩展；零长度边界不作通用保证 |
| PostgreSQL | 整数、BOOLEAN、定点/浮点/MONEY、字符/TEXT/BYTEA、UUID/JSON/JSONB/XML、INET/CIDR/MACADDR/MACADDR8、BIT/VARBIT、日期时间及允许类型的数组后缀 | INTERVAL、几何、全文、范围、ENUM/DOMAIN/复合、JSONPATH 和系统身份类型 |
| Oracle | NUMBER/FLOAT/BINARY_FLOAT/BINARY_DOUBLE、DATE/TIMESTAMP 及时区变体、CHAR/VARCHAR2/NCHAR/NVARCHAR2、RAW/CLOB/NCLOB/BLOB、LONG/LONG RAW、ROWID/UROWID | INTERVAL/BFILE/XMLTYPE、对象和集合等复杂类型 |
| SQL Server | 整数/BIT、MONEY/SMALLMONEY、定点/浮点、日期时间、UNIQUEIDENTIFIER/XML、字符/二进制/MAX、TEXT/NTEXT/IMAGE、ROWVERSION/TIMESTAMP | alias/CLR UDT、空间、层级和 SQL_VARIANT；typed XML 依赖不因名称允许而自动完整重建 |

默认值、自增/序列、生成列、排序规则、索引及完整性约束另行检查。转 LOB 后不能生成合法键、外键类型不一致、键或整行明显超限时会拒绝。MySQL 8.0.16 以前不执行 CHECK；Oracle 11g 不支持原生 SQL BOOLEAN/identity，不能用新版语法冒充兼容。NaN/Infinity、零日期、BC、尾随空格和目标排序行为仍需用实际数据核对。

相同严重级别、原因和类型族合并，完整对象/字段/参数保留在子项。一般说明不计警告，真实精度/容量/空串/时区/自动行为变化不能静默省略。新采集可补 money_scale 和类型身份，使用正常增量同步，不清空或重建数据源。实际验收范围见[1.1.0 验收记录](../development/release-1.1.0.md)。
