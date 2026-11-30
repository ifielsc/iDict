# Third-party notices and reuse

iDict original code is MIT, Copyright (c) 2026 ifielsc. Dependencies keep their own licenses; including a component does not relicense it under MIT.

## Reference projects

The read-only engineering reference is the local iJob repository. Its root LICENSE is MIT, Copyright (c) 2026 ifielsc. iDict follows its Maven layering, CRUD naming, Vue app/modules/shared boundaries, Naive UI usage, bilingual documentation and environment separation. iDict does not copy historical migrations, cluster behavior, UTC conventions or source-write behavior.

The following source was reused directly from iJob with its notices preserved:

- `develop/web/idict/packages/ui-directives/`: independent first-party MIT implementation, unchanged package identity `@ijob/ui-directives@1.0.0`; used as the shared vdirs alias by Naive UI and vueuc. Its README documents the supported directive contract.
- `develop/web/idict/src/modules/auth/views/login.css`: static masked gradient outline and glow adapted from iJob auth styling, with its MIT notice retained; the selected iDict branding and artwork are separate assets.
- `develop/web/idict/eslint.config.js`: module-boundary and TypeScript/Vue configuration, adapted for this repository.
- `develop/deployment/native/support/signal-stop.ps1` and process-ownership patterns in the native controllers: adapted from iJob's MIT launchers, retaining attribution. iDict has independent configuration, single-instance behavior and data directories.

Native distributions include unmodified WinSW 2.12.0 (MIT), with its original LICENSE supplied in `licenses/WinSW-LICENSE.txt`. Native Java and LibreOffice are supplied by the deployment environment. Docker distributions include their runtime/component licenses and system-package inventory; external MySQL and Oracle drivers remain excluded.

The iDictionary API is a behavior reference only. No iDictionary source was copied into the iDict runtime. Java application code, catalog adapters and new frontend pages were implemented for iDict.

## Dependency inventory

The shell uses seven Lucide 1.47.0 SVG shapes (Sun, Moon, Earth/Globe2, CircleUserRound, ChevronsLeft, ChevronsRight and BookOpenText), using the same icon library as the iJob reference. Their data is in `src/shared/ui/shell-icons.ts`; original ISC and applicable Feather MIT notices are retained in [lucide.txt](develop/web/idict/public/licenses/lucide.txt), which is distributed as `/licenses/lucide.txt`. The icon data retains its upstream license; no Lucide runtime package is added.

Direct versions are recorded in Maven POMs, package.json, pnpm-lock.yaml and the [toolchain manifest](document/reference/toolchain.json). The verification gate writes the packaged Java runtime inventory outside source. Vite emits `third-party-licenses.txt` containing bundled frontend notices; the packaged application serves this file. Third-party Java JARs retain their own META-INF license/notice files.

| Component family | License metadata / treatment |
| --- | --- |
| Spring Boot 3.5.16 / Framework / Security Crypto / Spring Data Redis 3.5.13 | Apache-2.0 |
| JSQLParser 5.3 | Dual Apache-2.0 / LGPL-2.1-or-later; iDict uses the Apache-2.0 option |
| Lettuce 6.6.0.RELEASE / Netty 4.1.135.Final | Apache-2.0; upstream JAR notices retained |
| redis-authx-core 0.1.1-beta2 | MIT; upstream JAR notices retained |
| MyBatis and MyBatis Spring Boot | Apache-2.0 |
| Flyway Community modules | Apache-2.0 |
| HikariCP / Caffeine | Apache-2.0 |
| Jackson 2 | Apache-2.0 |
| SQLite JDBC | Apache-2.0 / BSD-2-Clause component notices |
| PostgreSQL JDBC | BSD-2-Clause |
| Microsoft SQL Server JDBC | MIT |
| Vue / Pinia / Vue Router / Vue I18n | MIT |
| Naive UI / Vue Query | MIT |
| iJob UI directives | MIT; original LICENSE included |
| Vite / Vitest / ESLint / Prettier | MIT; development tools |
| TypeScript / Playwright | Apache-2.0; development tools |

MySQL Connector/J and Oracle JDBC are not bundled. Deployment supplies the selected drivers separately in its environment directory and must review their own terms and notices.

For 1.0.0, the packaged inventory is reconciled in [dependencies-1.0.0.json](document/reference/dependencies-1.0.0.json): 106 runtime JARs including first-party modules, their hashes, embedded components, upstream POM license metadata and retained notice entries. This inventory is not a claim that every dependency is vulnerability-free.

The distribution keeps original JAR entries and also extracts available LICENSE/NOTICE/COPYING files into `licenses/java/`. Bundled frontend notices, the Noto font OFL, WinSW's original MIT license and [supplemental upstream notices](licenses/SOURCES.json) accompany the native and Docker packages. MyBatis contains shaded OGNL 3.4.3 and Javassist 3.30.2-GA; Netty includes JCTools 4.0.5. The Apache-2.0 option is used where Javassist offers it. Logback 1.5.34 retains its EPL-2.0/LGPL-2.1 notices; the EPL-2.0 option is used, with unmodified corresponding source available for [logback-core](https://repo.maven.apache.org/maven2/ch/qos/logback/logback-core/1.5.34/logback-core-1.5.34-sources.jar) and [logback-classic](https://repo.maven.apache.org/maven2/ch/qos/logback/logback-classic/1.5.34/logback-classic-1.5.34-sources.jar). Redis AuthX source headers additionally retain `Copyright 2024, Redis Ltd. and Contributors` under MIT.

Docker's LibreOffice/system packages retain `/usr/share/doc/*/copyright`, upstream license files and the installed package inventory. The base Java image and Office build versions are recorded with each delivery. External Oracle/MySQL drivers, database servers, Redis servers, test VM media and QEMU are not part of the product source or native application package. Public cache media is independent of product redistribution.


## Export libraries and font

- [Apache POI 6.0.0](https://poi.apache.org/download.html) and [Apache PDFBox 3.0.8](https://pdfbox.apache.org/download.html): Apache-2.0; dependency JAR META-INF notices remain intact. POI OOXML uses its bundled XMLBeans/OOXML and Apache Commons dependencies; the gate records exact resolved JARs.
- [Noto Sans SC 2.004](https://github.com/notofonts/noto-cjk/releases/tag/Sans2.004): SIL Open Font License 1.1. The official variable TTF is instantiated at wght=400 with fontTools 4.55.8; font copyright/name/license metadata is retained. Product resources contain `fonts/NotoSansSC-Regular.ttf`, `fonts/OFL.txt`, and `fonts/README.md`. Font embedding does not relicense documents under OFL.
- Oracle JDBC/orai18n 19.30.0.0 are environment-only test dependencies, not included in the application JAR. Microsoft JDBC 13.4.0.jre11 retains its MIT notices. Test server software is not distributed with iDict. Native installations obtain Java and LibreOffice separately; the Linux Docker image includes its recorded Java and Office runtime.
- Multi-object DOCX pagination uses an environment-owned [LibreOffice](https://www.libreoffice.org/about-us/licenses/) headless executable (locally verified 26.2.7.3). LibreOffice and its third-party components retain their original MPL/LGPL and component-specific licenses, LICENSE.html, license.txt and NOTICE files. Its binaries and fonts are not bundled in iDict source or JARs; the environment records the official distribution and checksum. Microsoft Word is used only for controlled local output verification, not unattended server generation. Microsoft YaHei remains an installed font, not a redistributed asset.

## Corresponding source materials

The 1.0.0 release includes matching unmodified Logback and Temurin/OpenJDK sources and Ubuntu source packages for the binaries installed in the Docker image. The source-material manifest records exact upstream versions, source URLs and SHA-256 hashes; Ubuntu source files are checked against their matching .dsc checksums. The image retains system copyright files and `/opt/idict/licenses/system-packages.txt`. The application source includes its Dockerfile and entrypoint. These components keep their upstream license terms; they are not relicensed under iDict's MIT license.
