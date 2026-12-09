# Developer guide

[简体中文](../../zh-CN/development/README.md) · [Design home](../design/README.md) · [API contracts](api.md)

See the [user guide](../guide/README.md) and [deployment guide](../deployment/README.md) for iDict 1.1.0 features and installation. Read the [engineering standards](../../standards/README.md) and [design baseline](../design/README.md) before changes. Executed validation is consolidated in the [1.0.0 acceptance record](p6.md) and [1.1.0 release verification](release-1.1.0.md).

## Source layout

```text
develop/api/idict/     # Java 21 / Maven / 9 modules
develop/web/idict/     # Vue 3 / TypeScript / Naive UI
develop/deployment/   # Native controllers, services and Docker
document/             # Chinese/English guides, design and API contracts
tools/dev/            # Isolated initialization and engineering checks
tools/docs/           # Documentation checks
tools/distribution/   # Release package assembly
```

The [architecture](../design/architecture.md) defines the nine-module dependency direction: business logic in core, DTOs in contract, source dialects in connector, platform persistence in infra, controllers in api and assembly in starter. The frontend uses app/modules/shared with explicit public entry points across modules.

The [toolchain manifest](../../reference/toolchain.json) pins Java 21, Maven 3.9.11, Node 24.14.1, pnpm 11.25.0 and Python 3. Java uses google-java-format 1.24.0 with AOSP style. Local tool paths, credentials, databases and reports stay outside source.

## Initialize and build

From the repository root:

```sh
python tools/dev/init.py --env local-dev --port 8080
```

The tool registers `../runtime/local-dev/` before creating an isolated SQLite development environment. It refuses to overwrite an existing database or bootstrap credentials. The development username is `administrator`; the random password is stored only in that environment's `secrets/bootstrap.properties`. Release installers use the initialization flow described in the deployment guide.

Configure tool locations in the environment's `config/toolchain.json`:

```json
{
  "java": "<Java 21 executable>",
  "maven": "<Maven executable>",
  "pnpm": "<pnpm executable>",
  "java_formatter": "<google-java-format-1.24.0-all-deps.jar>"
}
```

java, maven and pnpm may be omitted to use PATH; the formatter path is required. Optional `maven_settings` points to an environment-owned settings.xml. Do not put local mirrors or private paths in the POM.

```sh
python tools/dev/check.py --env local-dev --milestone 1.1.0
java -jar develop/api/idict/idict-starter/target/idict-starter-1.1.0.jar --spring.config.additional-location=file:<absolute-runtime-path>/config/application.properties
```

The gate verifies the frontend, stages built resources, tests and packages the application JAR. After first login, set `idict.bootstrap.enabled=false` and remove username/password entries from the bootstrap file, retaining the file and import configuration. Existing accounts are never reset. The command above is a foreground development launch; use the installer controller or system service for ongoing deployment.

For separate frontend development, run `pnpm dev` in the frontend directory. Vite binds to loopback port 5173 and proxies backend 8080 by default; override with `IDICT_WEB_PORT` and `IDICT_API_URL`. External deployment requires explicit binding, HTTPS and `IDICT_COOKIE_SECURE=true`.

## Maintenance contracts

- Permanently single-instance, read-only sources, current metadata/samples and incremental-only collection. A complete rebuild deletes the whole source before adding it again.
- Five platform dialects use `db/release/<vendor>/V1__platform_baseline.sql`. Published V1 is immutable; 1.1.0 adds V2 for the business update text. Fresh installations apply V1 then V2; existing 1.0.0 installations apply V2 only. Platform migrations never run on source connections.
- MySQL and Oracle drivers are environment-owned. External drivers, connection keys, runtime data and Word-engine paths stay outside the repository.
- APIs recheck account, role and resource access on every request; writes validate CSRF. Button visibility does not replace server authorization.
- Use server local time; maintain Chinese/English pairs and preserve drafts/business position across theme and language changes.

## Validation and contributions

`python tools/docs/check.py` validates links, paired documents and requirement coverage. The engineering gate writes to the environment's `runs/<run-id>/reports/`; select a fresh ID with `--run`. `--format` applies Java formatting. Executed, skipped and failed tests remain distinct; structure checks do not establish real-server compatibility.

Browser tests use `IDICT_REPORT_ROOT`, `IDICT_CREDENTIAL_FILE` and `IDICT_WEB_URL`; run `pnpm test:e2e` in the frontend directory against registered synthetic environments only. Inspect resources after failures instead of clearing business databases. Never commit test credentials, screenshots or runtime reports.

Feature contracts: [collection](p2.md), [annotations and access](p3.md), [samples and queries](p4.md), [exports](p5.md) and [current acceptance](p6.md). Update both languages, API contracts and relevant validation with changes. Retain MIT headers on original code and original third-party notices.

[1.1.0 release verification](release-1.1.0.md)

Full GitHub CI caches Maven dependencies and fetches public artifacts through the [GCS Central mirror](https://maven-central.storage.googleapis.com/index.html), reducing shared-egress limits and repeated downloads. The mirror is hosted on Google Cloud Storage but is not an officially supported Google product. `tools/ci/prepare.py` writes temporary settings outside the checkout, fails on artifact checksum errors and verifies google-java-format 1.24.0 against a fixed SHA-256. It does not change product POMs, dependency versions or a developer's Maven settings. Mirror unavailability fails the check; product tests and license checks must not be skipped.
