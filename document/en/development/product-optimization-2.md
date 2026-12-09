# Second product optimization

[简体中文](../../zh-CN/development/product-optimization-2.md) · [Design home](../design/README.md)

On 2026-12-07 the user authorized local implementation and preview. The product version remains 1.0.0; no Git commit, installer release or website deployment is authorized. This page records current contracts. Execution results belong to this round's independent runtime report, without inheriting earlier database-matrix conclusions.

## Business update time

The API name `businessUpdatedAt` and String type remain unchanged, with nullable descriptive-text semantics. Allow at most 128 UTF-16 units, reject control characters, line breaks and Unicode line/paragraph separators, and trim surrounding whitespace; blank becomes null. Management editing, portal reading and document exports preserve the same text without translation or date parsing. Synchronization, sampling, annotation edits, tasks and audits retain server-local timestamps.

Each of the five platform vendors adds `V2__business_update_text.sql` under release `db/release/<vendor>/`, leaving V1 frozen. Existing timestamps become the previous API's second-resolution date text, null stays null, and revisions and other annotation fields remain intact. SQLite retains its text column; MySQL/PostgreSQL use VARCHAR(128), and Oracle/SQL Server use their Unicode text types. New installations execute V1 then V2.

Stop the instance and back up the complete platform database and runtime resources before upgrading; verify a copy first. Migration requires no source resynchronization and removes no objects or annotations. Free text cannot be downgraded in place to the old timestamp model: rollback requires the matching pre-upgrade database, resources and application, not merely the old JAR. DDL transaction behavior differs on MySQL, Oracle and other vendors; retain failure evidence and restore backups after an interrupted upgrade instead of manually skipping migration.

## Addresses and recent visits

Object URLs use `/portal?source=<id>&object=<resourceKey>`. Identity includes source scope plus original catalog/schema/type/name, avoiding cross-source collisions and retaining existing same-name recreation semantics. Search, scope, target, category, page, page size and detail tab enter query parameters as needed. Object navigation pushes history; default-source initialization, normalization and tab changes replace the current entry. Refresh, direct entry and browser back/forward restore from the address; successful sign-in returns to a validated internal destination. Denied, hidden or deleted objects show unavailable rather than opening another object. Browser navigation state stores the originating list and scroll position; copied links need not carry transient values.

Primary search, administration, theme and language controls stay aligned. A roughly 24px “Recent visits” row below search retains four successfully opened objects, deduplicated and most recent first. Use the effective business name or physical name, with source, schema and full name in the tooltip. Mark the current object; truncate desktop labels and allow a single horizontal row on mobile. These are object visits, not search terms.

Account-ID-scoped sessionStorage contains only sourceId/resourceKey, never remarks, samples or credentials. Restore labels through authorized API requests. Sign-out, account switches and permission changes clear visits; remove 403/404 entries, and degrade gracefully when storage is unavailable. There is no backend history table or cross-device synchronization. Back navigation still checks access; stale requests cannot replace the newly selected object. Query and export draft guards remain active.

## Complete source types

The backend adds a shared `displayType`, preserving rawType, length, precision, scale and dialect properties. Management fields, portal fields and PDF/Word/Excel use it; older clients retain the original properties. Never append parameters twice. Handle unqualified Oracle NUMBER, negative scale, NUMBER(*,s), FLOAT binary precision, BYTE/CHAR character semantics, SQL Server MAX and temporal fractional precision separately. Keep known type information when metadata is incomplete rather than inventing parameters.

Formatting neither rewrites stored metadata nor directly selects cross-database DDL types. MySQL collection additionally captures datetime_precision; older objects receive that extra metadata through their next normal incremental synchronization, without rebuilding a source.

## Compatible DDL types

Keep one conversion entry without strict/relaxed switches. Equivalent mappings generate normally. Reasonable conversions that change precision, length rules, capacity or storage retain columns and report notices. Types without a reliable mapping or integrity constraints that cannot be preserved still block their objects; never silently remove columns to produce a table.

| Source example | Target example | Behavior |
| --- | --- | --- |
| Oracle CHAR(10 CHAR) | MySQL CHAR(10) | Use character length; BYTE sources additionally report changed semantics |
| Oracle NUMBER(19,8) | MySQL DECIMAL(19,8) | Preserve precision and scale |
| Oracle FLOAT(126) | MySQL DOUBLE / SQL Server FLOAT(53) | Report approximate representation and precision changes; PostgreSQL uses NUMERIC |
| Oracle NUMBER(6,-2) | SQL Server DECIMAL(8,0) | Cover the value range and report relaxed rounding rules |
| Oracle NUMBER(38,35) | MySQL DECIMAL(34,30) | Reduce scale, reserve rounding carry space and report per column |
| MySQL BIGINT UNSIGNED | SQL Server DECIMAL(20,0) | Preserve the integer range and report relaxed sign rules |
| SQL Server NVARCHAR(MAX) | MySQL LONGTEXT | Capacity fits; ordinary VARCHAR(MAX)/TEXT separately warns about encoding expansion |
| PostgreSQL JSONB | Oracle CLOB (NCLOB with the Unicode policy) / SQL Server NVARCHAR(MAX) | Retain a content container and report validation/storage differences |
| Oracle TIMESTAMP(9) | MySQL DATETIME(6) | Report reduced fractional precision and date-range review |

Do not conflate FLOAT binary and decimal precision. MySQL FLOAT(24) and SQL Server FLOAT(24) follow their respective rules. Numbers outside reliable approximate ranges, arrays, user-defined types and mappings unable to preserve timezone semantics remain rejected. For older PostgreSQL snapshots that classified NOT NULL as OTHER, recognize only an exact single-column declaration whose column is already non-nullable. Preserve enforcement and report omission of its name without rewriting metadata. Other unknown constraints remain rejected. Report key columns converted to non-indexable large objects, obvious target key-length/column-count/row-width limits, and incompatible foreign-key types. Existing omission notices still apply to optional attributes such as defaults; cross-database MySQL large-text columns do not receive unreliable default expressions.

Preflight, export history and SQL headers share one report. Optional sourceType/targetType fields augment object, member and reason; older reports without them remain readable. Historical failures are not reinterpreted as successes. Universal lossless conversion is not promised. DDL remains one source and one UTF-8 SQL file, never executed against sources.

## Validation and release boundary

Checks cover V1→V2 value retention and repeat startup, text boundaries, logical-link authorization, account isolation and four-item deduplication, back/forward/refresh/invalid links/draft guards, both languages/themes and mobile layout, complete types and exports, and representative four-source×four-target mappings with explicit rejection. Unit-generated SQL is not native execution evidence; vendor upgrades and native CREATE execution require separately recorded versions, scope and omissions.

The local preview uses an independent backup copy of the previous demonstration platform database, with scheduling disabled and categories, rules, annotations and saved samples retained. Tests do not trigger source synchronization, sampling or querying. Before release, separately choose a release version and run five-platform upgrades, native target execution and value-boundary acceptance. Never overwrite released V1 scripts, tags or installers.

<a id="2026-12-08-character-strategies-and-grouped-diagnostics"></a>

## 2026-12-08 character strategies and grouped diagnostics

This section extends the current contract; its behavior requires independent tests in this iteration, not inherited native-database evidence. The desktop header with recent visits is 80px, keeping primary controls aligned at the original 64px header center; the history row is 24px. Mobile uses 132px and a 32px history row. Navigation and visit-record semantics are unchanged.

Oracle cross-dialect exports accept optional `oracleCharacterMode`: `STANDARD` (default) or `UNICODE`, only with DDL/CONVERT/ORACLE. Standard emits CHAR(n CHAR), VARCHAR2(n CHAR), CLOB; explicit source national character types remain national. Unicode uses NCHAR/NVARCHAR2/NCLOB. Standard requires a database character set covering the source (AL32UTF8 recommended); national types depend on the national character set. Native reconstruction does not apply cross-dialect policies.

Character sizing preserves source units. Character counts from unknown or supplementary-capable encodings use an upper bound of two units for SQL Server/Oracle national types; existing national units and byte budgets are not blindly doubled. Oracle standard types use a four-byte character bound (CHAR 500, VARCHAR2 1000), and national units a three-byte bound (NCHAR 666, NVARCHAR2 1333), followed by the appropriate LOB. MySQL utf8mb4 VARCHAR retains up to 16383 characters subject to whole-row checks; larger bounded text selects MEDIUMTEXT/LONGTEXT by capacity. Fixed-width expansion/relaxation and insufficient LOB capacity retain material warnings; routine unit conversion and charset prerequisites are notes. Offline export does not verify the target character set through a connection.

`DdlReport` retains issues and warningCount (WARNING occurrences) and adds groups containing code/severity/message/sourceFamily/targetFamily/issues. Severity, code and type family determine groups; children retain complete parameters. The UI shows warning group counts and distinct objects/locations; locations can be columns or constraints. INFO covers generic collation, charset prerequisites, unit conversion and omitted NOT NULL names; nullability is retained. ERROR and actual precision, capacity, timezone, empty-string and automatic-attribute losses remain visible. INFO-only exports are SUCCESS. Old reports without groups are grouped using their original severity without rewriting historical files or outcomes. SQL and preflight share grouping.

Added Oracle LONG/LONG RAW recognition, MySQL YEAR, the FLOAT(24) single-precision boundary, legacy DOUBLE(M,D)/unsigned float diagnostics and fixed binary preservation. PostgreSQL MONEY collects read-only `money_scale`; old snapshots missing it fail explicitly until normal incremental synchronization supplies it, without a rebuild. Oracle-compatible NUMBER negative/high scales are preserved. MySQL TIMESTAMP session-zone conversion, PostgreSQL 24:00 to SQL Server and lost ROWVERSION automation cannot be silently ignored.

No platform migration or V1/V2 change. The new request field is optional and old constructors remain available. Existing files are not rewritten; source type display and document exports do not use target mappings. ENUM/SET, arrays, spatial and complex user-defined types retain explicit support boundaries without a fallback to TEXT.

Oracle/PostgreSQL collection additionally records user-defined type identity so names containing char/text are not mistaken for built-in strings; unrecognized old snapshot names are rejected by source-dialect allowlists. Unbounded SQL Server non-national byte text may exceed MySQL LONGTEXT capacity after encoding expansion, so its capacity warning remains instead of treating every large-text conversion as equivalent.
