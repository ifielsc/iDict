# P1 foundation

[简体中文](../../zh-CN/development/README.md) · [Design home](../design/README.md) · [API contracts](api.md)

This page preserves its historical implementation and test scope. See the [P6 delivery record](p6.md) for current 1.0.0, formal V1 and consolidated results; old migration and not-run statements here are not current status.

The current stage is [P5 dictionary and DDL exports](p5.md); P1–P4 remain historical stage records.
[P4](p4.md) samples, scheduling and queries and [P3](p3.md) annotations, categories and permissions remain active. Current behavior follows P5 and the API contract.

Current implementation includes [P2 sources and metadata](p2.md), covering collection, keys, migrations and validation boundaries. The P1 foundation record remains below.

P1 delivers a runnable Java/Vue foundation: session authentication, administrator user and role CRUD, separate administration/catalog layouts, Chinese and English, light and dark themes, five platform migration directories, and isolated initialization and verification tools. Collection, resource permissions, categories, search, samples, queries and exports remain P2–P6 work. The catalog explicitly shows that these features are not yet available.

## Source layout

```text
develop/
  api/idict/
    pom.xml
    idict-common/      # Responses, pagination, error codes and validation
    idict-contract/    # API DTOs; synchronization and source deletion contracts
    idict-spi/         # Neutral database types, identities and read-only reader interface
    idict-infra/       # MyBatis mappers, platform entities and local time handling
    idict-core/        # Accounts, roles, transactions, allocation and audit
    idict-connector/   # Identifier quoting; collection adapters follow in P2
    idict-framework/   # Data source, migration guard, local clock and process lock
    idict-api/         # Controllers, access checks, CSRF and localized errors
    idict-starter/     # Assembly, configuration, migrations and integration tests
  web/idict/
    src/app/          # Routing, layouts, composition and theme
    src/modules/      # auth, identity, catalog; public entry points
    src/shared/       # HTTP, messages, preferences, form guards and UI
    tests/            # Unit and browser tests
    packages/         # MIT UI directives reused from iJob
tools/
  dev/init.py         # Register environment and generate separate credentials
  dev/check.py        # Formatting, structure, frontend, Java and packaging gate
  dev/structure.py    # Dependency direction, migrations and source boundaries
  docs/check.py       # Bilingual design and link validation
```

See the [toolchain manifest](../../reference/toolchain.json). Verification uses JDK 21.0.10, Maven 3.9.11, Node 24.14.1, pnpm 11.25.0 and Python 3. Java formatting uses google-java-format 1.24.0 with AOSP style. Local executable paths belong only in the environment directory.

## Initialize and start

From the repository root:

```sh
python tools/dev/init.py --env local-dev --port 8080
```

The tool registers resources before provisioning `../runtime/local-dev/`, outside the source tree. It refuses to overwrite an existing database or bootstrap credentials. The initial username is `administrator`; its random password is written only to `secrets/bootstrap.properties`, never printed. Windows uses a restricted secrets-directory ACL; other systems apply directory/file permissions. The application creates and migrates the database on first start. No iJob or iDictionary accounts or databases are reused.

Configure executable locations in the environment's `config/toolchain.json`; do not commit local paths:

```json
{
  "java": "<Java 21 executable>",
  "maven": "<Maven executable>",
  "pnpm": "<pnpm executable>",
  "java_formatter": "<google-java-format-1.24.0-all-deps.jar>",
  "maven_settings": "<optional environment-owned Maven settings.xml>"
}
```

`java/maven/pnpm` may be omitted to use PATH; omit `maven_settings` when no mirror is required. A formatter path is required. Maven Central returned HTTP 403 during this run, so a mirror was configured only in the environment settings.xml; the product POM does not embed a private or local repository.

```sh
python tools/dev/check.py --env local-dev
java -jar develop/api/idict/idict-starter/target/idict-starter-1.0.0.jar --spring.config.additional-location=file:<absolute-runtime-path>/config/application.properties
```

The gate verifies the frontend, copies dist into Maven's generated resources, and tests/packages the application. The single JAR includes the frontend at `http://127.0.0.1:8080`; refreshed client routes also work. First start requires bootstrap configuration. Existing accounts and passwords are never reset. After initialization, set `idict.bootstrap.enabled=false` and remove the username/password lines from the secrets file; retain the file and import configuration.

For development, start Java and Vite separately and run `pnpm dev` in `develop/web/idict`. Vite defaults to port 5173 and proxies backend port 8080; override with `IDICT_WEB_PORT` and `IDICT_API_URL`. The default bind address is loopback. External deployment requires explicit binding and HTTPS configuration with `IDICT_COOKIE_SECURE=true`.

## Backend and platform conventions

Authentication uses Servlet HttpSession for the permanent single-instance scope, with sessions expiring on restart. It follows iJob layering and API conventions without importing cluster authentication infrastructure. The browser receives an HttpOnly/SameSite=Strict cookie and keeps the CSRF token in memory. Login replaces the session; writes validate CSRF. BCrypt passwords require at least 12 characters and at most 72 UTF-8 bytes and never appear in response DTOs or logs. Failed logins use bounded in-process throttling.

Every request reloads account status, authentication version and roles. User updates revoke existing sessions; role enablement changes apply on the next request. User/role writes are serialized through transaction commit in the single instance, protecting the last administrator under concurrent changes. The system administrator role is immutable; assigned ordinary roles cannot be deleted. Batch deletion is atomic. A separate audit transaction follows each successful write and records only identifiers/actions; audit failure does not retry committed business operations.

The five foundation tables are `ifd_id_alloc/ifd_user/ifd_role/ifd_user_role/ifd_audit_log`. Each dialect starts at `db/release/<vendor>/V1__foundation.sql`. Remaining P0 logical tables are added with their business milestones. IDs use entity allocation; IDs/revisions are strings, writes check revisions, and pagination is bounded. The default pool size is one. Every SQLite connection enables foreign keys. Migration checks the actual JDBC product against the configured dialect and uses only the platform connection.

| Platform | Configuration | P1 verification and driver |
| --- | --- | --- |
| SQLite | sqlite | Driver 3.49.1.0; fresh migration, CRUD, constraints, pagination, rollback, time and restart checks |
| MySQL | mysql | Migration/mapper dialect organization; provide Connector/J separately; real database testing remains P6 |
| Oracle | oracle | Migration/mapper dialect organization; provide a Java 21 compatible Oracle JDBC driver separately; real testing remains P6 |
| SQL Server | sqlserver | mssql-jdbc 13.4.0.jre11 included; real database testing remains P6 |
| PostgreSQL | postgresql | postgresql 42.7.13 included; real database testing remains P6 |

Configure server databases with `IDICT_PLATFORM_DB` and `IDICT_JDBC_URL/USERNAME/PASSWORD`, or the corresponding external Spring properties. MySQL/Oracle drivers are not redistributed in the local JAR. Place them in an environment-owned drivers directory and load with `java -Dloader.path=<absolute-driver-directory> -jar ...`; ZIP layout uses PropertiesLauncher. Structural checks of five scripts are not five-platform compatibility acceptance. The complete real database matrix remains P6.

## Frontend conventions

Pinia holds authentication context and local preferences; TanStack Query manages server lists, details and statistics. Account changes clear server caches. Password writes call HTTP directly, never enter query caches or localStorage, and never retry automatically. Editing drawers include language/theme controls and preserve drafts. Leaving confirms unsaved changes. Server-local timestamps render directly without Date timezone conversion.

Administration provides overview, users and roles. The catalog has a separate layout. P1 enforces administrator/authenticated-user boundaries but does not claim database/table grants are complete. Custom roles currently contain basic information and cannot acquire administration access through their names.

## Verification and next steps

`python tools/dev/check.py --env <env-id>` writes logs, JUnit, dependency inventories and gate.json to `../runtime/<env-id>/runs/verify-001/reports/`. Use `--run` for another run directory and `--format` to apply Java formatting. Test databases, accounts, screenshots and reports stay outside source.

Browser tests run against the real backend. Set `IDICT_REPORT_ROOT`, `IDICT_CREDENTIAL_FILE` and `IDICT_WEB_URL`, then run `pnpm test:e2e` in the frontend directory. Tests use installed Microsoft Edge, create synthetic records using the environment account, and delete them after success. Inspect registered resources after failures rather than clearing databases. Credential-bearing traces/videos are disabled.

P1 records 9 Java integration tests, 4 frontend unit tests and 2 real browser tests, plus type checking, lint, formatting, module boundaries, bilingual keys/placeholders, frozen dependency installation and production packaging. AC01 passes; AC02 covers SQLite only. AC22, AC23 and AC30 cover the current time/language/layout subset; remaining behavior follows later. Interpret the [design acceptance checklist](../design/acceptance.md) together with environment evidence.

P2 begins with data sources and four read-only collectors. Synchronization remains a single incremental command, including first imports. P1 fixes the empty sync request and source deletion confirmation-token contract, rejecting unknown fields, but exposes no unfinished business endpoints. Whole-source deletion and incremental merging require P2 implementation and acceptance.

