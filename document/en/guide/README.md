# iDict 1.1.0 user guide

[简体中文](../../zh-CN/guide/README.md) · [Design home](../design/README.md)

iDict incrementally collects current tables, views, columns and definitions. Administrators organize categories, comments and documentation, then grant readers access to search, samples, controlled queries and exports. It runs as one instance and never writes data or comments to source databases.

## Quick start

1. Follow the [deployment guide](../deployment/README.md), read the initial administrator configuration in the external data directory, and sign in at `/admin`. Change your own password after the first sign-in.
2. Add a MySQL, PostgreSQL, Oracle or SQL Server source, specify its database and schema, test the connection and save. SQLite is a platform database only, not a collection source.
3. Run incremental synchronization. Initial imports and later updates use the same operation. On failure, inspect task errors and permissions without clearing the existing dictionary.
4. Inspect tables, views and columns in dictionary management; add business names, notes and categories. Grant actions and resource scopes to roles, then assign roles to users.
5. Readers sign in at `/portal`, use categories or search, and access samples, queries and exports according to their grants.

## Source connections and security

Metadata, samples and queries always use the same source endpoint. A reading account can inherit the metadata account or use a separate account on that source. Configuration and read failures never fall back to another account or the platform database.

Metadata accounts need enough catalog visibility to establish completeness. MySQL requires SELECT, SHOW VIEW and TRIGGER on the schema and global SHOW_ROUTINE. TRIGGER is a catalog visibility limitation and also permits trigger creation; iDict still uses fixed SELECT/SHOW statements and read-only transactions. Administrators must grant PostgreSQL, Oracle and SQL Server catalog visibility for the intended schema. Use dedicated accounts without business DML grants.

TLS verification requires a trusted certificate chain and matching hostname. MySQL authentication such as caching_sha2_password should use trusted TLS; unencrypted connections do not automatically retrieve the server public key. Deployment administrators supply drivers and certificates. Stored passwords are encrypted; back up the connection key with the data.

## Categories and maintained documentation

Categories support up to four levels. Parent selections include descendant objects, while the tree retains direct membership. Uncategorized objects appear under “Other”. Preview classification rules before applying them; manual classification takes precedence.

Business names and comments support explicit overrides and clearing. Later collection retains valid manual content. Objects with the same identity retain associations; a rename creates a new identity. Only current structure is stored. Difference logs describe changes and cannot restore historical versions.

## Search and permissions

Search names, columns and comments, with matching text highlighted. Grants distinguish reading, samples, queries, document export and DDL export. Source-wide grants cover newly collected objects; explicit denies take precedence. Revocation immediately affects reads and downloads. Only system administrator roles can hold management actions.

## Samples and queries

Administrators choose the platform database or Redis for current samples and configure columns, row limits, filters and masking before collection. Invalid, failed or mismatched samples are not presented as available. Redis failure never switches to another store or account.

Queries accept a controlled read-only SQL subset with row and time limits. Writes, cross-source queries and permission bypasses are unsupported. Column descriptions follow actual SQL field origins; aliases do not redefine provenance.

Simple schedules use server local time. Restarting does not resume interrupted tasks or replay missed schedules. Inspect execution records before starting a manual run.

## Documents and DDL

Each export covers one source or selected tables and views within it. Excel, Word and PDF contain no samples. Word pagination and its table of contents require LibreOffice. PDF and Word use A4 pages.

DDL is one UTF-8 SQL file, with native or cross-database conversion. Target schema is optional; an empty value does not inherit the source schema or create a schema. Review warnings and validate in a separate target environment. Types without reliable mappings, missing dependencies and unsupported integrity constraints prevent affected objects from being generated. Acceptable lossy conversions retain fields and warn; omitted optional attributes also produce diagnostics. PostgreSQL named not-null constraints retain column NOT NULL semantics, with a note that the separate constraint name is omitted.

Export records expire under the retention policy. Filename dates and business timestamps follow server local time. Downloads recheck permissions and task state.

## Administration and audit

The overview shows sources, tables and views, columns, valid samples, recent collection and tasks needing attention. Only system administrators can query operation audit records, filtering by time, action, result, actor and object name. Details include associated objects, sources and trace information; editing and deletion are unavailable.

Switching language or theme preserves the current business location and form drafts. The default login session lasts one day; disabling an account, security changes or sign-out may end it earlier.

## Backup and recovery

Stop the instance and back up all runtime data, platform storage, configuration, connection keys, attachments and sample storage. Validate restoration in independent directories and databases before switching the single instance; see the [deployment guide](../deployment/README.md). Do not clear migration history, reset metadata separately or reset passwords to repair an installation.

A complete rebuild requires deleting the entire source and its associated records, adding it again and running incremental collection. Deletion affects manual content and grants; review the deletion preview and backups first.

## Browsing and maintained information in 1.1.0

Business update information is a description, separate from actual system timestamps. Enter “as of yesterday”, “checked at month end” or a date string, up to 128 UTF-16 units. Line breaks and control characters are rejected, surrounding whitespace is removed and blank becomes null. Update frequency and sync/sample/edit timestamps remain separate; document exports retain the text.

Portal URLs identify the source and object. Share them with authorized users or restore an object by refreshing or using browser back/forward. Deleted, hidden or inaccessible objects appear unavailable; links do not grant access. Query/export draft leave protection remains active.

“Recently viewed” beneath search retains the four most recent successfully opened objects, deduplicated with the latest first. This is not search-term history. Records are isolated by account within the browser tab session, cleared on logout and removed when inaccessible. Samples, notes and credentials are not stored. On phones, scroll the row horizontally.

The data-type column displays the complete known source declaration, including length, fractional precision and applicable BYTE/CHAR or MAX semantics; hover to read long values. Missing parameters are not invented. Document display never replaces source types with DDL target mappings.

DDL preflight shows generated/skipped objects and warning-group counts. Expand a group for objects, members and complete source/target types. General notes are collapsed; actual precision, capacity, empty-string, timezone and automatic-behavior changes remain visible. New preflight, export history and SQL headers use the same grouping; old files are not rewritten.

For cross-database ORACLE exports, “Oracle character settings (advanced)” defaults to ordinary CHAR/VARCHAR2/CLOB. The target database character set must cover source characters; AL32UTF8 is recommended. The Unicode option uses NCHAR/NVARCHAR2/NCLOB. Explicit national-character sources retain N types even under the default policy. Length units and target capacities determine declarations and possible promotion to LOBs; nullability, keys and capacity are still checked. See the [complete type conversion reference](ddl-types.md).
