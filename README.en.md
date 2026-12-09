# iDict

[简体中文](README.md) · [Website](https://idict.ifielsc.com) · [Download 1.1.0](https://github.com/ifielsc/iDict/releases/tag/v1.1.0)

iDict is a lightweight, single-instance data dictionary with Chinese/English and light/dark themes. Read-only connections to MySQL, PostgreSQL, Oracle and SQL Server collect current tables, views, columns and definitions incrementally. Categories, parsed comments and maintained documentation provide context for authorized search, samples, controlled queries and exports.

## Download and install

| Environment | Package | Requirements |
| --- | --- | --- |
| Windows | [Native ZIP](https://github.com/ifielsc/iDict/releases/download/v1.1.0/idict-1.1.0-native.zip) | Java 21; includes WinSW service controls |
| Linux | [Native TAR.GZ](https://github.com/ifielsc/iDict/releases/download/v1.1.0/idict-1.1.0-native.tar.gz) | Java 21, Bash, coreutils and util-linux; systemd supported |
| Docker | [Docker ZIP](https://github.com/ifielsc/iDict/releases/download/v1.1.0/idict-1.1.0-docker.zip) / [TAR.GZ](https://github.com/ifielsc/iDict/releases/download/v1.1.0/idict-1.1.0-docker.tar.gz) | Linux/amd64 Docker Engine and Compose; offline image included |

Windows and Linux share the same Native contents in two archive formats. Verify [SHA256SUMS.txt](https://github.com/ifielsc/iDict/releases/download/v1.1.0/SHA256SUMS.txt) before extraction, then follow [installation and operation](document/en/deployment/README.md). Native Word export requires separately configured LibreOffice; Docker includes its runtime. Obtain MySQL/Oracle drivers separately and place them in the independent data home's `drivers/` directory.

One JAR includes the frontend, with SQLite by default. Run `configure` to create independent configuration and a random administrator password, then `start`. Management uses `/admin` and reading uses `/portal`. Follow the installation manual for complete steps, system services and backups.

## Usage and boundaries

- [User guide](document/en/guide/README.md): connections, categories, notes, authorization, samples, queries and exports.
- [1.1.0 release notes](document/en/releases.md): packages, license materials and version boundaries.
- [Compatibility and verification](document/en/development/release-1.1.0.md): this release's five-platform upgrades, four sources and exact tested versions; [historical 1.0.0 evidence](document/en/development/p6.md) is retained separately.
- [DDL type conversion reference](document/en/guide/ddl-types.md): four-engine mappings, Oracle character policies, capacities and loss explanations.

Platform storage supports SQLite, MySQL, PostgreSQL, Oracle and SQL Server. Sources exclude SQLite. MySQL 8+, PostgreSQL 12+, Oracle 11g+ and SQL Server 2016+ are support baselines; consult the verification record for actual tested versions.

Only current metadata and samples are retained; differences are logged. First imports use the same incremental operation. A complete rebuild deletes the entire source and associated records before adding it again. PDF, Word and Excel exclude samples. DDL is one UTF-8 SQL file for selected objects in one source; review unsupported or lossy conversions. Time follows the server's local clock.

## Development

Java 21, Spring Boot, nine Maven modules, Vue 3, TypeScript and Naive UI. Source roots are `develop/api/idict` and `develop/web/idict`.

[Developer guide](document/en/development/README.md) · [Design contracts](document/en/design/README.md) · [API contracts](document/en/development/api.md) · [Engineering standards](document/standards/README.md)

```sh
python tools/docs/check.py
```

Runtime configuration, connection keys, databases, attachments and verification outputs stay outside the source tree. Private website engineering is excluded from this repository and the source archive.

## License

Original content uses the [MIT License](LICENSE), Copyright (c) 2026 ifielsc. Dependencies retain their own licenses; see [third-party notices](THIRD_PARTY_NOTICES.md) and the [dependency inventory](document/reference/dependencies-1.1.0.json). Release assets include applicable third-party source and build materials.
