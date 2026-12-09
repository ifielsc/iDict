# Current data model

[简体中文](../../zh-CN/design/data-model.md) · [Design home](README.md)

This model implements D02, D03, D04, D05, D06, D10 and D12. Store current extracted structures, independent manual records, grants and runtime configuration. Differences belong in logs rather than schema-version tables. These are logical tables and constraints; vendor DDL begins in P1 and evolves with each feature.

## Object identity

Platform entities use independent Long IDs, serialized as strings in management APIs. Synchronization matches logical identities, not list positions or database OIDs.

`resource_key` is the lowercase SHA-256 of the canonical tuple `[sourceId,catalog,schema,objectType,objectName,routineSignature]`, encoded as fixed-order UTF-8 JSON. Distinguish null and empty strings; do not concatenate ambiguous strings. Adapters normalize comparison identifiers according to the source rules while retaining original spelling. Never lowercase every identifier. Verify the tuple after a matching hash.

Tables/views have a null routineSignature. Overloaded routines include distinguishing parameter types and package ownership as applicable. `column_key` combines resource_key with the canonical column name. Recreation of the same logical name/type within a source retains associations; renaming creates a new identity. Deleting and re-adding a source creates a new sourceId and starts all associations afresh.

Manual notes, category assignments and object grants refer to sourceId/resource_key rather than only a collected row ID. When a source object disappears, remove current metadata; retained manual records are hidden and grants inactive until the same identity reappears. Those records are not historical schemas. Deleting the entire source removes them all.

## Sources and current structures

The following tables have id fields by default. Mutable configuration has created_at/updated_at in server local time. row_revision prevents concurrent overwrites; it is not a stored historical version.

| Logical table | Key fields | Constraints and relationships |
| --- | --- | --- |
| ifd_datasource | name, enabled, catalog_scope, schema_scope, account_mode, sample_store, last_sync_at, row_revision | One logical business database; create another source when changing to a different business database |
| ifd_connection | source_id, purpose, db_type, host, port, database_name, username, credential_cipher, options | Unique source_id + purpose; purpose is always METADATA; no platform connection here |
| ifd_read_account | source_id, username, credential_cipher | Separate reading credentials on the same source; no endpoints or mappings |
| ifd_meta_object | source_id, resource_key, original locator, object_type, source_comment, definition_text, definition_status, structure_hash, source_properties | Unique source_id + resource_key; current definition only |
| ifd_meta_column | object_id, column_key, name, ordinal, raw_type, normalized_type, length, precision, scale, nullable, default_expr, identity_expr, source_comment | Unique object_id + column_key; retain generated-column, zone and character semantics |
| ifd_meta_constraint | object_id, name, kind, expression, referenced_resource_key, update_rule, delete_rule | Primary, unique, foreign and CHECK constraints; adapters derive stable keys for unnamed constraints |
| ifd_meta_constraint_column | constraint_id, ordinal, column_name, referenced_column_name | Unique constraint_id + ordinal; preserve compound order |
| ifd_meta_index | object_id, name, unique_flag, method, predicate, source_properties | Preserve ordinary, unique, expression and filtered index properties |
| ifd_meta_index_column | index_id, ordinal, column_name, expression, direction, included_flag | Unique index_id + ordinal; not merely a comma-separated list |
| ifd_meta_parameter | object_id, ordinal, name, mode, raw_type, default_expr | Routine parameters and return types; support overloads |
| ifd_meta_dependency | object_id, referenced_locator, dependency_kind | Current known dependencies; explicitly mark unresolved/invisible targets |

Base object types are TABLE, VIEW, TRIGGER, FUNCTION and PROCEDURE. Adapter capabilities extend sequences, materialized views, packages and vendor-specific objects without discarding original text. Definition status distinguishes AVAILABLE, NOT_APPLICABLE, NO_PERMISSION and UNSUPPORTED. Read errors fail a run rather than masquerading as absent definitions. Permission loss must not overwrite an existing valid definition.

## Manual records and categories

| Logical table | Key fields | Constraints and relationships |
| --- | --- | --- |
| ifd_object_note | source_id, resource_key, comment_mode, comment_override, description, update_frequency, business_updated_at | Unique source_id + resource_key; controlled rich text/Markdown description; business_updated_at is nullable 128-character text from release V2 |
| ifd_column_note | source_id, resource_key, column_key, comment_mode, comment_override, description | Unique source_id + column_key |
| ifd_attachment | source_id, owner_resource_key, storage_key, mime_type, size, original_name | Runtime-directory files; authorize downloads by owner without public physical paths |
| ifd_category | source_id, parent_id, name, sort_order | At most four levels, no cycles or cross-source parent relationships |
| ifd_object_category | source_id, resource_key, category_id, assignment_origin | One main category per object; origin MANUAL or RULE |
| ifd_rule | source_id, kind, name, priority, enabled, condition_json, action_json | kind CATEGORY or SAMPLE; current rules only |

comment_mode is INHERIT or OVERRIDE. INHERIT displays the source comment; OVERRIDE displays manual content, including an intentional empty value. Oracle empty-string behavior must not turn an empty override into inheritance: store the mode separately. Synchronization only updates source_comment.

U1–U6 addition: V6 adds field_label_override, field_remark_override and field_pair_set to field notes, with source-level ifd_comment_policy storing parse_type, parse_rule and revision. INHERIT derives the label/remark from current policy; OVERRIDE stores an independent pair while descriptions remain. Policy changes freeze legacy overrides and advance source content revision; whole-source deletion removes the policy. V7 repairs historical export ID zero without losing links. See the [implementation record](../development/ui-optimization.md) for the model, API, migrations and executed verification scope.

Separate business update time, last synchronization, sample collection and manual edit timestamps. Update frequency is descriptive and does not become Cron automatically. Business information uses explicit fields; retired extension properties are removed.

Classification uses structured all/any/not conditions on names, schemas, types, comments and fields. Sort by priority and rule ID; the first match wins. Manual assignments take precedence; rules replace only RULE results. Unmatched objects use a virtual uncategorized node. Validate the resulting subtree depth when moving a category.

## Permissions and runtime records

| Logical table | Key fields | Constraints and relationships |
| --- | --- | --- |
| ifd_instance_guard | id=1 | V13 singleton; a dedicated connection holds platform ownership on non-SQLite databases; no lease/heartbeat fields |
| ifd_user | login_name, password_hash, enabled, locale, display_name, department, phone, email, remark | Unique login; setup creates an administrator without a shared default password |
| ifd_role | code, name, enabled, system_admin | Unique code; explicit system administrator identity and configurable other roles |
| ifd_user_role | user_id, role_id | Unique pair |
| ifd_grant | role_id, action, effect, scope_type, source_id, schema_key, resource_key | ALLOW/DENY; validate scope fields; database grants are not expanded into object lists |
| ifd_schedule | source_id, task_type, cron, enabled, row_revision | Unique source_id + task_type; metadata/sample tasks only, no synchronization mode or zone |
| ifd_task_run | source_id, task_type, trigger_type, requested_by, status, started_at, finished_at, total_count, success_count, failure_count, error_code, error_args, warning_code, diff_log_ref | Run record only; no heartbeat, lease, recovery cursor or cancellation flag |
| ifd_sample | source_id, resource_key, store_type, schema_hash, rule_hash, sampled_at, row_count, status, payload_or_key | Unique source_id + resource_key; replace current samples without historical snapshots |
| ifd_export_file | requested_by, source_ids, resource_keys, format, locale, status, started_at, finished_at, error_code, storage_key, expires_at | Background exports keep their own status; reauthorize downloads; deleting any included source invalidates the entire file |
| ifd_audit_log | actor_id, action, target_type, target_id, occurred_at, result_code, summary | No credentials, query results or recoverable complete structures |
| ifd_setting | setting_key, value_json | Unique setting_key; nonsecret settings only |
| ifd_id_alloc | entity_key, next_value | Per-entity allocation, finalized after five-database validation |

Users and roles are global. Source deletion removes grants targeting that source, not users, roles or grants for other sources. Connection rows and attachment ownership cannot be shared across sources. See the [deletion contract](synchronization-and-tasks.md).

## Platform type conventions

| Logical type | SQLite | MySQL | Oracle | SQL Server | PostgreSQL |
| --- | --- | --- | --- | --- | --- |
| Long ID | INTEGER | BIGINT | NUMBER(19,0) | BIGINT | BIGINT |
| Boolean | INTEGER 0/1 | TINYINT 0/1 | NUMBER(1) 0/1 | BIT | BOOLEAN |
| Local date-time | Fixed-format TEXT | DATETIME | TIMESTAMP | DATETIME2 | TIMESTAMP WITHOUT TIME ZONE |
| Long Unicode text/JSON | TEXT | LONGTEXT with Unicode charset | NCLOB | NVARCHAR(MAX) | TEXT |

Enums use stable strings. JSON uses ordinary text with application validation; the first release does not depend on vendor JSON queries. Finalize lengths, index limits, character sets, precision and driver bindings against all five platforms during migration implementation. Configuration uniqueness uses canonical keys rather than platform default collations.

Technical metadata children may cascade through parent IDs. Manual records and object grants must not cascade from meta_object. Validate source ownership on every read/write. Bind values and validate/quote identifiers through adapters. Preserve large integers, decimals, binary values and zoned source sample values with explicit type information rather than lossy JSON/JavaScript conversions.



Samples and controlled queries use the structure source type, host, port, database, schema, TLS and original table/view names. INHERIT uses the structure account; SEPARATE stores only a separate username and encrypted password. Independent endpoints and object mappings are removed. Accounts may be identical. RECONFIGURE only means that an account must be selected again; no old connection is retained. Read failures never fall back to another account, object or platform connection.

Visible to regular users (visibleToUsers) is a table/view property, default true, and never replaces grants. Only system administrators can change it. False overrides database, schema and object grants for every non-administrator across lists, search, counts, details, fields, attachments, samples, queries and exports. Administrators can maintain hidden objects. All exports exclude hidden objects by default; only administrators may explicitly set includeHidden=true. Visibility changes increase content revisions and invalidate previous export downloads.

V9 removes owner/businessDomain JSON keys, SAMPLE connections, mapping table and default_target_schema; adds ifd_read_account and visible_to_users; renames connection_mode to account_mode. See the [current contract](../development/read-accounts-and-visibility.md).
