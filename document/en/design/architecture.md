# System architecture

[简体中文](../../zh-CN/design/architecture.md) · [Design home](README.md)

iDict uses a modular monolith in one process and one Vue project with administrator and portal entries. Adapters isolate four source database families, while platform storage independently selects one of five databases. This implements D01, D02, D11, D12, D13 and D14.

## Runtime boundaries

| Connection or store | Purpose | Constraint |
| --- | --- | --- |
| Platform database | Accounts, grants, current metadata, rules, schedules and runs | Normal application CRUD/migration access; one platform vendor per deployment |
| Metadata connection | Read catalogs, fields, constraints and definitions | Read-only; no platform migrations or write-back |
| Reading account | Sample extraction and controlled queries | Same structure endpoint and objects; credentials may differ; never fall back to the platform connection |
| Sample store | Current sample payload | Platform database or Redis; current index/status remains in the platform database |
| File store | Attachments, exports and difference logs | Outside source; authorize attachment/export downloads |

SQLite is a platform option only. MySQL, Oracle, SQL Server and PostgreSQL are platform options, sources and DDL targets. Samples and controlled queries use the structure source type, host, port, database, schema, TLS and original table/view names. INHERIT uses the structure account; SEPARATE stores only a separate username and encrypted password. Independent endpoints and object mappings are removed. Accounts may be identical. RECONFIGURE only means that an account must be selected again; no old connection is retained. Read failures never fall back to another account, object or platform connection.

## Maven modules

| Module | Direct internal dependencies | Responsibility |
| --- | --- | --- |
| idict-common | None | Responses, exceptions, pagination and basic utilities |
| idict-contract | common | Management requests, DTOs and stable enums |
| idict-spi | common | Adapter interfaces and internal metadata models, without management DTOs |
| idict-infra | common, contract, spi | Platform entities/mappers, connection storage, samples and files |
| idict-core | common, contract, spi, infra | Business services, permissions, sync, categories, queries, exports and schedules |
| idict-connector | common, spi | Four-vendor extraction, sample SQL, query execution adapters and DDL dialects |
| idict-framework | common, spi, infra | MyBatis, technical authentication configuration, pools, scheduler and observability |
| idict-api | common, contract, core | Controllers, validation, authorization and audit entry points |
| idict-starter | api, core, connector, framework, infra | Startup, assembly and platform migrations |

starter assembles SPI implementations. core accesses connector through interfaces. connector does not depend on core/infra or query platform account/grant tables. framework owns technical configuration; core owns authorization decisions. Document renderers and schedule orchestration use packages inside core; initialization scripts belong to tools/setup.

```text
develop/api/idict/
  pom.xml
  idict-common/       idict-contract/      idict-spi/
  idict-infra/        idict-core/          idict-connector/
  idict-framework/    idict-api/           idict-starter/

develop/web/idict/src/
  app/               # layouts, routes, runtime
  modules/           # datasource/catalog/category/sample/query/sync/export/search/security
  shared/            # api/auth/forms/ui/theme/i18n/time
  assets/
```

Use Java package `com.ifielsc.idict`, Maven groupId `com.ifielsc` and product version `1.0.0`. Pin dependencies in P1. Follow iJob CRUD/DTO conventions without reusing another project's databases or migrations.

## Frontend entries and state

`/admin` manages connections, rules, categories, annotations, schedules, runs, users and grants. `/portal` defaults to search and read-only details, enabling samples, queries and exports through action permissions. Both share sessions, primitives and API contracts. The route entry is not an authorization boundary.

Pinia owns preferences and client state; TanStack Query owns server state. Identity changes, sign-out and permission updates invalidate relevant caches, with session identity in cache keys. Never persist secrets in client state or automatically retry writes. Use ordinary polling for status updates.

## Synchronization and storage interfaces

SPI capabilities separate enumeration/detail extraction, sample SQL, controlled execution and DDL generation. Preserve source types, normalized types and extraction status. Unknown types retain source text and UNKNOWN rather than silently becoming a different type.

Use per-source in-process exclusion and a bounded worker pool. Only this process executes tasks; there is no cluster coordination. Metadata and sample runs exclude each other. Query/export conflicts follow the [synchronization contract](synchronization-and-tasks.md).

## Export and search

Build an authorized dictionary model before rendering xlsx/docx/pdf. Categories, uncategorized objects, images and language share this model. Exclude samples by default; explicit sample inclusion additionally requires SAMPLE_READ.

DDL export accepts four target vendors. Prefer native definitions for matching vendors and structural/SQL-tree conversion for different vendors. Report convertible, differences or unsupported per object. Relabeling the original SQL is not conversion. Verify precision, constraints, defaults and vendor-specific view syntax against target databases. Do not generate DROP by default or execute exported SQL. Program objects require extraction and native-definition export only in this scope.

Search uses current platform metadata and manual comments. Apply authorization before pagination and counts. Use EXISTS or deduplication so matching multiple fields does not duplicate objects. The first release does not require a separate search service.

## Reuse boundaries

Reuse iJob responses, authentication integration, audits, encryption, pagination, formatting, module boundaries and UI primitives after dependency review. Replace fixed roles with configurable roles. Do not copy cluster/UTC behavior, complex runtime protocols or historical migrations.

iDictionary extraction SQL, classification ideas and export models require feature-level verification. Do not migrate its full-sync mode. Ordinary incremental synchronization preserves manual records; a complete rebuild requires deleting the whole source and its associated data before adding it again. Memory cache is not durable sample storage; direct SQL execution and incomplete DDL factories need replacement. P0 introduces no external libraries or bundled drivers; record licenses when components are introduced.
