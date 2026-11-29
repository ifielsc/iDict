# Reading accounts, business notes and visibility

[简体中文](../../zh-CN/development/read-accounts-and-visibility.md) · [Design](../design/README.md) · [API](api.md)

2026-11-18 · VA01–VA06

Samples and controlled queries use the structure source type, host, port, database, schema, TLS and original table/view names. INHERIT uses the structure account; SEPARATE stores only a separate username and encrypted password. Independent endpoints and object mappings are removed. Accounts may be identical. RECONFIGURE only means that an account must be selected again; no old connection is retained. Read failures never fall back to another account, object or platform connection.

Visible to regular users (visibleToUsers) is a table/view property, default true, and never replaces grants. Only system administrators can change it. False overrides database, schema and object grants for every non-administrator across lists, search, counts, details, fields, attachments, samples, queries and exports. Administrators can maintain hidden objects. All exports exclude hidden objects by default; only administrators may explicitly set includeHidden=true. Visibility changes increase content revisions and invalidate previous export downloads.

## Current UI and contract

- VA01: Remove owner/business domain from object and column notes, persisted JSON keys, request validation, responses and exports; retain sensitivity. Show wrapping category paths in notes and selectors.
- VA02: Only system administrators edit regular-user visibility. Annotation-edit grants cannot change it. Columns have no separate visibility toggle.
- VA03: Reading requests allow INHERIT/SEPARATE and require string config revision and structure sourceRevision; stale values conflict. Passwords use explicit KEEP/REPLACE/CLEAR and are never returned.
- VA04: Test checks the connection and zero-row access for at most 20 collected objects, reporting checked/total counts. New or changed separate accounts and saving from RECONFIGURE must pass. An empty directory checks only the connection. Collection and queries still validate objects and column types; the test does not guarantee access to all objects.
- VA05: V9 preserves encrypted credentials only when old endpoints, schema and every mapping match the structure source. Other independent configurations become RECONFIGURE and their credentials are deleted. All SAMPLE connection rows, mapping table, target-schema column and mapping allocator are removed; the config column is renamed without dual writes or compatibility branches. Samples are invalidated and content revisions invalidate old exports. V1–V8 remain as executed migration history.
- VA06: Directory and current structure share a 6px drag area while retaining inner content padding. UI help includes account configuration and same-source examples.

Example: meta_reader reads the structure of commerce.orders; data_reader reads samples and executes custom queries on that same commerce.orders. Identical accounts are allowed. Source structures and data are unchanged.

## Verification scope

Local verification on 2026-11-18: 100 Java tests, 16 frontend unit tests and 15 browser regressions passed. Coverage includes SQLite V8→V9 cleanup, hidden objects overriding database grants, stale downloads, explicit administrator exports, four-dialect account contracts and failure without fallback. The real MySQL demo passed the separate-account read test (3/3), sample collection and controlled queries. Browser coverage includes wide and short windows, 390px narrow screens, native 125%/150% zoom, both languages and light/dark themes.

The preview package matches the final build. There are zero SAMPLE connections, the mapping table is removed, and zero persisted owner/businessDomain keys remain. Original metadata, grants, rules, schedules and attachment tables are unchanged. The other four platform dialects received structural migration checks only; the complete real-database matrix was not run and 8 environment-dependent tests were skipped. Reports remain outside source under runtime/ui-visibility-20261118. No remote or publication was configured.
