# Permanent samples and structure definitions

[简体中文](../../zh-CN/development/permanent-samples-and-definitions.md) · [Design home](../design/README.md)

The user-approved changes of 2026-11-19 replace the earlier expiry and additional-information design.

- Tables, views and columns no longer have a sensitive-information flag. Remove `extensions` from note DTOs, requests and storage. Descriptions, field labels/remarks and visibility remain. REDACT/DENY sample policies continue to control masking.
- Remove rule `ttlSeconds` and sample DTO/storage `expiresAt`/`expires_at`. Platform and Redis samples do not expire with time; new Redis records have no TTL. Structure, rule and reading-account changes still invalidate samples. A missing Redis payload means storage unavailable. Manual or scheduled collection replaces current samples. Export-file expiry is unchanged.
- Each export selects one source and all or selected tables/views within it. PDF, Word and Excel exclude samples; DDL returns one SQL file. See [exports](p5.md).
- Full category paths use blue leaves and muted ancestors and wrap on narrow layouts. Remove duplicate inner note/export headings. Export checkboxes share an 8px gap. Reading-account test success/errors appear immediately below the test button and clear when inputs change.

## Administration sample table density

The administration Current sample table uses 30px standard data rows and an approximately 40px two-line header. Field names and localized labels remain visible with tighter vertical cell padding. Long or multiline values use single-line ellipsis and the existing hover tooltip for full content; NULL tags fit within the same row height. This styling applies only to administration sample tables.

## Definitions and examples

MySQL tables use read-only `SHOW CREATE TABLE`, omitting the runtime auto-increment counter to avoid treating inserts as structure changes. PostgreSQL definitions combine collected columns, defaults, identity/generated expressions, constraints, foreign keys and native index definitions. Sequence definitions use configuration parameters, not runtime counters. Oracle and SQL Server show reference DDL for collected common structures. Generated content is labeled as such: partitions, inheritance, grants, security policies, physical storage and special indexes/constraints may be incomplete; verify against the source before execution. DDL_EXPORT permission still protects structure definitions. This display does not expand the existing DDL conversion exporter's supported scope. The application never executes generated SQL.

References: [MySQL SHOW CREATE TABLE](https://dev.mysql.com/doc/refman/8.4/en/show-create-table.html), [PostgreSQL system information functions](https://www.postgresql.org/docs/18/functions-info.html), [PostgreSQL CREATE TABLE](https://www.postgresql.org/docs/18/sql-createtable.html).

The isolated synthetic PostgreSQL demo contains `commerce.customers`, `orders`, `order_items`, `order_view`; foreign keys `fk_orders_customer` / `fk_items_order`; trigger `trg_orders_updated_at`; functions `fn_set_updated_at` / `fn_order_total`; procedure `sp_customer_order_summary`; sequence `seq_order_no` and the item identity sequence. Product accounts are read-only. Normal incremental synchronization imports these examples. Ports, accounts, data directories and reports belong only in workspace runtime resources.
