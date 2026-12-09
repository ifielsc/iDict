# iDict release history

[简体中文](../zh-CN/releases.md) · [Project home](../../README.en.md)

## 1.1.0

This release improves object browsing, maintained business information and DDL conversion. The product version is 1.1.0 and the platform migration is V2; migration numbers are independent of product major versions.

### Additions and improvements

- Business update information accepts nullable single-line descriptive text, up to 128 UTF-16 units, including existing date strings or “as of yesterday”. Actual system times still use the server local clock.
- Portal object URLs support refresh, direct links and browser back/forward. Up to four recently visited objects appear below search, isolated by account and browser session and cleared on logout.
- Complete source types are shared by administration, the portal and PDF/Word/Excel, retaining length, precision, scale and applicable BYTE/CHAR or MAX semantics.
- DDL conversion covers more common types and groups diagnostics by reason and type family. Actual precision, capacity and behavior changes remain warnings; general notes are collapsed by default.
- Oracle cross-database strings default to CHAR/VARCHAR2/CLOB with an advanced Unicode policy. Explicit national-character sources retain N types. MySQL/SQL Server length and capacity calculations are improved.
- Fixes include Oracle LONG/LONG RAW, MySQL YEAR/FLOAT(24)/legacy floating declarations, PG MONEY scale, unsigned tinyint, fixed binary and temporal diagnostics. Unknown or complex types remain explicitly unsupported.
- Portal search aligns with administration, theme and language controls, with less space beneath recent visits.

### Upgrade and compatibility

Before upgrading a formal 1.0.0 installation, stop the single instance and back up the platform database, configuration, keys, attachments and sample storage. A fresh installation runs V1 then V2; an existing 1.0.0 installation adds only V2, without rerunning or changing V1. Existing business timestamps become second-resolution date strings and nulls remain null, without recollecting sources. See [installation and upgrades](deployment/README.md).

The JSON name and String/null shape of `businessUpdatedAt` stay unchanged, but its value is no longer guaranteed to parse as a date. External clients must treat it as descriptive text. Upgrade frontend and backend together. Product feature versioning does not promise that every old client needs no adaptation after behavior changes. Once free text is entered, reverting only the JAR is unsafe; restore the complete pre-upgrade backup instead.

The Oracle default affects newly generated files only. Ordinary types require a target database character set that covers source characters; the national strategy also depends on the target national character set. New collection adds money_scale and type identity. Old snapshots with insufficient information are rejected explicitly and can be enriched by normal incremental synchronization without rebuilding a source. Existing exports are not rewritten. See the [DDL type conversion reference](guide/ddl-types.md).

### Downloads and verification

Assets are provided in the [v1.1.0 Release](https://github.com/ifielsc/iDict/releases/tag/v1.1.0); availability follows the public Release. Download matching packages and SHA256SUMS.txt and verify before installation. See the [release verification record](development/release-1.1.0.md) for executed scope; historical 1.0.0 results do not establish verification of new behavior.

## 1.0.0

First formal version, with V1 as the database installation baseline. Windows/Linux Native installation and Linux/amd64 offline Docker installation support Chinese/English and light/dark themes.

### Downloads and checksums

Packages, project source, applicable third-party source, release manifest and SHA256SUMS.txt are provided together in the [GitHub Release](https://github.com/ifielsc/iDict/releases/tag/v1.0.0). Verify archive hashes and prepare an independent data home using the [installation manual](deployment/README.md). The website is [idict.ifielsc.com](https://idict.ifielsc.com).

### Capabilities

Incremental read-only collection from four source families; current tables, views, columns and definitions; classification rules, comment parsing and maintained notes; role/resource authorization; search, controlled samples and read-only queries; PDF, Word, Excel and single-file DDL exports; audit and configurable file retention. See the [user guide](guide/README.md).

### Compatibility and limits

Permanently single-instance, retaining current metadata and samples with differences in logs. Initial imports are incremental; rebuilding deletes the entire source. Five platform families and four source families are supported; SQLite is not a source. Queries and exports stay within one source; documents exclude samples. Review unsupported or lossy DDL conversions. Time follows the server local clock.

See [verification scope](development/p6.md) for versions and validated scenarios. Passed checks, environment skips and reused evidence are distinguished; they do not establish testing of every database patch or hardware combination.

### Third-party components

Original code uses MIT. Third-party licenses, inventories and applicable source materials are retained. Obtain external MySQL/Oracle drivers separately. Native Java/LibreOffice are supplied by the environment; Docker includes those runtime components. The release manifest records archive and image identities.
