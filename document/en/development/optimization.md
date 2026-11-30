# Runtime boundaries and implementation

[简体中文](../../zh-CN/development/optimization.md) · [Developer guide](README.md)

## Single-instance ownership and reads

SQLite holds a lock beside the real platform file; other platforms hold an ifd_instance_guard row transaction lock through a dedicated physical connection outside the business pool. Ownership precedes startup; losing it rejects further work without takeover. The default business pool is one connection, without a high-concurrency capacity guarantee.

Search batches authorized candidates and effective annotations; categories use the same permission-filtered scope. Controlled queries load fields, rules and fingerprints only for referenced objects, then recheck access and structure. Redis accesses exact installation-owned keys, without scanning or clearing the instance.

## Diagnostics, audit and cleanup

Technical logs use stable codes and necessary trace IDs, excluding passwords, original SQL parameters and sample values. Administrator audit retains necessary target snapshots; query/detail APIs are read-only with no edit/delete/export endpoint. Audit failures never repeat committed business work.

Cleanup covers expired exports, expired differences and explicitly identified temporary files; attachments, permanent samples and unknown directories remain. Word export verifies actual files and page numbers, not just process exit codes. See [deployment](../deployment/README.md) for configuration and [API contracts](api.md) for endpoints/access.

## Validation scope

[1.0.0 acceptance](p6.md) consolidates engineering, database, browser, deployment and recovery results. Unexecuted environments and unsupported DDL never count as passes. Focused performance observations are not capacity commitments; untested large-scale throughput, arbitrary SQL and fully streamed exports are not promised.
