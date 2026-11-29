# Improvements following code review

[简体中文](../../zh-CN/development/optimization.md) · [Design home](../design/README.md)

This page preserves its historical implementation and test scope. See the [P6 delivery record](p6.md) for current 1.0.0, formal V1 and consolidated results; old migration and not-run statements here are not current status.

2026-11-29: implement the approved improvements in O1–O7 order. The administrator audit page is included, with six optional operational settings initially. Retired code requires separate confirmation before deletion. P6 has not started; focused checks do not replace the complete five-platform, four-source and dual-entry acceptance matrix.

## O1: Correctness boundaries

- All four current export formats use an ASCII filename fallback and UTF-8 `filename*`, including Chinese Excel filenames.
- Generation failures, interruptions and invalid input retain their actual error codes. Temporary contention or unreadable storage does not invalidate an artifact; revoked access, changed content, expiration and missing files still invalidate downloads.
- Frontend requests recheck permissions and sessions after both headers and body consumption. Sign-in/sign-out boundaries invalidate old requests, and a session refresh cannot restore a signed-out user. Theme and language changes do not constitute session changes.
- The existing instance file lock covers one runtime directory. An isolated probe confirmed that different directories can each acquire their own lock. O5 addresses this discovered gap with platform ownership protection; see O5 for the executed scope.

Verification: 37 frontend unit tests and 8 focused Java tests passed, covering delayed response bodies, sign-out races, filenames in four formats, generation failure, transient reads and permission rechecks. The existing demonstration environment and its business data were not changed.

## O2: Oracle 11g focused compatibility

Oracle now targets 11g and later. The tested server is 11.2.0.4.0 with ZHS16GBK; this does not establish every patch level. Independent platform/source schemas and a read-only account verified V1–V11 installation, migration of existing V8 JSON data, repeat migration validation, user/role/source pagination, notes and search, incremental collection, platform samples, controlled queries, overview and native DDL export. A separate target schema executed collected table DDL containing CLOB.

- Oracle 11g uses stable ROWNUM pagination. Catalog reads gate identity fields by version, read virtual columns from DBA_TAB_COLS and exclude Oracle-managed LOB storage indexes from standalone user indexes.
- Oracle DDL defaults to the 11g baseline. Newer identity attributes are omitted with a warning, without inventing sequence/trigger semantics; columns, constraints and other supported attributes remain.
- Oracle V9/V10 JSON transformations use a registered Java Flyway callback, checked by SQL marker guards. Other keys, nested content, Chinese and characters outside the database charset are retained. Short-lived independent Oracle migration connections avoid exhausting the default one-slot business pool. Null JDBC values use NULL binding.
- Local inventory confirmed no Oracle iDict platform installation before these changes, allowing correction of unreleased Oracle V2/V9/V10. Other vendors' historical scripts are unchanged; no Flyway repair was performed. Existing SQLite demonstration data was not migrated or replaced.

Executed checks: one Oracle migration test, one Oracle core-path test and 38 focused DDL/catalog-contract/overview tests passed. Failed attempts and final successful reports are retained in isolated runtime storage. This is not the P6 twenty-pair platform/source matrix or real-server acceptance of other platforms.

## O3: Minimal configuration and safe diagnostics

The six optional keys below can be overridden in external YAML. Omitted keys use their validated defaults. Invalid units, zero, negative and out-of-range values fail during startup binding; deployments do not need to repeat every default.

| Key | Default | Valid range | Effect |
| --- | --- | --- | --- |
| `idict.source.connect-timeout` | `5s` | 1s–60s | Connection/login timeouts for four sources, converted to driver milliseconds or rounded-up seconds |
| `idict.source.read-timeout` | `30s` | 1s–5m | Source network read protection; controlled SQL retains its 30s ceiling |
| `idict.metadata.collection-timeout` | `3m` | 30s–30m | One budget for both stability reads on the connection; expiration aborts it without removing completeness checks |
| `idict.export.retention` | `24h` | 1h–30d | Expiry of new tasks only; existing task expirations remain unchanged |
| `idict.export.word-timeout` | `3m` | 30s–15m | One Word pagination process; queue wait remains 180s with one process |
| `idict.differences.retention` | `30d` | 1d–365d | Expired difference files are cleaned on later writes; reducing it shortens available diagnostics |

Minimal installation still requires external platform credentials, an absolute runtime directory and administrator bootstrap settings when explicitly enabled for first installation. Optional override example:

```yaml
idict:
  source:
    connect-timeout: 10s
  export:
    retention: 48h
```

Startup logs report driver, Word engine and runtime writability states without paths or secrets. A missing Word engine has a dedicated bilingual error; execution failures and interruptions retain their own codes. English technical diagnostics contain stable codes, sanitized SQLState/vendor codes/code locations and request/source/task identifiers, without raw driver messages, SQL parameters or sample values.

Cleanup covers expired exports, difference files according to the retention above and explicitly identified export/Word temporary artifacts. Valid files, unknown directory contents, attachments and permanent samples remain untouched. Temporarily undeletable files are retained for retry with diagnostics; startup recovery removes known temporary artifacts before accepting tasks. No audit or task-history automatic deletion is introduced.

Executed checks: the configuration/diagnostic batch passed 48 of 50 tests, with two external Word cases skipped. The subsequent cleanup/real-engine batch passed all seven tests, including Chinese and English pagination. Final closeout will cover the full change set.

## O4: Administrator operation audit

Operation audit is available only to system administrators. `GET /api/admin/audits` supports `pageNo/pageSize`, `from/until` (server local time, inclusive end second), operator login name `operator`, `action`, `result`, source ID `sourceId` and target name `target`. `GET /api/admin/audits/{id}` returns read-only details. Pagination sorts by timestamp and ID descending. There are no edit, delete or export endpoints.

V12 appends audit context and query indexes in all five dialects and permits null actor/target IDs for unauthenticated events. Existing IDs, actions, results and summaries survive; missing historical context is shown as unavailable, never reconstructed as a historical name from current data. New entries retain necessary target type, source/name snapshots, operator login name and generated request trace ID. Deleted users, roles, sources, categories, rules, schedules and attachments remain identifiable.

Authentication adds success, failure, throttling and logout events; permission interception records denial. Metadata collection records submission and completion. Asynchronous exports/samples inherit request trace IDs, and sample summaries include task IDs. Repeated authentication failures retain the first event per address/action within five minutes, bounded to 60 globally per minute. Denials retain the first event per operator/action per minute, also bounded to 60 globally per minute. Failed sign-ins have no authenticated actor; the supplied login name is an attempted target only. Audit is not a per-request access log.

No passwords, original SQL/parameters or sample values are recorded. Persistence failures emit sanitized diagnostics without rolling back completed business work. The page reuses existing tables, drawers, pagination and themes. Language/theme changes retain filter drafts; the sidebar and brand remain 208px and 124px.

Executed checks: five audit query/access/authentication/legacy/deletion tests, one SQLite existing-data migration test and one Oracle 11g upgrade/audit/core-path test passed. The five audit tests passed again after denial events were added. Seventeen real-browser checks passed (12 language/theme/viewport combinations plus pagination, drafts, details and reader denial). Frontend types, ESLint and 37 unit tests passed. V12 for the other three platforms is implemented but not counted as real-server validation. P6 has not started.

## O5: Bounded batch reads and single-instance ownership

Search batches manual notes and fields for authorized candidates (500 objects per batch), excluding rich descriptions from field search. Explicit clearing, independent labels/remarks, parsing boundaries, authorization and count ordering remain unchanged. Category assignments are batched while retaining direct counts, descendant scope and unclassified semantics. Object details load field notes once; exports reuse that path.

Controlled SQL first obtains available identities, then loads fields, sample restrictions and fingerprints only for objects actually referenced by the AST, once per identity. The parser allowlist, masked/denied fields and final permission/source revision/structure fingerprint checks remain. Overview reuses parsed rules/configuration within one request and batches metadata. Redis counts EXISTS for at most 500 owned keys per command without reading sample values. Export pickers page in SQL after authorization; history reads at most 100 rows in SQL. Existing text, picture and final-file budgets remain in force.

Read snapshots and write exclusion are explicit. Writes retain the commit boundary and read-to-write upgrades are rejected. Reads can enter concurrently; the default pool is still one connection, so database concurrency remains capacity-limited. Aggregate call, wait and hold timings contain no business values. Schedule parsing is reused by revision and stale registrations are removed with a set; missed runs are not replayed. Shutdown finalizes unstarted queued tasks and releases source ownership; running tasks remain subject to interruption, deadlines and pre-commit checks.

V13 adds the singleton `ifd_instance_guard` row. SQLite holds a `.idict.lock` file beside the canonical platform file. Other platforms hold a transaction lock on the row through one dedicated physical connection outside the business pool. Ownership is required before business bootstrap or task recovery. Platform transactions check the ownership connection and refuse work after it is lost; automatic reconnect/takeover is not supported. This adds no clustering, heartbeat, lease, schedule coordination or configuration key. Upgrades still require stopping the verified previous process. SQLite's database and lock must reside on a local filesystem with reliable file locking.

An isolated SQLite dictionary with 25 fields per object was observed three times after warmup: at 80 objects, search SQL fell from 2,162 to 5 and category SQL from 82 to 3; at 520 objects, from 14,042 to 7 and 522 to 4. Single-table query preparation changed from 28/98/538 statements at 10/80/520 objects to a constant 22. These are local focused observations, not capacity commitments or P6 performance acceptance. Platform ownership was exercised on SQLite and Oracle 11.2.0.4, along with the Oracle core path. The other three platforms' new lock/paging dialects still await real-server matrix validation.

## O6: Structure, approved cleanup and languages

After separate user approval of C1–C7, removed the unused sample-service dependency, unreachable sample permission checks and ZIP writing for new exports, the inaccessible frontend profile mode, two early messages, identical SQL branches and the old per-field search loop. Compatibility DTOs, explicit rejection of sample exports, self-profile APIs, historical single-source downloads and all migrations remain. No business data or runtime resources were deleted. Password draft protection, error handling, session invalidation after success and password clearing remain.

Batch search context, queue cancellation and platform ownership have focused collaborators. Export picker state moved into a composable within its business module, retaining cross-page selection and source/format/filter resets. Java AOSP formatting and related imports are consistent. New comments explain batching limits, permission snapshots, ownership, shutdown and calendar boundaries only. Audit defaults to seven server-calendar days; clearing the dates allows all records. Language/theme changes do not recreate drafts.

This iteration does not merge global CSS or split the SQL allowlist compiler merely by line count; existing style boundaries and visual baselines remain. Static checks found no missing keys/placeholders across 1,117 entries per language, 1,020 static references and 55 error enums. Frontend types, ESLint and 39 unit tests passed. O7 still verifies dynamic failures and page behavior.

## O7: Regression and evidence closeout

The engineering gate derives executed, skipped, failed and DDL-pair results from this run’s JUnit and target-execution reports instead of switches or historical constants. Report directories must be empty; failed attempts remain available. Unexecuted source, platform and conversion combinations never count as successes.

On this Windows installation, LibreOffice private profiles create deeply nested extension-cache paths. An isolated reproduction converted the same synthetic document at a shorter path but exited with code zero and no output at a deeper path. Private job/profile directory names are kept short without reusing jobs. Deploy with a short local absolute runtime path and verify the actual engine and pagination results. Failure diagnostics record stage, exit code and output presence without raw process output or document content. The application always requires a valid file and real contents-page references; a successful exit code alone is insufficient and placeholder page numbers are never substituted.

Final local engineering gate: 247 Java tests passed and 14 independent-database cases were skipped; 39 frontend unit tests, types, ESLint, formatting, structure and packaging checks passed. Two separate Oracle core/ownership checks passed, together with 31 real Edge audit/export/password checks. When two independent processes targeted the same isolated SQLite database, the second startup was rejected, the primary remained healthy and all 32 physical ifd_ tables retained their contents.

Inspected frontend/icon notices, the font OFL inside the core JAR, 106 runtime libraries and runtime-data isolation. MySQL/Oracle drivers remain external. Two failed gate attempts, Word path reproductions and final reports remain under `runtime/optimization-20261129`. No deployment was made to the existing preview; verification processes were stopped and the business environment/campus example was not replaced. Complete license delivery and the platform/source matrix remain part of P6, which has not started.

Search still scans authorized candidates, and the default single-connection pool does not promise high database concurrency. File budgets remain enforced, but maximum-capacity peak heap/disk and sustained p95 measurements are not complete. Large-file streaming, source-catalog batching, search projections, global CSS consolidation and deeper class decomposition remain optional follow-up work based on measured benefit. Audit and task histories are not automatically purged.

## Pre-P6 completion review (2026-11-29)

P0–P5 milestone deliverables, the approved O1–O7 implementation scope and separately approved C1–C7 cleanup are complete. The subsequent six UI refinements, audit dimensions/page scrolling, export drawers and 24-hour idle session are recorded in [UI refinements](ui-refinement.md). Those later batches updated the preview; the earlier statement about no deployment describes O7 at that time. Export history and selected tables/views now both use 820px, while ordinary export remains 520px.

The review compared the original milestone plan, current contracts, O1–O7/R01–R24 mapping and actual batch reports. Historical test counts retain their original scope and are not added together as a current full regression. The P2 documentation incorrectly cited Oracle 11.2.0.4 evidence for SQL Server; this was corrected alongside the distinction between completed Oracle focused checks and the full P6 matrix. Detailed evidence indexing and this round's checks are under `runtime/pre-p6-closeout-20261129`.

This round also resolved five audit template attribute-order warnings. Final type, ESLint (no warnings), formatting, 39 frontend unit tests, nine-module/five-dialect structure and packaging checks passed. Nine real-preview checks cover export tab round trips, retained selection, both language/theme combinations, short/mobile layouts and audit filtering/details. Packaged backend production classes, dependencies and configuration are byte-identical; the full Java/real-database suites were not rerun in this round. The final fresh backup matches all 32 platform tables and the complete schema after restart, preserving configuration/secrets/drivers and the sample namespace. Subsequent UI checks only appended normal login audits and their ID allocations, preserving business data.

This is not P6 acceptance. Five-platform installation/upgrades, complete four-source paths, 20 core combinations, the full current DDL subset matrix, complete dual-entry acceptance, deployment/recovery and license delivery remain P6 work. Search projections, comprehensive source-catalog batching, fully streamed exports, deeper class decomposition and global CSS consolidation remain the previously identified optional follow-ups and are not marked complete. The website and public release have not started either.
