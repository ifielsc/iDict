# iDict 1.1.0 release verification

[简体中文](../../zh-CN/development/release-1.1.0.md) · [Development home](README.md)

On 2026-12-09, the code, database, browser and candidate-installer checks below were executed. Publication additionally requires full GitHub CI for the same source commit, final asset inventory checks and anonymous downloads; consult that commit's Actions, Release and distribution manifest for their corresponding status. See [P6](p6.md) for historical 1.0.0 evidence.

| Scope | Current result |
| --- | --- |
| Full engineering gate | 270 Java tests executed successfully, 17 conditional skips, zero failures; 45 frontend unit tests plus types/lint/build; documentation, version and nine-module structure passed |
| Five-platform installation/upgrade | SQLite 3.49.1, MySQL 8.0.35, PostgreSQL 18.6, Oracle 11.2.0.4 ZHS16GBK and SQL Server 2022 16.0.1000.6: fresh installation and V1→V2 on each, 10 cases passed; dates/nulls/other values preserved, 128 UTF-16-unit Unicode round trips and repeat-start migration idempotence |
| Five platforms × four sources | 20 core paths passed: incremental collection, paging, grants/revocation, Unicode notes/business text, search, categories, platform samples, read queries/write rejection, DDL/Excel, audit and transaction rollback |
| Four sources × four DDL targets | 16 representative supported-subset pairs executed natively, checking tables/views, constraints, defaults and precision; not proof of lossless conversion of every type or value |
| Character boundaries | MySQL 5000/16383/16384/20000, SQL Server 100/1001/2000/2001 and Oracle 100/1001 under both policies passed declaration execution and text round trips; Oracle STANDARD uses representable Chinese, UNICODE also checks supplementary characters |
| Product browser | Six tests passed: object URLs/back-forward, four recent visits/logout cleanup, drafts/unavailable objects, request races, business text/full types, both themes/languages/mobile, DDL default/Unicode policies and invalid parameters |
| Windows native / WinSW | Windows Server 2022 (20348), software emulation: payload hashes, fresh install, LocalService/automatic startup, stop/restart/removal preserving data, 1.0.0→1.1.0 service upgrade and full V1 backup restore passed; 31 non-migration tables preserved on upgrade, all 32 table fingerprints matched after rollback |
| Linux native / systemd | Fresh install, background/repeated start, service lifecycle, key retention, V1→V2 and old-version backup rollback passed; 31 non-migration tables preserved on upgrade, all 32 table fingerprints matched after rollback |
| Docker Linux/amd64 | Non-root user, read-only root filesystem, resource/capability limits, fresh install/restart and volume restore passed; same-project/same-volume 1.0.0→1.1.0 upgrade and old-version recovery from pre-upgrade configuration/keys/volume backup passed, with 32 table fingerprints matching |
| Installers/license materials | Native/Docker ZIP and TAR.GZ payload parity: 184 native files, 181 candidate Docker files (final offline image additional), eight paired documents per package; 533 corresponding-source materials rehashed, 164 Ubuntu source packages, system dependency inventory unchanged |
| Local website | 15 generated pages, 140 language/theme/width states, 442 local links and two interaction sets passed; new DDL reference and refreshed campus screenshots; deployment still requires an anonymously verified Release |
| Source/dependencies | Published V1 for all five platforms unchanged; known-private-value and repository-boundary checks passed; the 106-library Java license inventory regenerated from the current JAR, with upstream library bytes unchanged |

Native validation uses independently registered synthetic destinations; sources remain read-only. The platform business service also round-trips 128-unit business text, beyond migration SQL alone. Other patches, extension types and arbitrary values are outside these conclusions.

Raw runs remain in the separate release environment: gate-005, upgrade-001/002, upgrade-oracle-001, platform-*-001/002, native-ddl-001/002 and browser-001. Historical fixture boolean literals and V1-only assertions were corrected; initial failure evidence is retained and successful results come from subsequent complete reruns.

Software-emulated Windows starts slowly; acceptance waits for actual health and checks graceful shutdown rather than inferring failure from a short fixed delay. Evidence retains the initial ordinary-child-process probe that did not survive its WinRM session; upgrade/rollback is verified through WinSW and remote administration should use service commands. Installer rollback restores the complete old database/configuration/keys instead of passing V2 data to an old JAR.
