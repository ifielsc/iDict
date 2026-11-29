# Incremental synchronization and tasks

[简体中文](../../zh-CN/design/synchronization-and-tasks.md) · [Design home](README.md)

This contract implements D03 through D08 and D12. There is one synchronization operation for first and subsequent imports. Pages, APIs, schedules and storage have no synchronization mode or combined clear-then-sync command.

## Metadata synchronization

1. Check permissions, source state and configuration, then acquire per-source in-memory exclusion; conflicts return SOURCE_BUSY.
2. Create a RUNNING record and fix the connection/scope for this run. Reject connection or scope changes during extraction.
3. Read objects and details through read-only access, forming an in-memory result. Adapters may read batches but do not publish each batch into current platform data.
4. Verify completeness and compare resource_key, column_key and structure hashes. Hash structure and source comments, excluding manual data, collection time and volatile statistics.
5. Merge technical records and invalidate affected samples in a platform transaction. Matching objects retain IDs; unchanged objects are not rewritten. Roll back this merge if the transaction fails.
6. After commit, write differences, update the run and last_sync_at, and release resources. A log-write failure retains SUCCESS with warning_code=DIFF_LOG_WRITE_FAILED, explicitly reporting committed structures but incomplete logs without rerunning work.

Remote reads do not hold a long platform transaction. Release in-memory comparison data after execution without storing historical schemas. Bound memory/object counts; exceeding a limit is an error rather than successful truncation. Any later temporary disk implementation may hold this run only, not historical snapshots.

An empty dictionary treats every extracted object as new. Incremental means difference-based persistence; it does not promise change-only reads on every vendor. A complete directory scan may be needed. Vendor change markers are optimizations, not substitutes for completeness checks.

## Incomplete reads and deletion detection

| Condition | Behavior |
| --- | --- |
| Connection failure, timeout or read error | FAILED; keep current platform structures unchanged |
| Enumeration or required detail extraction fails | Do not merge or interpret missing results as deletion |
| Reduced privileges or invisible definitions | Report insufficient access; do not overwrite known data with empty values or delete uncertain objects |
| A known object is absent | Verify it remains in scope and is actually absent; fail with an explanation if absence cannot be distinguished from invisibility |
| Configured scope shrinks | After confirming the configuration change, remove out-of-scope current structures; manual records/grants become inactive |
| Legitimately empty namespace | Commit emptiness only after verifying namespace access and complete enumeration |
| Source DDL changes during extraction | Bounded rereads; fail and preserve current structures if still inconsistent |

There is no object-level reset-and-resync entry. Changing collection scope does not rebuild a source. Source object removal and entire-source deletion treat manual records differently, as specified in the [data model](data-model.md).

## Delete an entire source

A complete rebuild means deleting the source, adding a new source and invoking normal synchronization. The new ID does not inherit annotations, categories or grants. Deletion affects iDict-managed data only and never executes source database deletion.

| Scope | Removed content |
| --- | --- |
| Connections/configuration | Source, encrypted structure connection and reading account, source rules and schedules |
| Collected data | Objects, columns, constraints, indexes, parameters, dependencies and sample indexes/payloads |
| Manual records | Object/column notes, images, business times, categories and assignments |
| Grants/caches | Grants for this source, schemas and objects, plus related caches |
| Runs/files | Source run records, difference logs and related exports; invalidate whole mixed-source exports |
| Retained | Global users/roles and other sources; a deletion audit summary without structural bodies or secrets |

Preview the source name and associated counts, explicitly stating that manual records and grants are removed and will not return after re-adding. Confirm before submitting deletion. The server rechecks authorization, configuration and affected associations; changes affecting the preview require a new preview.

Deletion excludes synchronization, samples, queries and exports. Reject while operations are running and allow a later retry. Block new operations, unregister schedules and remove platform associations transactionally. Delete files/Redis keys only in this application's exact source namespace; never flush an entire store.

If external cleanup fails, report that platform records were deleted but external cleanup is incomplete. Keep restricted cleanup errors/location references for administrator action instead of claiming complete success. Residual data has no download route. Do not introduce an automatic retry queue or recovery system for cleanup.

## Sample extraction

Samples inherit metadata connection configuration by default. Independent mode has its own vendor and credentials, with same-name tables/views and optional per-object overrides. MySQL uses the sample database; other engines use a configured target schema or preserve source schemas when blank. Invalid addresses, missing targets, incompatible types and denied access fail explicitly without searching other objects or falling back to structure/platform connections.

Rules specify counts, columns, parameterized conditions, ordering, sampling, masking and lifetime. Resolve priority with a previewable default rule. Unmatched objects display that sampling is unconfigured, not a successful zero-row result. Custom SQL rules also pass [query controls](permissions-and-query.md).

Successful extraction atomically replaces an object's current sample. A zero-row query is valid. On failure, retain an older sample only if schema/rule hashes still match, showing its old collection time and the new error; otherwise invalidate it. Structure, rule, target connection and mapping changes invalidate affected samples.

Platform mode stores a typed payload. Redis mode stores the current key/hash/status in the platform database. Redis keys include an application namespace, sourceId and resource_key. Expiry, eviction, unavailability and decode failure are not zero-row successes. Switching stores invalidates old samples and requires resampling, followed by old payload cleanup; no dual writes.

## Simple schedules and run records

task_type is METADATA_SYNC or SAMPLE_SYNC; trigger_type is MANUAL or SCHEDULED. Allow one schedule per source/task type. Use six-field Spring Cron with seconds first; validate and preview next executions on save. No separate time-zone field; use server local time.

| Status | Meaning |
| --- | --- |
| RUNNING | Reading or committing; use counts and avoid invented percentages when total is unknown |
| SUCCESS | Complete metadata commit or all selected sample objects succeeded |
| PARTIAL_SUCCESS | Samples only: at least one success and one failure |
| FAILED | Metadata could not commit, all samples failed or the service stopped |

A run with no matched sample objects may succeed with zero counts and an explicit no-work message. Store times, status, counts and sanitized errors in one run record. No heartbeat, lease, recovery cursor, cancellation flag, durable queue or missed-run policy.

On startup, mark leftover RUNNING records FAILED/SERVICE_INTERRUPTED and register enabled schedules for future Cron times. Do not continue old tasks or replay downtime triggers. A scheduled trigger encountering a busy source logs its skip and finishes; a manual duplicate returns SOURCE_BUSY.

Metadata and sample runs exclude each other; sampling does not automatically trigger metadata extraction. Readers may browse the previous committed structure during extraction. Queries/exports exclude source deletion. Pin structure hashes at query/export start; reject stale results if dependencies change before return. Use bounded executors/pools and release resources on errors, timeouts and shutdown.

## Minimum API contracts

| Method and path | Behavior |
| --- | --- |
| POST /api/datasources/{id}/sync | Start the single metadata operation; 202 with taskId; reject mode/full/clearBeforeSync fields |
| POST /api/datasources/{id}/samples/sync | Start sample extraction; 202 with taskId |
| GET /api/task-runs/{id} | State, counts, local timestamps and localized errors |
| GET /api/task-runs/{id}/differences | Authorized source differences without other sources' objects |
| GET /api/datasources/{id}/delete-summary | Side-effect-free scope and revision summary |
| DELETE /api/datasources/{id} | Confirm and match the preview before cascading deletion; changed scope returns 409 |

Keep short-lived deletion confirmation summaries in bounded memory, bound to actor/source. This is not a synchronization mode. Schedules use ordinary CRUD without full-sync or zone options. Difference logs contain additions/changes/deletions with relevant before/after summaries and bounded retention, not complete historical snapshots, credentials or sample rows.
