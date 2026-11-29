# iDict

[简体中文](README.md) · [P0 design](document/en/design/README.md) · [Maintenance conventions](document/standards/README.md)

iDict is a single-instance data dictionary management system built with Java 21, a Spring Boot Maven reactor, Vue 3 and Naive UI. The product supports Simplified Chinese and English.

It incrementally collects database structures through read-only access to MySQL, Oracle, SQL Server and PostgreSQL. It manages the current dictionary, annotations, up to four category levels, samples and resource permissions, with search, controlled queries and Excel, Word, PDF and SQL exports. The platform database can be SQLite or one of the four server databases.

The first formal version is **1.0.0**, with platform installation baseline **V1**. Windows, Linux and Docker entry points, 20 platform/source core combinations, 16 supported DDL pairs and dual-entry checks are recorded in [1.0.0 consolidated acceptance](document/en/development/p6.md). Oracle support starts at 11g, with 11.2.0.4 as the actual tested anchor. Other exact versions and limits are listed in that record.

## Getting started

Start with the [user guide](document/en/guide/README.md) and [Windows / Linux / Docker deployment guide](document/en/deployment/README.md). One JAR includes the frontend, with SQLite by default. Random initial credentials are stored in the data directory. For development, see the [development entry](document/en/development/README.md) and [API contracts](document/en/development/api.md).

## Design and development

Start with [P0 scope and decisions](document/en/design/README.md) for architecture, data, synchronization, permissions, time and internationalization. The [acceptance checklist](document/en/design/acceptance.md) maps requirements to later implementation tests.

Check documentation structure with:

```sh
python tools/docs/check.py
```

The source locations are `develop/api/idict` and `develop/web/idict`. Keep environment configuration, databases, attachments, external sample storage and logs outside the source tree; see the [environment conventions](document/operations/workspace-and-environments.md).

## License

Original content uses the [MIT License](LICENSE), Copyright (c) 2026 ifielsc. Dependencies retain their own licenses and copyrights; see [third-party notices](THIRD_PARTY_NOTICES.md) and the [resolved inventory](document/reference/dependencies-1.0.0.json). The source repository remains private; public release is separate. The independent website is not included in this repository.
