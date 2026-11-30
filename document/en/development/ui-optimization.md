# Field annotations and remark parsing

[简体中文](../../zh-CN/development/ui-optimization.md) · [Developer guide](README.md)

## Field annotation contract

Raw source comments remain complete. Physical names, types and structure are immutable. Field Note adds fieldLabel, fieldRemark, sourceComment, parseStatus and sourceFieldLabel/sourceFieldRemark for restoring inheritance; object-level comments and rich descriptions/images retain their meaning.

OVERRIDE accepts two non-null strings fieldLabel/fieldRemark; either or both may be empty. Do not simultaneously supply legacy commentOverride. Their combined length is at most 4000. Each field retains one INHERIT/OVERRIDE mode; editing one value preserves the other. INHERIT clears both overrides and derives values from the current source policy. Revisions retain optimistic-concurrency checks.

Legacy commentOverride requests remain supported: parse field text using the policy at save time and store the pair separately, retaining the original manual text. Compatibility response effectiveComment/commentOverride may present a combined value; new clients use the pair as authoritative. Existing object-level requests retain their semantics.

## Parsing policy

Source-level type/rule configuration follows the iDictionary design and requires DATASOURCE_MANAGE. Missing configuration defaults to NONE with an empty rule, preserving the full text as the label. Current help uses the [campus public resources example](campus-public-resources.md), with SPLIT and Chinese/ASCII commas (，|,) for room types. Missing configuration never discards existing content; historical currency acceptance records retain their original evidence scope.

SPLIT lists literal separators with a pipe. Select the earliest match and split once, preserving internal punctuation/newlines in the remainder. Configuration order breaks ties at the same position.

BRACKET lists pairs with an ASCII comma, for example (),（）,[]. Only one complete, non-nested pair with no trailing nonblank text is parsed. The prefix becomes the label and the interior becomes the remark. Complex/unbalanced input returns AMBIGUOUS with the whole text as label and an empty remark. Other statuses are UNMATCHED, EMPTY and UNSPLIT for NONE. Trim boundaries, never translate user content.

Preview does not save. Updates check policy revision, freeze legacy manual pairs and increase source content revision to invalidate exports. Current metadata is not reset and explicit manual pairs do not change. Whole-source deletion removes the policy.

## Additional endpoints

| Method and path | Behavior |
| --- | --- |
| GET /api/sources/{id}/comment-policy | Return parseType, rule and revision |
| PUT /api/sources/{id}/comment-policy | Save policy; first save uses null revision |
| POST /api/sources/{id}/comment-policy/preview | Accept parseType/rule/comment and return the pair/status |

All require authentication and source DATASOURCE_MANAGE; writes retain CSRF. Existing field-note endpoint paths remain unchanged.

## Pages and interaction

Admin fields show physical name, Chinese field name, raw type, nullability and remark. The reader entry exposes authorized information only. Click either maintained cell or use Enter/F2 to edit; Escape restores the cell. A footer counts pending saves. Rows submit individually: successes clear their drafts, failures retain theirs, and conflicts require either loading the new value or keeping the draft before another explicit save. Restoring inheritance uses current parsing; descriptions and custom extension data remain intact.

Language and theme controls occur only in the outer header. Identity management uses read-only details and compact edit drawers, with a wider grant drawer. Preference changes preserve input focus and drafts; ordinary navigation protects unsaved work. Revocation clears restricted data and stops remaining saves.

Workspaces group into Dictionary, Collection and schedules, and Configuration and rules. Overview counts provide navigation; source and schema disambiguate identical names. Query parameters use ordered type/value rows. Simple rules use forms while advanced JSON remains available for complex conditions. Cron preview is separate from save. Query feedback distinguishes running, cancelled, empty and populated results. Group tabs support arrow keys, Home/End and Enter/Space.

Search restricts authorized candidates in SQL, filters by effective paired values in the application, then counts and pages. Category counts share this result. Keyword search currently checks the candidate collection in application memory; large-data capacity benchmarks have not run. Empty manual overrides cannot match stale raw text, and split boundaries cannot produce false contiguous matches.

Excel/Word/PDF share five field columns (the ordinal column was subsequently removed in the approved export design; see [P5 file layouts](p5.md)). Chinese content and wrapping remain; PDF repeats table headers, and Excel attachment images stay together when printed. Export feedback distinguishes success, partial success, failure and invalidation. Selecting again uses the current selection and authorization rather than replaying an obsolete request. Annotation or policy changes invalidate older files. DDL continues to generate independent files without source writes.

## Environment and upgrade boundary

The original P5 preview is not upgraded, and iJob/iDictionary accounts/services are not reused. This preview binds to local port 18656; process.json records the process and build hash. Retain the source baseline and platform backup before upgrading. Rollback restores the matching previous build, database and runtime files together, never just an old JAR. Migrations do not touch source databases.

Only SQLite ran as a real platform in this round; four other migration dialects received structural checks only. Real source collection/query, Redis, the 16 DDL target executions and full P6 deployment acceptance remain NOT_RUN. ; no remote or publication is configured.
