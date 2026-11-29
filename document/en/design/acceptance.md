# Requirements and acceptance

[简体中文](../../zh-CN/design/acceptance.md) · [Design home](README.md)

Current 1.0.0 platform/source and deployment results are in [P6 consolidated acceptance](../development/p6.md). P1–P5 status paragraphs below retain their historical evidence boundaries; AC01–AC33 remain the acceptance contract.

P0 reviews design completeness and implementability. All AC cases were NOT_RUN at the P0 baseline; documentation checks do not change runtime status. P1 passes AC01 and the current subset of AC02/AC22/AC23/AC30; see the [P1 verification record](../development/README.md). Remaining runtime requirements follow their business milestones. See the [shared index](../../reference/p0-baseline.json).

See [P2 validation scope](../development/p2.md) for implementation and evidence. Initial/incremental merges, rollback, source deletion and bilingual views are verified; real Oracle/SQL Server runs and the remaining cross-milestone portions remain NOT_RUN.

See the [P3 record](../development/p3.md) for annotations, protected attachments, category rules, resource grants and permission-filtered search. 39 Java, 6 frontend unit and 6 Edge browser tests passed; final runtime evidence resides outside the source tree. Only executed P3 portions of AC06, AC10–AC17, AC23 and AC30–AC33 are covered; later sample/query/export behavior remains NOT_RUN.

See the [P4 record](../development/p4.md) for current samples, rules/mappings, platform and Redis storage, future scheduling, controlled queries and in-flight revocation. Test counts follow the isolated gate.json and browser reports. Only P4 portions of AC10–AC12, AC18–AC25, AC30, AC32 and AC33 are covered; P4 evidence excludes later P5 exports and the P6 real-database matrix.

See [P5 evidence](../development/p5.md) for AC26–AC29 exports, authorization, bilingual layout and sixteen supported-subset DDL pairs. The P6 platform/source full-path matrix remains NOT_RUN.

## Requirement coverage

| ID | Current requirement | Cases |
| --- | --- | --- |
| R01 | Detailed tables, views, triggers, functions and procedures from four vendors | AC03, AC04 |
| R02 | Manual comments, descriptions/images, frequency, business time and extensions | AC06, AC13 |
| R03 | Four-level categories and configurable rules | AC14 |
| R04 | Configurable samples, separate accounts on the same source, platform/Redis stores | AC18, AC19, AC20 |
| R05 | Manual/scheduled metadata and sample synchronization, now incremental only | AC05, AC06, AC07, AC08, AC09, AC21 |
| R06 | Roles, table/view grants and automatic database-scope inheritance | AC15, AC16 |
| R07 | Authorized, categorized Excel/Word/PDF exports | AC26, AC27 |
| R08 | Table/view SQL exports for four targets | AC28, AC29 |
| R09 | Authorized custom read-only queries on sample connections | AC24, AC25, AC33 |
| R10 | Global object/column/comment search | AC17 |
| R11 | Administrator/portal entries with extra export/query grants | AC30 |
| R12 | SQLite plus four server platform databases | AC02 |
| T01 | Java 21, Maven modules, com.ifielsc.idict and iJob layers | AC01 |
| T02 | Vue 3, Naive UI and iJob module organization | AC01, AC30 |
| T03 | Verify reused iDictionary behavior before adopting it | AC03, AC24, AC28 |
| T04 | iJob CRUD/docs/environment conventions and local MIT preparation | AC01, AC31 |
| S01 | Permanently single-instance | AC01, AC21 |
| S02 | Permanently read-only sources | AC33 |
| S03 | Current structures/samples only, differences in logs | AC06, AC19, AC32 |
| S04 | Delete the entire source and associations before re-adding; no full option | AC09, AC10, AC11, AC12 |
| S05 | Simple records without heartbeat, continuation or replay | AC20, AC21 |
| S06 | Server local time without UTC conversion | AC22 |
| S07 | Complete Chinese/English support | AC23, AC26 |

## Implementation cases

| Case | Input/action and expected result | Milestone |
| --- | --- | --- |
| AC01 | Acyclic nine modules; Java 21 build; CRUD DTOs, 201 and Location; frontend boundary/type/format checks | P1 |
| AC02 | Fresh install, CRUD, pagination, constraints, time, rollback and migrations on five platforms; record exact database/driver versions | P1/P6 |
| AC03 | Each source includes tables, views, compound indexes/constraints, triggers, functions and procedures with correct names, parameters, definitions/access states | P2 |
| AC04 | Distinguish schemas, quoted case, Chinese names, overloaded routines, compound order and unknown types | P2 |
| AC05 | First synchronization imports all current objects; repeated unchanged runs retain IDs without duplicate creation | P2 |
| AC06 | Add/alter/drop changes only related structures, preserves manual comments, invalidates samples and adds no history rows | P2/P3 |
| AC07 | Disconnects, timeouts, reduced grants and enumeration/detail failures cannot delete current objects or publish partial structures | P2 |
| AC08 | Distinguish accessible empty namespaces, narrowed scopes and invisible objects; delete only confirmed scope differences | P2 |
| AC09 | No full mode in UI/DTO/schedules/config; reject mode/full/clearBeforeSync; manual and scheduled calls share one incremental service | P1/P2 |
| AC10 | Source deletion removes connections, notes, categories, grants, samples, schedules and source runs; retain global users/roles and other sources; re-add with a fresh ID and no inheritance | P2/P3/P4 |
| AC11 | Reject deletion while runs/queries/exports are active and on absent confirmation or stale/changed previews | P2/P4 |
| AC12 | Report external Redis/file cleanup failure explicitly, revoke residual access and touch only this application's source resources | P4 |
| AC13 | Separate source comments, inheritance, empty overrides, images and business times; retain manual values on sync and correct Oracle empty-string behavior | P3 |
| AC14 | Reject fifth levels, cycles and cross-source moves; validate subtree depth, deterministic rules, manual precedence and preview/application agreement | P3 |
| AC15 | Database grants include new objects, cross-role denies prevail and missing RESOURCE_READ still blocks samples/queries/exports | P3 |
| AC16 | Revocation affects lists, details, attachments, samples, logs and downloads consistently; no cross-user cache reuse | P3/P5 |
| AC17 | Search object/field names and comments; avoid duplicates; filter permission before pages, totals and category counts | P3 |
| AC18 | Resolve inherited/separate accounts against the same source objects; never fall back to platform/another object | P4 |
| AC19 | Platform samples survive restart; Redis missing payload/failure is not zero-row success; replace current samples with precise types | P4 |
| AC20 | Exercise all success, partial failure, total failure and no-work samples; verify states, counts and stale sample labels | P4 |
| AC21 | Apply Cron edits, bound overlapping triggers, register only future runs at startup, fail interrupted records and retain no heartbeat | P4 |
| AC22 | Align server/JVM time while browser regions differ; preserve displayed digits/API semantics and handle duration measurement across clock changes | P1/P6 |
| AC23 | Match zh-CN/en keys/arguments, translate errors/tasks/delete warnings, preserve drafts and original business text | P1/P6 |
| AC24 | Reject multiple statements, modifying CTEs, SELECT INTO, locks, unsafe functions, cross-source links, alias/CTE bypasses and parse failures | P4 |
| AC25 | Authorized joins/parameters work; unauthorized objects fail; enforce timeout/row/byte limits, cancellation and accurate zero-row results | P4 |
| AC26 | Render-check bilingual xlsx/docx/pdf categories, uncategorized entries, fields, images, long tables and page layouts | P5 |
| AC27 | Reauthorize export creation/download; revoke old files after permission/source removal; dependencies and attachments cannot expand access | P5 |
| AC28 | Test 16 representative source-to-target table/view combinations; execute supported output and verify types, constraints and result semantics | P5 |
| AC29 | Report unsupported views and lossy mappings; do not mislabel original SQL as conversion; no default DROP or automatic execution | P5 |
| AC30 | Separate entry layouts; portal defaults to search/view, grant extra actions and reject forged management calls server-side | P3/P6 |
| AC31 | Inspect licenses, provenance, toolchain, templates and paired docs; no real secrets/runtime data in source | P6 |
| AC32 | Retain bounded difference logs with necessary changes/safe identifiers, not complete snapshots/secrets/sample rows; source deletion retains only minimal operation audits | P2/P4 |
| AC33 | Extraction, samples, queries and exports use read-only source access; no DDL/DML/comment write-back or migrations through source connections | P2/P4 |

## Matrices and completion

Test platform and source adapters separately, then cover 20 core platform-by-source combinations in P6. The 16 DDL combinations apply to the declared supported subset. Unsupported syntax is a rejection test, not a successful conversion. Record exact database/driver versions in the actual compatibility matrix.

P0 checks document existence, paired languages, links, decision IDs, requirement mappings and acyclic modules, alongside manual review against the latest simplifications. P1–P6 cases record environments, outcomes and evidence; distinguish not run, skipped, failed and passed.

Runtime evidence belongs outside source in the environment directory. This checklist defines acceptance without inventing fixtures or executed results.
