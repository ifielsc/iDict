# P0 design baseline

[简体中文](../../zh-CN/design/README.md) · [Project home](../../../README.en.md)

This baseline turns the agreed lightweight iDict scope into implementation contracts for P1. The baseline date is 2026-11-05. It covers a single instance, read-only sources, current data, incremental-only synchronization, simple schedules, resource permissions and two languages.

## Design documents

| Document | Decisions |
| --- | --- |
| [Architecture](architecture.md) | Nine Maven modules, two frontend entries, database responsibilities and reuse boundaries |
| [Data model](data-model.md) | Logical tables, object identity, manual associations and five platform database mappings |
| [Synchronization and tasks](synchronization-and-tasks.md) | Incremental replacement, source deletion scope, samples and schedules |
| [Permissions and queries](permissions-and-query.md) | Actions, scopes, database inheritance, deny precedence, SQL and export boundaries |
| [Time and languages](time-and-i18n.md) | Server local time, Cron, API formats, languages and exports |
| [Acceptance](acceptance.md) | Original requirements, verifiable cases and milestone gates |

## Fixed decisions

| ID | Decision |
| --- | --- |
| D01 | Permanently single-instance; no cluster, distributed locks or node leases. |
| D02 | Sources are read-only; comment edits affect iDict only and DDL is exported to files only. |
| D03 | Keep only current metadata and samples, without recoverable historical schema versions. |
| D04 | Provide one incremental operation, including first imports into an empty dictionary; no full mode or metadata-only reset endpoint. |
| D05 | A complete rebuild deletes the entire source and associated data, adds a new source and synchronizes it; old annotations and grants do not carry over. The user explicitly selected this scope. |
| D06 | Incremental synchronization merges current records; incomplete extraction cannot establish deletion. |
| D07 | Persist simple schedules and run records; no heartbeat, continuation or missed-run replay. |
| D08 | Platform time follows the server local clock, with no UTC conversion or user/schedule time zones. |
| D09 | Default to Simplified Chinese and support English throughout; user content and database identifiers remain unchanged. |
| D10 | Combine roles, actions and scopes; deny by default, inherit database grants for new objects and let explicit denies prevail. |
| D11 | The portal defaults to search and viewing; additional grants enable exports and queries. |
| D12 | Samples and controlled queries use the structure source type, host, port, database, schema, TLS and original table/view names. INHERIT uses the structure account; SEPARATE stores only a separate username and encrypted password. Independent endpoints and object mappings are removed. Accounts may be identical. RECONFIGURE only means that an account must be selected again; no old connection is retained. Read failures never fall back to another account, object or platform connection. |
| D13 | Keep nine Maven modules; exports and simple scheduling belong to core. |
| D14 | Original code uses MIT; third-party components retain their original licenses. The 1.0.0 source, installers, release notes and website share one release baseline. |

The same logical object or column name denotes the same grant and annotation target. Recreation under the same identity retains associations. Renames produce new identities without similarity matching. These association rules do not require historical metadata.

## Milestones

| Milestone | Deliverable and completion condition |
| --- | --- |
| P0 | Consistent designs, requirement mappings and acceptance cases, with paired-language and document checks passing. |
| P1 | Java/Vue foundation, authentication, standard CRUD, languages, five-database migration organization and a pinned local toolchain. |
| P2 | Tested extraction from four sources, first/incremental imports, cascading source deletion, differences and structure browsing. |
| P3 | Tested annotations, attachments, classification, resource permissions and global search. |
| P4 | Tested reading accounts on the same source, both stores, simple schedules and controlled queries. |
| P5 | Tested document formats, native/cross-database DDL and localized export templates. |
| P6 | Complete platform/source matrices, both user entries, deployment documentation and license materials. |

P0 document review does not establish application or database implementation. The [acceptance checklist](acceptance.md) separates those results. Database, driver, SQL parser and export-library versions will be pinned and verified before introduction in their milestones.

## First business vertical slice

After the P1 foundation, build the P2–P3 slice with a SQLite platform database and a synthetic MySQL source: sign in, configure a connection, synchronize for the first time, inspect fields, edit an annotation, retain it after another incremental run and filter search by permissions. Extend other platforms and sources afterwards. Source credentials are independently provisioned and read-only.

P1 also defines the single synchronization contract, cascading source deletion, time formats that browsers do not convert, and shared Chinese/English error parameters. SQL conversion and document layout are verified in P5; a selectable target type alone is not evidence of conversion support.

[UI and field annotation optimization (U1–U6)](../development/ui-optimization.md)

[UI consistency implementation](../development/ui-consistency.md)

[读取账号与可见性 / Reading accounts and visibility](../development/read-accounts-and-visibility.md)

[永久样例与定义 / Permanent samples and definitions](../development/permanent-samples-and-definitions.md)

[Catalog actions and structure display](../development/catalog-actions.md)

[用户与角色管理 / Identity management](../development/identity-management.md)

[用户端数据字典 / Reader data dictionary](../development/portal-reader.md)

[管理端概览 / Management overview](../development/overview.md)

[Branding and sign-in](../development/branding-and-login.md)

[1.0.0 consolidated acceptance and delivery](../development/p6.md)

[Second product optimization: business time, navigation, recent visits, complete types and DDL](../development/product-optimization-2.md)
