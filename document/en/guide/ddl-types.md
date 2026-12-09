# DDL type conversion reference (1.1.0)

[简体中文](../../zh-CN/guide/ddl-types.md) · [User guide](README.md)

This reference covers four-source/four-target type rules, unsupported categories and parameter limits. It is not a migration guarantee for every engine version, extension or data value. SQLite is a platform store only, not a source or DDL target. iDict exports one UTF-8 SQL file without moving data or executing against sources. Convertible types still require complete-object validation of constraints, indexes, row capacity and dependencies.

## Parameters and character policies

`—` means no reliable mapping: reject the containing object rather than silently omit a column. `n` is collected length, `p/s` are precision/scale, and `f′` is the lesser of source fractional seconds and the target limit (MySQL/PG 6, SQL Server 7, Oracle 9). Reductions warn. Aliases follow actual collected engine types.

Oracle defaults to STANDARD: ordinary sources use CHAR/VARCHAR2/CLOB and explicit national sources retain NCHAR/NVARCHAR2/NCLOB. UNICODE uses N types for all strings. Ordinary types depend on the target database character set, preferably AL32UTF8; N types depend on the national character set. Offline export does not connect to verify either. Oracle scalar strings treat empty text as NULL; N types do not remove that difference.

`u` below is the converted target length unit. Unknown/supplementary-capable character counts use up to two units for SQL Server or Oracle N types. Existing national-unit or byte-budget sources are not blindly doubled, nor are known BMP encodings. Oracle prefers char_length and retains BYTE/CHAR distinctions.

| Rule | MySQL | PostgreSQL | Oracle ordinary / national | SQL Server |
| --- | --- | --- | --- | --- |
| C: fixed text | u≤255 CHAR(u), otherwise V | u≤10485760 CHAR(u), otherwise TEXT | u≤500 CHAR(u CHAR) / u≤666 NCHAR(u), otherwise V | u≤4000 NCHAR(u), otherwise V |
| V: variable text | u≤16383 VARCHAR(u), also requiring row≤65535 bytes; larger bounded values use MEDIUMTEXT/LONGTEXT by utf8mb4 capacity | u≤10485760 VARCHAR(u), otherwise TEXT | u≤1000 VARCHAR2(u CHAR) / u≤1333 NVARCHAR2(u), otherwise CLOB/NCLOB | u≤4000 NVARCHAR(u), otherwise NVARCHAR(MAX) |
| T: large/unbounded text | LONGTEXT | TEXT | CLOB / NCLOB | NVARCHAR(MAX) |
| B: bounded binary | n≤4000 VARBINARY(n), otherwise LONGBLOB | BYTEA | n≤2000 RAW(n), otherwise BLOB | n≤8000 VARBINARY(n), otherwise VARBINARY(MAX) |
| B∞: large/unbounded binary | LONGBLOB | BYTEA | BLOB | VARBINARY(MAX) |
| F32 / F64 | FLOAT / DOUBLE | REAL / DOUBLE PRECISION | BINARY_FLOAT / BINARY_DOUBLE | REAL / FLOAT(53) |

Oracle thresholds conservatively budget four bytes per ordinary character and three per national unit; they are not legal maxima for every configuration. Source fixed BINARY is retained within MySQL≤255 or SQL Server≤8000. Fixed-width expansion, variable storage, LOB promotion and material capacity risks warn. Ordinary length conversion and character-set prerequisites are grouped notes. Large binary retains the conservative thresholds above.

## Fixed-point rule D

Calculate integer digits max(p−s,0) and fractional digits max(s,0). Target precision limits are MySQL 65, PG 1000 and Oracle/SQL Server 38, with MySQL scale limited to 30. Oracle preserves NUMBER(p,s), including negative/high scale, when p≤38, −84≤s≤127 and p−s≤126 fit.

Excess fractional capacity reduces scale and reserves a rounding carry, with a warning. Excess integer capacity uses approximate floating types or unqualified Oracle NUMBER only within a reliable range; otherwise conversion is rejected. Expanding negative/high scale for other targets warns about relaxed rounding/range rules. Unqualified Oracle NUMBER maps to PG NUMERIC or, with approximation warnings, MySQL DOUBLE/SQL Server FLOAT(53). Unbounded PG NUMERIC stays unsupported rather than guessing fixed precision.

## MySQL source

| Source type | PostgreSQL | Oracle | SQL Server | Notes |
| --- | --- | --- | --- | --- |
| TINYINT | SMALLINT | NUMBER(3,0) | SMALLINT | SQL Server TINYINT is unsigned and cannot hold negative source values. |
| TINYINT UNSIGNED | SMALLINT | NUMBER(3,0) | TINYINT | Warn when a widened type relaxes the nonnegative rule. |
| SMALLINT | SMALLINT | NUMBER(5,0) | SMALLINT | — |
| SMALLINT UNSIGNED | INTEGER | NUMBER(5,0) | INTEGER | Retain capacity and warn about relaxed unsigned restrictions. |
| MEDIUMINT / MEDIUMINT UNSIGNED | INTEGER | NUMBER(8,0) | INTEGER | The target range can be wider. |
| INT / INTEGER | INTEGER | NUMBER(10,0) | INTEGER | Display width is not numeric precision. |
| INT UNSIGNED | BIGINT | NUMBER(10,0) | BIGINT | — |
| BIGINT | BIGINT | NUMBER(19,0) | BIGINT | — |
| BIGINT UNSIGNED / SERIAL 基础类型 / SERIAL base type | DECIMAL(20,0) | NUMBER(20,0) | DECIMAL(20,0) | Automatic properties are separate; DOUBLE cannot preserve every integer. |
| BOOL / BOOLEAN → TINYINT(1) | SMALLINT | NUMBER(3,0) | SMALLINT | Do not infer a 0/1-only domain from display width (1). |
| DECIMAL / NUMERIC / DEC / FIXED(p,s) | D | D | D | Use collected DECIMAL metadata; relaxed UNSIGNED rules warn. |
| FLOAT / FLOAT(0..24) | REAL | BINARY_FLOAT | REAL | FLOAT(24) correctly uses single precision. |
| DOUBLE / DOUBLE PRECISION / FLOAT(25..53) | DOUBLE PRECISION | BINARY_DOUBLE | FLOAT(53) | The REAL alias follows the actual stored type. |
| FLOAT(M,D) / DOUBLE(M,D), UNSIGNED, ZEROFILL | F32 / F64 | F32 / F64 | F32 / F64 | Use base floating width and warn about relaxed M,D/range rules. |
| BIT(1) | BOOLEAN | NUMBER(1,0)+CHECK | BIT | Application representations of bits and booleans can differ. |
| CHAR(n) / VARCHAR(n) | C / V | C / V | C / V | Collect NATIONAL aliases through actual types and character sets. |
| TINYTEXT / TEXT / MEDIUMTEXT / LONGTEXT | T | T | T | Small text avoids generic warnings; LONGTEXT to smaller targets retains capacity warnings. |
| BINARY(n) / VARBINARY(n) | B | B | B | Retain fixed BINARY within SQL Server capacity; otherwise warn about changed storage semantics. |
| TINYBLOB / BLOB / MEDIUMBLOB / LONGBLOB | B∞ | B∞ | B∞ | Binary capacity is separate from text encoding; capacity diagnostics remain. |
| DATE | DATE | DATE | DATE | Review zero dates and target ranges. |
| DATETIME(f) | TIMESTAMP(f′) | TIMESTAMP(f′) | DATETIME2(f′) | — |
| TIMESTAMP(f) | TIMESTAMP(f′) | TIMESTAMP(f′) | DATETIME2(f′) | Warn about changed MySQL session-timezone behavior. |
| TIME(f) | — | — | — | Can be negative or exceed 24 hours; never silently narrow to time of day. |
| YEAR | SMALLINT | NUMBER(4,0) | SMALLINT | Warn about relaxed year-range and special-zero rules. |
| JSON | JSON | CLOB / NCLOB | NVARCHAR(MAX) | Oracle follows the character policy; JSON storage/validation changes warn. |
| BIT(2..64), ENUM, SET, GEOMETRY/POINT/LINESTRING/POLYGON/MULTI*/GEOMETRYCOLLECTION | — | — | — | No general reliable mapping for bit strings, enumerations/sets or spatial semantics. |

## Oracle source

| Source type | MySQL | PostgreSQL | SQL Server | Notes |
| --- | --- | --- | --- | --- |
| NUMBER(p,s) | D | D | D | Includes negative scale and scale above precision; retain or warn according to target capacity. |
| NUMBER / NUMBER(*,s), p=null | DOUBLE | NUMERIC | FLOAT(53) | Approximate targets warn; fixed-scale rounding rules can be relaxed. |
| INTEGER / INT / SMALLINT / DECIMAL / NUMERIC | D | D | D | Use actual NUMBER metadata, not an integer width guessed from aliases. |
| FLOAT(p) / REAL / DOUBLE PRECISION | DOUBLE | NUMERIC | FLOAT(53) | Oracle FLOAT is a NUMBER subtype with binary precision p; approximate targets can lose significant digits. |
| BINARY_FLOAT | FLOAT | REAL | REAL | Do not assume cross-target equivalence for NaN/Infinity. |
| BINARY_DOUBLE | DOUBLE | DOUBLE PRECISION | FLOAT(53) | — |
| CHAR(n BYTE/CHAR) / VARCHAR2(n BYTE/CHAR) / VARCHAR | C / V | C / V | C / V | Use char_length while retaining byte/character unit distinctions. |
| NCHAR(n) / NVARCHAR2(n) | C / V | C / V | C / V | National-character units are not blindly treated as arbitrary code points. |
| CLOB / NCLOB / LONG | T | T | T | LONG is supported; possible large-capacity reductions still warn. |
| RAW(n) | B | B | B | — |
| BLOB / LONG RAW | B∞ | B∞ | B∞ | LONG RAW is supported as binary, not character text. |
| DATE | DATETIME(0) | TIMESTAMP(0) | DATETIME2(0) | Oracle DATE includes time of day. |
| TIMESTAMP(f) | DATETIME(f′) | TIMESTAMP(f′) | DATETIME2(f′) | — |
| TIMESTAMP(f) WITH TIME ZONE / WITH LOCAL TIME ZONE | — | TIMESTAMP(f′) WITH TIME ZONE | DATETIMEOFFSET(f′) | Region names, offsets and database/session display rules are not fully equivalent. |
| INTERVAL YEAR TO MONTH / DAY TO SECOND, ROWID/UROWID, BFILE | — | — | — | Intervals, row locators and external-file references are not automatically converted to plain text. |
| XMLTYPE, ANYTYPE/ANYDATA/ANYDATASET, URI*, SDO_GEOMETRY, OBJECT/REF/VARRAY/nested table/UDT | — | — | — | New collection records type owners; complex dependencies and semantics need dedicated rules. |
| 新版 SQL BOOLEAN / JSON / VECTOR / newer SQL BOOLEAN / JSON / VECTOR | — | — | — | Outside the Oracle 11g SQL compatibility baseline. |

## PostgreSQL source

| Source type | MySQL | Oracle | SQL Server | Notes |
| --- | --- | --- | --- | --- |
| SMALLINT / INT2 | SMALLINT | NUMBER(5,0) | SMALLINT | — |
| INTEGER / INT / INT4 | INTEGER | NUMBER(10,0) | INTEGER | — |
| BIGINT / INT8 | BIGINT | NUMBER(19,0) | BIGINT | — |
| SMALLSERIAL / SERIAL / BIGSERIAL | 对应整数 / integer | 对应 NUMBER / NUMBER | 对应整数 / integer | Collected as integer plus defaults; sequence behavior is not automatically preserved. |
| NUMERIC / DECIMAL(p,s) | D | D | D | Newer negative-scale forms follow source metadata while target syntax remains PG12-compatible. |
| NUMERIC / DECIMAL, p/s=null | — | — | — | Unbounded numeric ranges cannot be guessed as a fixed DECIMAL. |
| MONEY | DECIMAL(19,s) | NUMBER(19,s) | DECIMAL(19,s) | Requires collected money_scale; old snapshots without it are rejected and can be enriched by incremental sync. |
| REAL / FLOAT4 | FLOAT | BINARY_FLOAT | REAL | — |
| DOUBLE PRECISION / FLOAT8 / resolved FLOAT(p) | DOUBLE | BINARY_DOUBLE | FLOAT(53) | — |
| BOOLEAN / BOOL / BIT(1) | TINYINT(1)+CHECK | NUMBER(1,0)+CHECK | BIT | MySQL before 8.0.16 does not enforce CHECK; review bit-string application representation. |
| CHARACTER(n) / CHAR(n) / VARCHAR(n) / CHARACTER VARYING(n) | C / V | C / V | C / V | — |
| TEXT / unbounded VARCHAR / CHARACTER VARYING | T | T | T | Unbounded declarations still have engine capacity limits. |
| NAME / internal "char" | — | — | — | Internal type identities/lengths differ from ordinary CHAR(n). |
| BYTEA | B∞ | B∞ | B∞ | — |
| DATE | DATE | DATE | DATE | Review infinity, BC dates and target ranges. |
| TIMESTAMP(f) WITHOUT TIME ZONE | DATETIME(f′) | TIMESTAMP(f′) | DATETIME2(f′) | — |
| TIMESTAMP(f) WITH TIME ZONE / TIMESTAMPTZ | — | TIMESTAMP(f′) WITH TIME ZONE | DATETIMEOFFSET(f′) | Preserving an instant does not preserve the original input region/offset. |
| TIME(f) WITHOUT TIME ZONE | TIME(f′) | — | TIME(f′) | Warn about the reduced 24:00:00 boundary on SQL Server. |
| TIME(f) WITH TIME ZONE / TIMETZ / INTERVAL | — | — | — | Do not silently discard zones or mixed month/day/second semantics. |
| UUID | CHAR(36) | CHAR(36) | UNIQUEIDENTIFIER | Ordering, automatic generation and binary layout are separate. |
| JSON / JSONB | JSON | CLOB / NCLOB | NVARCHAR(MAX) | Retain validation and storage-change diagnostics. |
| BIT(n>1) / BIT VARYING / VARBIT, JSONPATH, XML, INET/CIDR/MACADDR/MACADDR8 | — | — | — | No text fallback that hides operation, validation or dependency differences. |
| POINT/LINE/LSEG/BOX/PATH/POLYGON/CIRCLE, TSVECTOR/TSQUERY, *RANGE/*MULTIRANGE | — | — | — | Geometry, text search and range types need dedicated rules. |
| ARRAY, ENUM, DOMAIN, composite/extension types, OID/REG*/XID/XID8/CID/TID/PG_LSN | — | — | — | Do not claim complete conversion without array dimensions, dependencies or system-object identities. |
| RECORD / VOID / ANY* / CSTRING / INTERNAL / TRIGGER | — | — | — | Pseudo-types are not treated as ordinary table columns. |

## SQL Server source

| Source type | MySQL | PostgreSQL | Oracle | Notes |
| --- | --- | --- | --- | --- |
| TINYINT | TINYINT UNSIGNED | SMALLINT | NUMBER(3,0) | Source range is 0..255. |
| SMALLINT | SMALLINT | SMALLINT | NUMBER(5,0) | — |
| INT / INTEGER | INTEGER | INTEGER | NUMBER(10,0) | — |
| BIGINT | BIGINT | BIGINT | NUMBER(19,0) | — |
| BIT | TINYINT(1)+CHECK | BOOLEAN | NUMBER(1,0)+CHECK | — |
| DECIMAL / NUMERIC(p,s) | D | D | D | — |
| MONEY / SMALLMONEY | DECIMAL(19,4) / (10,4) | NUMERIC(19,4) / (10,4) | NUMBER(19,4) / (10,4) | Retain collected scale without inferring a currency. |
| REAL / FLOAT(1..24) | FLOAT | REAL | BINARY_FLOAT | — |
| FLOAT(25..53) / FLOAT | DOUBLE | DOUBLE PRECISION | BINARY_DOUBLE | — |
| CHAR(n) / VARCHAR(n) | C / V | C / V | C / V | Source length is a byte budget. |
| NCHAR(n) / NVARCHAR(n) | C / V | C / V | C / V | Source length uses UTF-16 units; Oracle retains N types by default. |
| VARCHAR(MAX) / NVARCHAR(MAX) / TEXT / NTEXT | T | T | T | Oracle uses CLOB for ordinary sources and NCLOB for national sources; ordinary byte text to MySQL still warns about encoding-expansion capacity. |
| BINARY(n) / VARBINARY(n) | B | B | B | MySQL retains BINARY when n≤255; other fixed-to-variable changes warn. |
| VARBINARY(MAX) / IMAGE | B∞ | B∞ | B∞ | — |
| ROWVERSION / TIMESTAMP | VARBINARY(8) | BYTEA | RAW(8) | Binary row version, not a date; loss of automatic changes warns. |
| DATE | DATE | DATE | DATE | — |
| DATETIME / SMALLDATETIME | DATETIME(f′) | TIMESTAMP(f′) | TIMESTAMP(f′) | Warn about relaxed original 1/300-second or whole-minute rounding. |
| DATETIME2(f) | DATETIME(f′) | TIMESTAMP(f′) | TIMESTAMP(f′) | — |
| DATETIMEOFFSET(f) | — | TIMESTAMP(f′) WITH TIME ZONE | TIMESTAMP(f′) WITH TIME ZONE | Zoned targets still require offset/display semantic review. |
| TIME(f) | TIME(f′) | TIME(f′) | — | Oracle has no standalone time-of-day TIME type. |
| UNIQUEIDENTIFIER | CHAR(36) | UUID | CHAR(36) | — |
| SYSNAME, XML/typed XML, SQL_VARIANT, GEOMETRY/GEOGRAPHY/HIERARCHYID, alias/CLR UDT | — | — | — | Do not guess base types of aliases or omit complex definition dependencies. |
| CURSOR / TABLE / newer native JSON / VECTOR | — | — | — | The first two are not ordinary columns; newer features are outside the 2016 baseline. |

## Same-dialect reconstruction and limits

Same-dialect exports retain source types where supported and do not apply the cross-database rules above. This reconstructs a supported subset, not a complete database backup.

| Dialect | Type whitelist summary | Major exclusions |
| --- | --- | --- |
| MySQL | Integers, fixed/floating numerics, BIT/BOOL, strings/binary and TEXT/BLOB, date/time/YEAR, JSON, permitted numeric parameters and UNSIGNED/ZEROFILL | ENUM/SET, spatial and unknown extensions; no general zero-length boundary guarantee |
| PostgreSQL | Integers, BOOLEAN, fixed/floating/MONEY, strings/TEXT/BYTEA, UUID/JSON/JSONB/XML, INET/CIDR/MACADDR/MACADDR8, BIT/VARBIT, date/time and array suffixes of permitted types | INTERVAL, geometry, text search, ranges, ENUM/DOMAIN/composites, JSONPATH and system-identity types |
| Oracle | NUMBER/FLOAT/BINARY_FLOAT/BINARY_DOUBLE, DATE/TIMESTAMP and zoned variants, CHAR/VARCHAR2/NCHAR/NVARCHAR2, RAW/CLOB/NCLOB/BLOB, LONG/LONG RAW, ROWID/UROWID | INTERVAL/BFILE/XMLTYPE, object/collection and other complex types |
| SQL Server | Integers/BIT, MONEY/SMALLMONEY, fixed/floating types, date/time, UNIQUEIDENTIFIER/XML, strings/binary/MAX, TEXT/NTEXT/IMAGE, ROWVERSION/TIMESTAMP | Alias/CLR UDT, spatial, hierarchy and SQL_VARIANT; accepting an XML name does not reconstruct typed-XML dependencies |

Defaults, identity/sequences, generated columns, collation, indexes and integrity constraints are checked separately. Invalid LOB keys, incompatible foreign-key types and clearly excessive key/row capacities are rejected. MySQL before 8.0.16 does not enforce CHECK; Oracle 11g lacks native SQL BOOLEAN/identity, so newer syntax cannot establish compatibility. Validate NaN/Infinity, zero dates, BC dates, trailing spaces and target comparison behavior against actual data.

Equal severity, reason and type family are grouped, retaining every object/member/parameter. General notes do not count as warnings. Actual precision/capacity/empty-string/timezone/automatic-behavior changes remain explicit. Normal incremental collection can add money_scale and type identity without clearing or rebuilding sources. See the [1.1.0 verification record](../development/release-1.1.0.md) for executed scope.
