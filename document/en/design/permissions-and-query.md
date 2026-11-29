# Permissions and read-only queries

[简体中文](../../zh-CN/design/permissions-and-query.md) · [Design home](README.md)

Combine users, configurable roles, actions and resource scopes to implement D02, D10, D11 and D12. Authorization covers both entry points and server-side lists, details, search, samples, queries, logs, attachments and downloads.

## Actions and scopes

| Action | Scope | Meaning |
| --- | --- | --- |
| RESOURCE_READ | DATASOURCE / SCHEMA / OBJECT | Read current structures and manual descriptions |
| SAMPLE_READ | DATASOURCE / SCHEMA / OBJECT | Read collected samples |
| QUERY_EXECUTE | DATASOURCE / SCHEMA / OBJECT | Execute controlled queries on sample connections |
| DOCUMENT_EXPORT | DATASOURCE / SCHEMA / OBJECT | Export Excel, Word and PDF |
| DDL_EXPORT | DATASOURCE / SCHEMA / OBJECT | Read/export complete definitions and generate DDL |
| SYSTEM_MANAGE | GLOBAL | Provided only by the system administrator role: annotations, categories, sources, synchronization, rules, users/grants and audits |

SAMPLE_READ, QUERY_EXECUTE, DOCUMENT_EXPORT, and DDL_EXPORT additionally require RESOURCE_READ on the same object. Validate action/scope combinations server-side. Login alone grants no database access; administrators assign explicit scopes.

Approved simplification on 2026-11-21: ordinary roles can receive only the five resource actions. SYSTEM_MANAGE is provided by enabled system administrator role membership and cannot be granted through resource APIs. The seven former management keys remain internal operation aliases for the same administrator-only check. Legacy grant rows are retained but ineffective and never promote a role. Resource Select all excludes system management.

## Evaluation

1. Users and roles must be enabled. Explicit system_admin identity has global access, while remaining subject to source read-only rules and audits.
2. For other roles, collect matching action grants at source, schema and object levels.
3. Any matching DENY in an enabled role overrides all ALLOW entries. Allow only with at least one ALLOW and no DENY; otherwise deny.
4. Check prerequisites such as RESOURCE_READ and current object existence within the accessible scope.

Specific object grants do not implicitly override denies. Provide effective-access previews with reasons. Categories organize content but do not grant access. Evaluate database/schema scopes dynamically for new objects. Object grants use logical identities: same-name recreation retains them, rename does not, and deleting/re-adding a source starts authorization afresh.

For example, role A allows RESOURCE_READ on database A, while role B denies it on salary. A user with both cannot see salary, but sees new ordinary tables. QUERY_EXECUTE on salary without effective RESOURCE_READ still denies queries.

After grant updates, clear local permission caches and refresh frontend access state. Filter lists/search before pagination/counts; matching fields belong to authorized objects. Category counts exclude hidden objects. Direct inaccessible IDs use consistent invisible/not-found semantics. Resolve attachment ownership on every download rather than trusting file IDs.

## Query execution

Samples and controlled queries use the structure source type, host, port, database, schema, TLS and original table/view names. INHERIT uses the structure account; SEPARATE stores only a separate username and encrypted password. Independent endpoints and object mappings are removed. Accounts may be identical. RECONFIGURE only means that an account must be selected again; no old connection is retained. Read failures never fall back to another account, object or platform connection.

Parse the whole statement, including joins, subqueries, CTEs, set operations and physical relations. Distinguish CTEs from tables and resolve aliases. Accept only a verified single read-only query subset; reject parse failures, unknown dialect constructs and unresolved dependencies. Normalize identifiers by dialect and bind parameters.

Block DML, DDL, multiple statements, modifying CTEs, SELECT INTO, file output, locking reads, cross-source links, dynamic execution and unapproved functions/table functions. Use restricted database credentials, supported read-only sessions and SQL controls together; a JDBC readOnly hint alone is insufficient. Administrators obey the same query rules.

A view grant permits its result, not direct access to base tables. Every directly referenced query object needs authorization. Views require source permissions, without automatic expansion to another source. Since definitions may reveal dependency names, complete definition text additionally requires DDL_EXPORT and is omitted from ordinary structure details.

Limit duration, rows, result bytes and concurrency per user/source. Display truncation explicitly. On request cancellation, attempt Statement cancellation and release connections without creating durable cancellation tasks. Bound previews for large/binary values.

Samples and queries share masking policies. Prohibited fields cannot appear in projections, predicates, ordering or aggregates. Prefer approved source-side masked views for complex sensitive logic; string replacement is not complete isolation. First-release grants remain table/view-level without a general row-policy engine.

## Export and audit

Capture actor, selection and language when creating an export. Re-evaluate resources server-side; supplied IDs cannot expand scope. Reject explicit selections containing unauthorized objects and ask the user to refresh. Include only visible categories and required ancestors, with a separate uncategorized section.

At download, recheck file ownership and action permissions for every included object. Revocation, source deletion or object invalidation prevents old downloads. Invalidate whole mixed-source files. Samples are excluded by default and require SAMPLE_READ when included. Do not silently add unauthorized dependencies; report missing prerequisites.

Audit actor, action, identifiers, local time, result, counts and sanitized errors. SQL may contain secrets, so store sanitized summaries or fingerprints rather than full result sets. Source deletion retains a minimal deletion audit, not its structures/manual content. Report audit failures after business commit separately without repeating business actions.

Visible to regular users (visibleToUsers) is a table/view property, default true, and never replaces grants. Only system administrators can change it. False overrides database, schema and object grants for every non-administrator across lists, search, counts, details, fields, attachments, samples, queries and exports. Administrators can maintain hidden objects. All exports exclude hidden objects by default; only administrators may explicitly set includeHidden=true. Visibility changes increase content revisions and invalidate previous export downloads.
