# Dictionary, samples and export refinement

> Sample expiry and retired fields are superseded by [Permanent samples and structure definitions](permanent-samples-and-definitions.md).

> Connection, mapping and field behavior is superseded by the 2026-11-18 [reading-account and visibility contract](read-accounts-and-visibility.md). Old-mode descriptions below record historical implementation and validation, not current configuration.

[简体中文](../../zh-CN/development/ui-refinement.md) · [Design index](../design/README.md) · [UI consistency](ui-consistency.md)

2026-11-16 implementation follows the four approved previews. Source changes and verification are recorded separately; actual evidence belongs to workspace runtime/ui-refinement-20261116/.

## Interface and maintenance

- The directory starts with search. Object rows are approximately 34px, with names and remarks on one line and complete tooltips. A three-line icon toggles it. All back controls use a left arrow and blue text.
- Structure content follows its heading without extra bands; normal browsing has no export checkboxes. Object names and remarks share a line. Fields omit the toolbar and additional-column toggle while retaining cell editing, field details, conflict resolution and a save bar when changed.
- Notes group business information, description, source/display settings and image attachments; category editing is initially collapsed. Draft, authorization and attachment ownership semantics remain.
- Samples use a compact status/time line and typed table. Refresh reads the current cache; collection is a task. Mapping is editable only for independent connections, combining MySQL database/Schema. Saving/deleting explains sample invalidation.
- More actions orders structure, rule management, schedule management, sync history, controlled query, sample collection and export, filtered by permission. Rules group business categories, comment parsing and sample collection. Their page hides the directory and restores object context on return.
- Sample rules use a list and a right-side editing drawer. Columns, ordering, filters, protection and SQL parameters use form controls; validity supports seconds/minutes/hours/days. Match preview never collects samples.
- Structure details show synchronized definitions, constraints, indexes, parameters, dependencies and properties. Following the 2026-11-19 confirmation, all objects default to Original definition and reset to it when switching objects; see [Catalog actions and structure display](catalog-actions.md).

## Export

See [P5](p5.md) and [API](api.md) for scope and authorization. Selection appears only on Export and persists across pages. The new UI uses ZIP parts grouped by source, with a root manifest.json listing files, counts and statuses. Paths use platform IDs rather than user names. DDL compiles dependencies within the complete selected source before splitting in compiler order; reports retain unsupported semantics and iDict never executes SQL. All parts belong to one authorized, invalidatable job; failures never return apparently complete partial files.

## Demonstration and verification boundaries

Same-database MySQL DDL preserves the four explicit TINYTEXT/TEXT/MEDIUMTEXT/LONGTEXT types instead of rejecting them under VARCHAR length limits. Cross-database large-text conversion still uses the compatibility report; this iteration does not broaden the complete database type-conversion matrix.

This iteration explicitly targets the existing local iDict SQLite preview and provisions a separate MySQL demo instance, commerce structure database, commerce_sample sample database and dedicated read-only account after resource registration. Fixtures include orders, customers and a summary view, Chinese/English, nulls, long text and field protection. Normal incremental sync, independent mappings and sample collection prepare them without writing to the user's idictionary source. Runtime source access remains read-only; initialization SQL is environment provisioning.

Checks cover permission filtering, cross-page selection, complete over-200-object packaging, cross-source DDL, revocation/invalidation, bilingual keys, builds and browser/demo flows. Actual counts and screenshots are reported by the runtime evidence, not as completion of the P6 five-platform/four-source matrix.

Local results on 2026-11-16: engineering checks passed 93 Java and 16 frontend tests; 8 environment-matrix tests were not run. Two browser flows passed for layout, mapping, rule navigation, both languages, dark theme, narrow screens and export selection across filters. All three live demo objects have ready samples, with customer phones redacted. Excel packaging succeeded for 35 tables/views across four sources, selected objects with samples produced Word, and the demo source with samples produced PDF. MySQL DDL emitted two tables; omitted indexes and the unsupported summary view are reported as partial success, not complete DDL compatibility. The original user source's records in 23 related platform tables match the pre-change backup. Evidence is under runtime/ui-refinement-20261116/runs/check-005, browser-final and final.

## Compact layout and scrolling consistency (2026-11-17)

- CUI01: The directory scrolls independently. The right workspace uses available viewport height. Fields, samples, query results, rules, export selection and history own their table scrolling without an extra ancestor scrollbar. Field editing omits the source-reference row and reserves save-bar height. Samples and query results add a fixed-width row number and right-align amounts.
- CUI02: Field details use labels on the left and content on the right. Business information and categories use centered dialogs; long descriptions and sample rules use full-height right drawers. Forms have approximately 10px spacing and shared headers, bodies and footers. Overlays lock background scrolling, preserve draft confirmation and restore focus. Editing errors appear inside the active overlay.
- CUI03: Rules use left navigation for categories, category rules, comment parsing and sample collection. Titles, hover help and actions share a row. Edit links are blue, deletion links red and action columns fixed on the right. Category/sample matching and parsing previews use dialogs. Parsing still requires preview before save; sample preview never collects data. Configuration uses the same two-column forms and footer. Schedules edit in dialogs; difference drawers are approximately 680px wide.
- CUI04: Controlled queries use vertically split editor/results with pointer and keyboard resizing; parameters start collapsed. Run, clear, row limit and timeout share a toolbar. Export separates creation and history tabs, retaining selections across pagination and tab changes, with selection counts and generation at the bottom. Scope, authorization and generated-file semantics remain unchanged. Narrow export screens use one content scroller so settings, object rows and generation remain reachable.
- CUI05: Browser regressions cover long fields/samples, single scroll ownership, short/narrow viewports, drawer sizes, draft cancellation, previews, real read-only queries and retained export selections. Long-list fixtures expand intercepted demo read responses only; they never write to source databases or platform metadata. Evidence belongs to runtime/compact-ui-20261117/; only completed reports constitute passing verification. Small datasets retain natural whitespace rather than stretching row heights.

Local verification on 2026-11-17: 93 Java tests, 16 frontend tests and five browser flows against the packaged application passed; eight environment-matrix tests were not run. Regressions cover 80 fields, 120 sample rows, the field save bar, 1366×768 and 390×844 viewports, both languages/themes, draft continuation/discard, dialogs/drawer previews, a real demo SELECT, retained export selections and ZIP download. The original user source matches this iteration’s backup across 23 related platform tables; all three demo samples remain ready. Evidence is under runtime/compact-ui-20261117/runs/check-002, final-build, browser-packaged and final.


## Forms, rule guidance and export layout (FUI01–FUI07)

The user approved this round on 2026-11-17. Most editing drawers use 640px; business descriptions and SQL sample rules use 720px. Read-only column details keep labels on the left, while editing forms place labels above controls. Descriptions start at ten lines and source comments remain visible. Successful saves, cancellation and detail closure end the corresponding editing state; unsaved changes retain draft protection.

Common and advanced configuration are separated. Rule priority defaults to 10 (lower first, ties by ID); category ordering defaults to 0. Sample defaults are FIRST, 20 rows and one day. Conditions support visual all / any / not groups and existing JSON. Bilingual help for rules, categories, sample connections/mappings and schedules includes orders/customers examples without saving or collecting. Column references supply suggestions only; REDACT replaces the entire value with ***; DENY prevents reading. Rule preview does not collect samples, and sample rule changes invalidate source samples.

Category preview adds previousCategoryId alongside planned categoryId in the same preview transaction and revision. The UI shows current/planned categories, manual preservation and unmatched results without per-object requests. Apply behavior and permissions are unchanged.

Selected-object exports use a settings sidebar and object table in wide workspaces. Compact and short workspaces collapse settings; short windows and phones use one content scroller. Scope, format, authorization and cross-page selection remain. Options must not squeeze the table into one row. Targets: at least six rows at a 1366×768 100% viewport and ten at 1920×1080; zoomed and short viewports must keep rows, pagination and submission reachable.

Schedules are direct settings pages for metadata sync and sample collection. Existing task types, IDs, revisions and the two-per-source limit remain. Daily, weekly, hourly and custom six-field Cron modes are provided; new schedules remain disabled. Preview shows the next five server-local times and is cleared when Cron changes. No replay or automatic sequencing is introduced. In short viewports the whole settings page scrolls, preventing fixed headings and actions from squeezing execution times.

| ID | Acceptance requirement |
| --- | --- |
| FUI01 | Successful field saves end editing; failures retain drafts; cancellation and detail transitions leave no stale editors |
| FUI02 | Top labels, consistent widths, groups and fixed actions work in both languages and themes |
| FUI03 | Descriptions have at least eight rows and source comments remain visible |
| FUI04 | Bilingual help explains rules, defaults, preview/apply, invalidation, collection and mappings with orders/customers examples |
| FUI05 | Common/advanced separation preserves non-default settings and visual group contracts |
| FUI06 | Window and zoom tests inspect actual visible rows, last rows, pagination and buttons; selections survive paging and tabs |
| FUI07 | Both schedule types create/update separately, preview and saving remain distinct, draft protection and future times work |

Verification results are recorded in this round’s runtime reports. Unexecuted environment matrices are not marked as passed.

Completed verification on 2026-11-17: 93 Java tests, 16 frontend tests and 11 browser flows against the packaged application passed; eight environment-matrix tests were not run. At 100%, viewports of 1366×768, 1920×1080, 1024×768, 1280×600 and 390×844 showed 6, 14, 7, 4 and 7 complete export rows respectively; last rows, pagination, submission and cross-page selections were checked. Native 125% / 150% browser zoom in a 1366×768 window covered exports, schedule previews and editing drawers, alongside both languages/themes and phone help examples. Configuration writes used intercepted browser requests without changing actual rules or enabling schedules; real read-only queries and ZIP download passed. Both the original and demo sources match this round’s backup across 23 related platform tables each, and three demo samples remain ready. The local preview is updated, with packaged static resources matching the frontend build. Evidence is under runtime/ui-forms-20261117/runs/gate-001, final-build, browser-final and final.


## Compact layout follow-up and same-name sample defaults (DUI01–DUI08)

User-approved follow-up on 2026-11-17: DUI01 removes sample footer statistics; DUI02 shortens the priority heading and adds help; DUI03 uses line tabs, help beside the main heading, inline schedule switches and compact execution rows; DUI04 defaults the query editor area to 170px, compacts parameters and moves statistics into the toolbar without a repeated results title/footer; DUI05 right-aligns submission for every export scope; DUI06 uses small rule toolbar actions; DUI07 uses 600px standard and 680px long-description/SQL drawers, inline boolean labels and two source-switch rows; DUI08 adds same-name independent targets, a source-wide optional target schema and per-object overrides that can be reset to defaults.

Same-name resolution calculates explicit addresses without searching similar names. MySQL defaults commerce.orders to commerce_sample.orders; save an override only if its target is demo_orders. Other engines use a configured target schema or retain source schemas. Existing custom mappings remain. Defaults create no per-object records and apply to newly synchronized objects. Collection, SQL queries and previews share resolution, retaining column authorization, compatibility and read-only checks. Configuration changes invalidate source samples; object override/reset invalidates only that object. No source writes occur.

Targets: at least six complete ordinary result rows at 1366×768 / 100% with parameters collapsed and twelve at 1920×1080. Cover narrow/phone layouts, both languages/themes, native 125%/150% zoom, schedule drafts, every export scope, default/override/reset mappings and protected data. Actual verification is recorded under runtime/ui-density-20261117/runs/.

Completed verification on 2026-11-18: 96 Java tests, 16 frontend tests and 14 browser flows against the packaged application passed; eight environment-matrix tests were not run. At 100%, queries show seven complete rows at 1366×768 and sixteen at 1920×1080. Expanding parameters adds the required space; compact parameter controls and rule toolbar buttons are 28px high. Additional coverage includes 1024×768, 1280×600, 390×844 and native 125% / 150% zoom in a 1366×768 browser window, checking last result rows, schedule previews, drawer footers, two inline source-switch rows and right-aligned submission for every export scope. Both languages and themes passed.

The SQLite V7→V8 upgrade test preserves existing configuration, object overrides and revisions. Same-name targets, shared schemas, overrides and reset across four source dialects are covered by contract tests, not a complete real-source matrix. Browser configuration writes and language preferences use intercepted requests; real read-only queries and ZIP downloads passed. Both the original and demo sources match the backup across 23 related platform tables each, and three demo samples remain ready. The preview is refreshed and packaged static resources match the frontend build. Evidence is under runtime/ui-density-20261117/runs/gate-004, final-build, browser-complete, browser-verified and final.

Follow-up on 2026-11-18: TLS and enabled switches share one row in data source create/edit forms, with left-aligned labels and vertically centered controls. Long labels may wrap on narrow screens while both switches remain on the same row.


## Six interface refinements on 2026-11-29

- Operation audit removes the heading refresh button. Two filter rows contain time, action group and result group, then operator login name, object or source name, Search and Reset. Repeating Search reloads records. The source-ID input is hidden; exact API filters remain supported.
- Actions group into sign-in/security, accounts/permissions, data sources, metadata/samples, queries/exports and other. Results group into success, needs attention, failed/incomplete and other. Filtering precedes count and pagination. Unknown codes belong to other; simultaneous exact and group filters intersect. Object search matches stored target or source names without inventing historical names.
- The list puts the source beneath its object and omits duplicate source targets. Historical IDs display reliable action-derived types such as “User 1” or “Data source 8”; unknown types use “Object 8”. Original snapshot fields may still be null. Details show main fields, with identifiers and technical information collapsed by default; the read-only hint and empty footer are removed. Short records fit compactly; long summaries, expanded technical information and narrow screens may scroll as necessary.
- The management directory uses native complete-text hints like the reader. Every object type loads 30 items per request and appends deduplicated results through Load more, preserving selection and scroll. Source, keyword, category, permission and count changes isolate caches; invalidation rereads loaded pages. Errors can be retried without fetching the whole source.
- Category options total direct and descendant counts. Management parent-category searches explicitly send includeDescendants=true; the API default still means direct membership. Directory, kind counts and main list share permission and keyword filtering, support up to four levels and keep unclassified objects separate. Assignments are unchanged.
- Redundant save/preview/apply and sample-preview-only hints are removed from the classification rules, sample rules and sample preview. Their business constraints remain.
- Word/PDF headers add the light P2.1 mark at 18pt on the first page and 12pt on inner pages, with a 4pt wordmark gap. Both use the same bundled transparent image rendered offline from the existing SVG, with no runtime browser or network dependency. A4 body areas, page numbers and actual Word contents pagination remain.

Implementation and isolated regression evidence are registered in runtime/ui-refinement-20261129. Its acceptance.json records the actual outcome; implementation notes do not prove every platform at runtime. P6 has not started.


Actual verification: the final backend matches all 177 packaged runtime entries from the full gate byte for byte; 249 Java tests passed and 14 external-environment cases were skipped. After sharing subtree parameters with the main list, frontend types, targeted lint, 39 unit tests and the final build passed again. Real Edge checks passed: 26 main checks, 5 category/rule follow-ups and 2 existing-preview checks. Campus synthetic Word/PDF documents were generated and every page inspected; Word contents correctly point to page 3. The local preview is updated. A fresh stopped-process backup and restart comparison preserved all 32 platform tables and the full schema, with no expired-export cleanup; configuration, keys, drivers and the sample namespace remain. Subsequent read-only UI inspection created normal login audit only and did not edit business data. P6 remains unstarted.


## Compact sizing and session lifetime on 2026-11-29

This section supersedes the earlier audit dimensions. Two left-aligned filter rows use 350px for time, 190/180px for action/result and 220/260px for operator/object search, without stretching across the card; mobile controls wrap to available width. Like the data-source list, the audit table has natural height and the page owns vertical scrolling, with pagination retained. Audit details use a 480px drawer with one field per row and labels beside values. Long content wraps and technical details remain collapsed initially.

The reader export picker and export history drawers both use 820px; ordinary settings remain 520px. Workspaces at least 720px wide and 460px high retain the existing 220px left settings column and right picker. Narrow/short layouts stack responsively while preserving drafts and selection. Full object and business names remain available through text hints.

The default login idle timeout changes from 30 minutes to 1 day (24 hours) through the existing server.servlet.session.timeout setting, without a new business configuration. Servlet sessions retain logout, authentication-version revocation and application-restart behavior. Verification and preview update are recorded in runtime/compact-session-20261129; P6 remains unstarted.

Completed verification: 23 targeted Java tests passed, including a real HTTP container confirming 86400 seconds of idle timeout for a new login session and a 401 response after logout. Frontend type, lint, format, 39 unit tests and build checks passed. The isolated browser's 21 checks cover both languages/themes, 1366×768, 1280×640, 390×844, page scrolling, inline detail labels/values, cross-page selection and history switching; three additional checks passed against the updated existing preview. Only application.yml changed among packaged backend entries; production classes and dependencies are unchanged. The fresh backup matches all 32 platform tables, the complete schema, configuration, secrets, drivers and sample namespace after restart, with no expired-export cleanup. Subsequent browser checks produced two normal login audits while preserving business data. P6 remains unstarted.
