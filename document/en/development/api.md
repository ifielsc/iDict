# P1/P2/P3 API contracts

[简体中文](../../zh-CN/development/api.md) · [Development home](README.md) · [Design home](../design/README.md)

Business responses use JSON. Success is `{ "code": "OK", "data": ... }`; errors include stable `code/messageKey/messageArgs/displayMessage/traceId` with an appropriate HTTP status. Accept-Language selects zh-CN/en, defaulting to Chinese. IDs and revisions must be decimal strings; counts, pagination and booleans keep their JSON types.

Permission contract update (2026-11-21): USER_MANAGE, AUDIT_READ, ANNOTATION_EDIT, CATEGORY_MANAGE, DATASOURCE_MANAGE, SYNC_EXECUTE and RULE_MANAGE below are internal operation aliases requiring system administrator membership, no longer delegable grants. Public globalActions, managementActions and resource actions expose SYSTEM_MANAGE. User/self-profile locale is optional: creation defaults to zh-CN, updates preserve it when absent. Profile forms omit it; the header uses /auth/preferences.

## Sessions

| Method and path | Access and behavior |
| --- | --- |
| GET /api/auth/session | Public; creates a session and returns csrfToken plus nullable user |
| POST /api/auth/login | Public with CSRF; loginName/password; replaces session and token |
| POST /api/auth/logout | Authenticated with CSRF; invalidates session |
| GET /api/auth/me | Current user, systemAdmin, roleCodes and locale |
| PUT /api/auth/preferences | Authenticated with CSRF; only locale=zh-CN/en |
| GET /api/system | Authenticated; version, platform, server-local time and catalogAvailable=true |

Unsafe methods require the `X-Idict-CSRF` header. Session idle timeout defaults to 1 day (24 hours), configurable through server.servlet.session.timeout. There is no default password, anonymous signup or embedded account. Disabling users or changing their password/role assignments changes authentication version; old sessions fail on the next request.

## Management CRUD

Read-only overview: GET /api/admin/overview, system administrators only. See [Management overview](overview.md) for metric definitions, source selection and task summaries. It never connects to source databases or reads sample values.

`{collection}` below is users or roles. Every operation requires USER_MANAGE/GLOBAL (system administrators bypass the grant check); writes also require CSRF.

| Method and path | Operation and response |
| --- | --- |
| GET /api/admin/{collection} | queryPage; pageNo defaults to 1, pageSize to 20, maximum 100; keywords maximum 128 |
| GET /api/admin/{collection}/{id} | getDetail; DTO without passwords or hashes |
| POST /api/admin/{collection} | create; 201, Location, data.id |
| PUT /api/admin/{collection}/{id} | update; current revision required; data=null on success |
| DELETE /api/admin/{collection}/{id} | delete; data=null on success |
| DELETE /api/admin/{collection} | deleteBatch; ids string array, 1–100 unique IDs |

Pages contain `list/total/pageNo/pageSize`. Queries bind parameters, escape LIKE wildcards and sort by ID. Failed creates leave no persistent record. Revision mismatch returns CONFLICT. Any failure in a batch rolls back the entire batch.

User fields are loginName, password, enabled, locale, roleIds, revision, displayName, department, phone, email and remark. Login normalizes to lowercase and is immutable. Creation requires a password; updates accept only missing/null password and use a separate command for password changes. enabled is explicit and roleIds is required but may be empty. Missing or disabled roles cannot receive new assignments. Profile limits and clearing semantics are documented in [Identity management](identity-management.md). User list GET also accepts enabled and roleId filters; keywords cover only login, display name and department.

Role fields are code, name, enabled and revision. Immutable code requires 3–64 uppercase letters/digits/underscores, starting with a letter. name is nonblank with maximum length 128. systemAdmin is server-controlled and not accepted from clients. Unknown JSON fields return BAD_REQUEST.

## Errors and later commands

Foundation codes include BAD_REQUEST, INVALID_PASSWORD, INVALID_CREDENTIALS, UNAUTHENTICATED, FORBIDDEN, CSRF_INVALID, NOT_FOUND, CONFLICT, LAST_ADMIN, BUILTIN_ROLE, LOGIN_THROTTLED and INTERNAL_ERROR. Logic inspects code; UI renders message keys. Unknown exceptions expose only a generic message and trace identifier.

P2 SynchronizeRequest accepts only `{}`, rejecting mode/full/clearBeforeSync. DeleteSourceRequest accepts confirmationToken only. There is no full mode or metadata-only reset.

## Sources and metadata (P2)

P3 uses actions: source configuration CRUD/test/delete preview requires DATASOURCE_MANAGE (GLOBAL for creation, GLOBAL or the specific DATASOURCE otherwise). Lists filter managed sources before pagination. Synchronization/task records require SYNC_EXECUTE. Structure lists/details filter RESOURCE_READ; complete definitions additionally require DDL_EXPORT. All writes require CSRF.

| Method and path | Behavior |
| --- | --- |
| GET /api/datasources | Pagination with pageNo/pageSize/keywords as above |
| GET /api/datasources/{id} | Settings, revision, credentialConfigured, count and last-sync time |
| POST /api/datasources | Create: 201, Location and data.id |
| PUT /api/datasources/{id} | Update with current revision |
| POST /api/datasources/test | GLOBAL/DATASOURCE_MANAGE; accepts creation configuration fields to test an unsaved new connection; 200 + data=null |
| POST /api/datasources/{id}/test | DATASOURCE_MANAGE; no body tests saved settings; configuration fields plus revision test an edit draft; 200 + data=null |
| POST /api/datasources/{id}/sync | body={}; 202, Location and data.taskId |
| GET /api/datasources/{id}/objects | Pagination with optional kind and object/column names and effective remarks |
| GET /api/catalog/objects/{id} | summary + structure + note + columnNotes + attachments + category + actions, with definition/expression access restricted |
| GET /api/datasources/{id}/tasks | Paginated executions, newest first |
| GET /api/task-runs/{id} | Status, local times, counts, errorCode/warningCode |
| GET /api/task-runs/{id}/differences | Difference list; unavailable file returns DIFF_LOG_UNAVAILABLE |
| GET /api/datasources/{id}/delete-summary | Scope counts, revision and five-minute single-use confirmationToken |
| DELETE /api/datasources/{id} | Confirm whole-source deletion; returns deleted, cleanupComplete, warningCode |

Settings fields: name, enabled, databaseType, host, port, databaseName, schemaName, username, credentialAction, password, tls, revision. databaseType is MYSQL/POSTGRESQL/ORACLE/SQLSERVER; enabled/tls require explicit booleans. KEEP/CLEAR accept only absent/null passwords; REPLACE requires nonempty text. Creation rejects KEEP; updates reject type/database changes. Host/database accept restricted characters rather than JDBC URLs or properties. Schema case is preserved.

Draft connection tests reuse configuration validation, CSRF and read-only adapters. They check complete catalog access without allocating IDs, storing configuration/credentials, creating tasks or merging metadata. New drafts reject KEEP. Edit drafts hold the source lock and validate the revision and immutable type/database; KEEP resolves that source's saved password while REPLACE/CLEAR only change credentials for this test. Success does not prove that an account lacks write privileges; configure read-only access in the database. Editing the form clears its previous test result.

New error codes: SOURCE_BUSY, SOURCE_DISABLED, SOURCE_CONNECTION_FAILED, SOURCE_PERMISSION_DENIED, SOURCE_CHANGED, SOURCE_LIMIT_EXCEEDED, SOURCE_DRIVER_MISSING, SOURCE_UNSUPPORTED, CREDENTIAL_KEY_UNAVAILABLE, DELETE_PREVIEW_EXPIRED, DIFF_LOG_UNAVAILABLE. Task/deletion warnings: DIFF_LOG_WRITE_FAILED, SERVICE_INTERRUPTED, EXTERNAL_CLEANUP_FAILED. Only proven-complete collection merges; see [P2 adapters and limits](p2.md).

## Annotations, categories and resource permissions (P3)

Session user adds policyVersion, globalActions and managementActions. Protected responses include X-Idict-Policy and Cache-Control: no-store. ANNOTATION_EDIT / DDL_EXPORT and related actions require RESOURCE_READ for the same object. Unreadable objects/attachments return NOT_FOUND.

| Method and path | Behavior |
| --- | --- |
| GET /api/catalog/sources | Safe source DTO: name, type, schema identity, visible count/actions; no connection configuration |
| GET /api/catalog/search | pageNo/pageSize/keywords; optional sourceId/kind/categoryId/uncategorized/includeDescendants (default false); permissions precede pagination/counts |
| GET /api/catalog/kinds | Optional sourceId/keywords/categoryId/uncategorized/includeDescendants (default false); returns objectType/objectCount across the entire visible scope, independent of list pagination; category and parsed-field matching follow search semantics; only nonzero kinds are returned without revealing denied objects |
| PUT /api/catalog/objects/{id}/note | ANNOTATION_EDIT + RESOURCE_READ; table/view annotations |
| PUT /api/catalog/objects/{id}/columns/{key}/note | Same access; key is columnKey from detail columnNotes |
| POST /api/catalog/objects/{id}/attachments | Same access; multipart file field; 201 + Location + attachment DTO |
| GET /api/attachments/{id} | Current owner RESOURCE_READ; PNG/JPEG bytes with no-store |
| DELETE /api/attachments/{id} | ANNOTATION_EDIT + RESOURCE_READ; deleted/cleanupComplete/warningCode |
| GET /api/datasources/{sourceId}/categories | Visible categories, ancestors/counts; manage=true additionally needs CATEGORY_MANAGE or RULE_MANAGE; optional keywords |
| GET/POST /api/datasources/{sourceId}/categories | POST requires CATEGORY_MANAGE; 201 + Location + id |
| GET/PUT/DELETE /api/datasources/{sourceId}/categories/{id} | Management detail/update/delete; update carries revision, delete uses revision query parameter |
| PUT /api/catalog/objects/{id}/category | CATEGORY_MANAGE + RESOURCE_READ; categoryId/null, origin=MANUAL/RULE, revision/null |
| GET/POST /api/datasources/{sourceId}/rules | RULE_MANAGE; bounded list/create; 201 + Location + id |
| GET/PUT/DELETE /api/datasources/{sourceId}/rules/{id} | RULE_MANAGE; category-style revision controls |
| POST /api/datasources/{sourceId}/rules/preview | RULE_MANAGE; revision and plan for visible objects |
| POST /api/datasources/{sourceId}/rules/apply | RULE_MANAGE + CATEGORY_MANAGE; body={revision}; shared planner revalidates |
| GET/POST /api/admin/roles/{roleId}/grants | USER_MANAGE; role grant list/create; 201 + Location + id |
| GET/PUT/DELETE /api/admin/roles/{roleId}/grants/{id} | USER_MANAGE; optimistic revision; scope identity is immutable on update |
| GET /api/admin/permissions/targets | USER_MANAGE; safe source/schema/object identifiers for granting access |
| GET /api/admin/permissions/preview | USER_MANAGE; userId/action, objectId required for resource actions; optional sourceId for management; allowed/reason/matching/readMatching |

Note fields: commentMode, commentOverride, description, updateFrequency, businessUpdatedAt, revision. INHERIT requires null commentOverride; OVERRIDE requires a string, including empty. First-write revision is null; existing records require the latest decimal revision. Column notes reject frequency/business time. Category fields: parentId/null, name, sortOrder, revision. Rule: name, priority, enabled, condition, categoryId, revision. Grant: action, effect, scopeType, sourceId/null, schemaKey/null, resourceKey/null, revision. See [P3](p3.md) for missing/null/empty semantics and supported limits.

U1–U6 adds a paired column-note form: OVERRIDE may provide two non-null strings fieldLabel and fieldRemark instead of legacy commentOverride, never both forms together. Either or both strings may be empty. INHERIT supplies no overrides. Responses include raw source text, parsed source values and the effective pair. Object notes retain the preceding contract; see the [field annotation additions](ui-optimization.md) for compatibility, parsing policies and limits.

New stable codes: INVALID_DESCRIPTION, INVALID_ATTACHMENT, ATTACHMENT_STORAGE_FAILED, CATEGORY_INVALID, RULE_INVALID. Concurrent/stale rule previews return CONFLICT; source-lock contention returns SOURCE_BUSY. The frontend uses AUTHORIZATION_CHANGED when rejecting an old permission generation. Image responses are an explicit binary exception to the business JSON envelope.

## Samples, scheduling and queries (P4)

| Method and path | Behavior |
| --- | --- |
| GET/PUT /api/datasources/{id}/sample-config | DATASOURCE_MANAGE; connection, storage and revision; updates return cleanupComplete/warningCode |
| GET/POST /api/datasources/{id}/sample-rules | RULE_MANAGE; list/create, 201 + Location + data.id |
| GET/PUT/DELETE /api/datasources/{id}/sample-rules/{ruleId} | RULE_MANAGE; detail/update/delete with revision |
| POST /api/datasources/{id}/sample-rules/preview | RULE_MANAGE; saved rule matches for readable objects |
| GET /api/catalog/objects/{id}/sample | SAMPLE_READ + RESOURCE_READ; status, sampledAt, errorCode, result |
| POST /api/datasources/{id}/samples/sync | SYNC_EXECUTE; body={}, 202 + Location + taskId |
| POST /api/datasources/{id}/queries | QUERY_EXECUTE + RESOURCE_READ for every dependency; synchronous typed result |
| DELETE /api/datasources/{id}/queries/{requestId} | Cancel the same user/source operation; absent operations return NOT_FOUND |
| GET/POST /api/datasources/{id}/schedules | SYNC_EXECUTE; list/create, 201 + Location + data.id |
| GET/PUT/DELETE /api/datasources/{id}/schedules/{scheduleId} | SYNC_EXECUTE; detail/update/delete with revision |
| POST /api/datasources/{id}/schedules/preview | SYNC_EXECUTE; body={cron}, returns next five server-local times |

Reading configuration fields: accountMode=INHERIT/SEPARATE, storeType=PLATFORM/REDIS, revision, sourceRevision; SEPARATE: username, credentialAction=KEEP/REPLACE/CLEAR, password. Unknown fields (including retired endpoint and mapping fields) are rejected. GET includes the read-only structure connection summary; status may be RECONFIGURE.

```json
{
  "requestId": "acb0d0c9-7190-4e11-8e19-89367d244f52",
  "sql": "SELECT id, amount FROM orders WHERE id = ?",
  "parameters": [
    {
      "type": "INTEGER",
      "value": "9007199254740993"
    }
  ],
  "maxRows": 100,
  "timeoutSeconds": 10
}
```

Results contain columns (name/type), rows (cells with type/value/truncated), truncated, truncationReason and elapsedMillis. Business values are strings or null; numeric parameters also reject JSON numbers. Unknown fields, full/reset modes and extra timezones are rejected. See [P4](p4.md) for rule actions, syntax, errors, prerequisites, bounds and validation limits.

## P5 exports

| Route | Contract |
| --- | --- |
| POST /api/exports | 201 + Location with ExportDTO. Per-object RESOURCE_READ plus DOCUMENT_EXPORT/DDL_EXPORT; document formats exclude samples. |
| POST /api/exports/preview | Same request body as creation; validates scope and permissions, returns objectCount, packaged and sources (id/name/objectCount/tables/views); creates no job. |
| GET /api/exports/objects | sourceId is required; kind/keywords/format/pageNo/pageSize; returns authorized visible tables/views in that source, filtered before pagination. |
| GET /api/exports | Current user's latest 100 unexpired records. |
| GET /api/exports/{id} | Requester-only job status. |
| GET /api/exports/{id}/download | Requester only; rechecks all objects and versions; binary attachment with no-store. |

Each request is limited to one actual source; allSources=true is rejected. sourceId exports all authorized visible tables/views in that source. objectIds selects explicit objects and may accompany sourceId, in which case every object must belong to that source. Single-source objectIds-only requests remain compatible. Required: format=XLSX/DOCX/PDF/DDL and locale=zh-CN/en. XLSX/DOCX/PDF accept missing/false includeSamples and reject true; they always download one native-format file, ignoring packageFiles and never splitting over-200-object exports. DDL requires includeSamples=false and ddlMode=NATIVE/CONVERT; CONVERT requires targetType. Both modes accept optional targetSchema: missing/null/blank means unqualified object names, nonempty values are trimmed, and the source schema is never inherited. Documents reject DDL-only fields. DDL directly returns one UTF-8 SQL with necessary diagnostics in header comments and no batching; preview.packaged=false and preview.ddl exposes counts/status/object diagnostics, as defined in [P5](p5.md). Historical cross-source exports appear INVALID and cannot be downloaded; actual single-source history retains existing download checks.

1.1.0 adds `oracleCharacterMode`: only `format=DDL`, `ddlMode=CONVERT`, `targetType=ORACLE` accepts `STANDARD` or `UNICODE`; omission selects STANDARD. STANDARD uses database-character-set CHAR/VARCHAR2/CLOB while retaining NCHAR/NVARCHAR2/NCLOB for national-character source types. UNICODE selects the national-character-set compatibility mapping. Other combinations reject this field. See [DDL type mappings](../guide/ddl-types.md) for types and capacity limits.

The DDL report retains detailed `issues` and adds `groups`: code, severity, message, sourceFamily, targetFamily and issues. Similar risks are grouped without discarding object/column details or sourceType/targetType. INFO does not contribute to warningCount; that count still reflects individual warning issues. The UI falls back to issues for older reports without groups.

ExportDTO contains id, format, locale, status, startedAt, finishedAt, expiresAt, errorCode, objectCount, filename, fileSizeBytes and ddl. ddl contains the new DDL generation report and is null for other formats/legacy jobs. Successful current-policy documents and new SQL jobs in SUCCESS/SUCCESS_WITH_WARNINGS/PARTIAL_SUCCESS expose final file bytes; others return null. Obsolete PDF/DOCX policies display INVALID and are not downloadable. Times are server-local strings; unfinished jobs have finishedAt=null. Errors: EXPORT_INVALID, EXPORT_STALE, EXPORT_BUSY, EXPORT_FAILED, EXPORT_INTERRUPTED, EXPORT_NO_SQL. See [P5](p5.md) for statuses and boundaries.

[Field label/remark and parser-policy contract additions](ui-optimization.md)


Visible to regular users (visibleToUsers) is a table/view property, default true, and never replaces grants. Only system administrators can change it. False overrides database, schema and object grants for every non-administrator across lists, search, counts, details, fields, attachments, samples, queries and exports. Administrators can maintain hidden objects. All exports exclude hidden objects by default; only administrators may explicitly set includeHidden=true. Visibility changes increase content revisions and invalidate previous export downloads.

POST /api/datasources/{id}/sample-config/test: DATASOURCE_MANAGE; same request as PUT; returns checkedObjects/totalObjects, maximum 20 zero-row object checks.

[读取账号与可见性 / Reading accounts and visibility](read-accounts-and-visibility.md)

## Profile and password commands

| Method and path | Access and request |
| --- | --- |
| GET /api/auth/profile | Authenticated; own profile without administrative notes |
| PUT /api/auth/profile | Authenticated + CSRF; displayName, phone, email, locale, revision |
| POST /api/auth/change-password | Authenticated + CSRF; currentPassword, newPassword, confirmation |
| POST /api/admin/users/{id}/password | USER_MANAGE/GLOBAL + CSRF; newPassword, confirmation, revision; cannot target the actor |

CurrentUser session responses add displayName. Profile-only saves preserve sessions; passwords or actual account-access changes invalidate old sessions. New errors: INVALID_PROFILE, CURRENT_PASSWORD_INCORRECT, PASSWORD_MISMATCH, PASSWORD_UNCHANGED, PASSWORD_CHANGE_THROTTLED.

## Batch resource grants

POST/PUT `/api/admin/roles/{roleId}/grants/batch` requires system administrator membership and CSRF. Fields: actions (1–5 unique resource actions), effect, scopeType, sourceId, schemaKey, resourceKey. PUT additionally requires the complete original group as originals (id/revision pairs); POST rejects nonempty originals. Returns created/removed/skipped. DELETE at the same path accepts all group id/revision pairs. Targets are immutable, changed membership/revisions return CONFLICT, and validation/write failures roll back the whole request. Single-grant APIs remain but create/update accept only the five resource actions.

## Operation audit

System-administrator read-only endpoints: `GET /api/admin/audits` and `GET /api/admin/audits/{id}`. List parameters are pageNo/pageSize, operator, action, result, sourceId, target and from/until. Dates use server-local `yyyy-MM-dd HH:mm:ss`, including the end second. Sort by occurred_at/id descending, with at most 100 rows per page. Missing historical context is null and displayed as unavailable. There are no update, delete or export endpoints. Fields, events and rate bounds are described in the [optimization record](optimization.md). Missing Word engines return WORD_ENGINE_UNAVAILABLE; temporary file-read failures return EXPORT_FAILED without destroying a valid artifact.


Audit grouping accepts actionGroup: SECURITY, IDENTITY, SOURCE, COLLECTION, OUTPUT, OTHER; resultGroup: SUCCESS, ATTENTION, FAILED, OTHER. Omitted groups mean all; unknown groups return BAD_REQUEST. Groups intersect with existing exact action/result filters. target matches stored targetName or sourceName. DTO adds targetKind (display type, derivable from stable legacy actions without backfilling targetType) and resultGroup. Raw names, types, IDs and codes are retained. Management catalog search and kinds accept includeDescendants (default false) for up to four category levels, applied before count/paging with the same visibility and keyword filters. See [six refinements](ui-refinement.md).

## Compatible additions in the second optimization

`GET /api/catalog/portal/sources/{sourceId}/objects/{resourceKey}` resolves a portal object by logical identity; resourceKey is a 64-character lowercase hexadecimal digest. Reuse the ID-based endpoint's authentication, authorization, hidden-object filtering and field redaction. Return BAD_REQUEST, NOT_FOUND or the existing authorization error as appropriate. Retain `/api/catalog/portal/objects/{id}`.

Object columns add `displayType` for complete source declarations, preserving rawType, length, precision and scale. `businessUpdatedAt` remains String/null and accepts single-line descriptive text of up to 128 UTF-16 units from release V2, without date-format validation. DDL issues add optional sourceType/targetType; older reports may omit them. See [Second product optimization](product-optimization-2.md) for behavior and upgrade boundaries.
