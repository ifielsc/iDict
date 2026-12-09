# iDict 1.1.0 release verification

[简体中文](../../zh-CN/development/release-1.1.0.md) · [Development home](README.md)

On 2026-12-09, the candidate-code checks below were executed. Installer, full GitHub CI and public-download/website verification remain in progress and are not passes. See [P6](p6.md) for historical 1.0.0 evidence.

| Scope | Current result |
| --- | --- |
| Full engineering gate | 270 Java tests executed successfully, 17 conditional skips, zero failures; 45 frontend unit tests plus types/lint/build; documentation, version and nine-module structure passed |
| Five-platform installation/upgrade | SQLite 3.49.1, MySQL 8.0.35, PostgreSQL 18.6, Oracle 11.2.0.4 ZHS16GBK and SQL Server 2022 16.0.1000.6: fresh installation and V1→V2 on each, 10 cases passed; dates/nulls/other values preserved, 128 UTF-16-unit Unicode round trips and repeat-start migration idempotence |
| Five platforms × four sources | 20 core paths passed: incremental collection, paging, grants/revocation, Unicode notes/business text, search, categories, platform samples, read queries/write rejection, DDL/Excel, audit and transaction rollback |
| Four sources × four DDL targets | 16 representative supported-subset pairs executed natively, checking tables/views, constraints, defaults and precision; not proof of lossless conversion of every type or value |
| Character boundaries | MySQL 5000/16383/16384/20000, SQL Server 100/1001/2000/2001 and Oracle 100/1001 under both policies passed declaration execution and text round trips; Oracle STANDARD uses representable Chinese, UNICODE also checks supplementary characters |
| Product browser | Six tests passed: object URLs/back-forward, four recent visits/logout cleanup, drafts/unavailable objects, request races, business text/full types, both themes/languages/mobile, DDL default/Unicode policies and invalid parameters |
| Source/dependencies | Published V1 for all five platforms unchanged; known-private-value and repository-boundary checks passed; the 106-library Java license inventory regenerated from the current JAR, with upstream library bytes unchanged |

Native validation uses independently registered synthetic destinations; sources remain read-only. The platform business service also round-trips 128-unit business text, beyond migration SQL alone. Other patches, extension types and arbitrary values are outside these conclusions.

Raw runs remain in the separate release environment: gate-005, upgrade-001/002, upgrade-oracle-001, platform-*-001/002, native-ddl-001/002 and browser-001. Historical fixture boolean literals and V1-only assertions were corrected; initial failure evidence is retained and successful results come from subsequent complete reruns.
