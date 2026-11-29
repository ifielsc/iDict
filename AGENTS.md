# iDict maintenance rules

Read `document/standards/README.md` and `document/zh-CN/design/README.md` before implementation. English design documents live under the matching `document/en/design/` paths. Explicit user instructions override repository conventions and reference projects.

P0 defines behavior and acceptance criteria. Do not label planned application behavior or database compatibility as tested. P1 creates the application scaffold; P2 through P6 implement and verify the remaining requirements.

Use Java 21, package `com.ifielsc.idict`, Maven groupId `com.ifielsc`, and product version `1.0.0`. Keep the nine-module dependency direction in the architecture document. Keep business logic out of controllers and database-specific SQL inside adapters or platform persistence.

The application is permanently single-instance. Source connections are read-only and must never fall back to the platform connection. Use server local date-time for platform records and scheduling, without UTC conversion or per-user/per-schedule zones. Keep only current metadata and samples. Synchronization is incremental only; a first import uses the same operation. A complete rebuild requires deletion of the whole data source and its associated records, followed by a new data source. Do not introduce full-sync flags, clear-before-sync parameters or a separate metadata-reset endpoint.

Update paired Chinese and English design documents together, including identifiers, examples and acceptance cases. Run `python tools/docs/check.py` after document changes. Preserve third-party notices and add MIT headers to original code. Do not copy iJob historical migrations, cluster protocols or iDictionary unfinished implementations as verified behavior.

Runtime data, credentials, configurations and reports belong outside this source tree, following `document/operations/workspace-and-environments.md`. Never implicitly reuse another project's databases or services. No remote publication during local development.
