# iDict 1.0.0 release notes

[简体中文](../zh-CN/releases.md) · [Project home](../../README.en.md)

First formal version, with V1 as the database installation baseline. Windows/Linux Native installation and Linux/amd64 offline Docker installation support Chinese/English and light/dark themes.

## Downloads and checksums

Packages, project source, applicable third-party source, release manifest and SHA256SUMS.txt are provided together in the [GitHub Release](https://github.com/ifielsc/iDict/releases/tag/v1.0.0). Verify archive hashes and prepare an independent data home using the [installation manual](deployment/README.md). The website is [idict.ifielsc.com](https://idict.ifielsc.com).

## Capabilities

Incremental read-only collection from four source families; current tables, views, columns and definitions; classification rules, comment parsing and maintained notes; role/resource authorization; search, controlled samples and read-only queries; PDF, Word, Excel and single-file DDL exports; audit and configurable file retention. See the [user guide](guide/README.md).

## Compatibility and limits

Permanently single-instance, retaining current metadata and samples with differences in logs. Initial imports are incremental; rebuilding deletes the entire source. Five platform families and four source families are supported; SQLite is not a source. Queries and exports stay within one source; documents exclude samples. Review unsupported or lossy DDL conversions. Time follows the server local clock.

See [verification scope](development/p6.md) for versions and validated scenarios. Passed checks, environment skips and reused evidence are distinguished; they do not establish testing of every database patch or hardware combination.

## Third-party components

Original code uses MIT. Third-party licenses, inventories and applicable source materials are retained. Obtain external MySQL/Oracle drivers separately. Native Java/LibreOffice are supplied by the environment; Docker includes those runtime components. The release manifest records archive and image identities.
