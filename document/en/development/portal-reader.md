# Reader data dictionary

[简体中文](../../zh-CN/development/portal-reader.md) · [Design home](../design/README.md)

The current local second-round contract dated 2026-12-07 is described in [Second product optimization](product-optimization-2.md): compatible type conversions with explicit notices supersede historical strict rejection of lossy conversions below. Previous acceptance does not verify this round of behavior.

On 2026-11-21 the user approved the reading-focused `/portal`: remove the match-location column from search results and add independent row numbers to sample and query results. The administrator maintenance workspace retains its existing layout.

## Finding objects

The combined header search supports current/all sources and tables/fields/all. Object search includes physical names and effective comments (shown as business names); field search includes field names, effective labels and remarks, using the existing override and comment-splitting rules. Multiple matching fields produce one object result. Authorization and matching precede totals and pagination.

Results use a table with row number, source, category, table name, business name and description. There is no match-location column. Opening a field search result highlights only matching text in field names, business labels and effective remarks, using soft yellow in light mode and a subdued warm background in dark mode. Rows retain normal backgrounds and hover behavior; headers remain blue. Matching is case-insensitive and literal, without interpreting regular expressions or HTML. Original text, wrapping, overflow tooltips, full-remark access and scrolling to the first matching field are preserved. Clearing or deleting the search input immediately removes marks while retaining the current object detail; Object searches do not mark fields. Description displays maintained documentation; searching comments is not full-text search of rich descriptions.

Result table-name buttons use a 20px text line height to preserve underscores and descenders inside the ellipsis container. Table rows remain 36px high, retaining blue navigation links, single-line ellipsis and long-name hover tooltips.

The source selector sits above the left directory, normally 264px wide and adjustable between 220–360px. Categories retain nesting and objects assigned directly at each level. Tables, views and materialized views share one list. Unclassified objects use virtual “Other”; when all objects are unclassified, the list is flat. Counts include only visible objects and do not reveal denied or hidden categories. Names determine ordering and objects load in batches.

2026-11-25: Selecting a category lists visible objects in that category and all descendants on the right. Permissions, hidden state and category scope are applied before totals and pagination. Expanding the left directory still loads direct objects only, avoiding duplicates under ancestors. `/api/catalog/portal/search` accepts `includeDescendants=true` for category results; its default is false for directory branch loading. Other still contains only unclassified objects.

## Reading

The detail area has only Basic information and Sample data tabs. Three summary rows show primary key/unique indexes, update time/frequency and description, with vertical dividers after labels. Update time means `businessUpdatedAt`, not the metadata structure-change timestamp; missing values stay blank. Unique indexes show non-primary key fields only, with ASCII commas within groups and semicolons between groups. Names, directions, included columns and expressions that cannot be mapped to fields are omitted. Disclosure still requires the existing `DDL_EXPORT` permission.

Description is truncated to one line and opens a dialog for full text and attachments. Fields use fixed columns: row number, field name, business name, data type (including length/precision), nullable and remarks. There is no column-settings toolbar, field-count strip or metadata-update footer.

The Basic information field-name column wraps long names, including uninterrupted identifiers, and rows grow with their content. This column has no hover tooltip. Other columns retain single-line ellipsis and their existing overflow tooltips; the full-remark action is unchanged.

Samples show stored rows directly with an independent first row-number column. Collection timestamps, saved-sample explanatory text and row/column-count footers are omitted. The refresh action beside the tabs reloads stored samples only. The tab requires sample permission. Missing rules, uncollected samples and empty results show a centered “No sample data” message in 13px secondary text; known column headers remain. Read failures show a short retryable message rather than administrator collection instructions. Loading does not show the empty state, and revocation still clears old content.

Administrator index/constraint detail, relationships/dependencies, definitions, routine parameters and maintenance tabs are omitted. Read APIs still redact definitions according to permission. Materialized views support metadata reading only; sample, query and export retain the existing TABLE/VIEW boundary.

## Query and export

Query and export actions sit beside the object title and require `QUERY_EXECUTE`, `DOCUMENT_EXPORT` or `DDL_EXPORT` respectively. Query opens a 1000px drawer with a source-dialect-escaped SELECT draft without a terminal semicolon. Execution requires an explicit action; read-only validation, parameters, cancellation and limits remain. Only one Read-only SQL label is shown. Results start with an independent row-number column. Custom queries without reliable metadata mapping do not inherit unrelated labels from the current table.

Export opens a 520px drawer, defaulting to the current object from object details or the current source elsewhere. It offers XLSX/DOCX/PDF/DDL and file language, allows one source per export and has no sample option; see the [P5 single-source contract](p5.md). Object selection and export history both expand to 820px, capped at the viewport width, with 8px above the tabs. When the selection workspace is at least 720px wide and 460px high, a 220px left column holds source, scope, format and language, while the right picker uses the remaining width and height with search above and pagination below. Narrow or short windows stack the layout and initially collapse settings, which can be expanded for editing; resizing retains drafts and cross-page selections. Current-table context includes source, object name and effective business name; format and language sit side by side outside selected-object scope. Close/generate actions stay in the drawer footer, including Close in history; contents and tables support vertical/horizontal scrolling. The picker removes schema/type and the redundant source column and puts the business name immediately after the object name; history removes language. Preview and submission remain server-authorized; the reader has no include-hidden option. Export does not write to source databases.

Query and export drafts use the shared leave guard. Language/theme changes do not remount business components. Below 900px the directory becomes a drawer and search occupies a second header row; grids scroll horizontally within their own area. Both languages and themes use shared components and tokens.

## Interfaces and validation

New read endpoints are `/api/catalog/portal/sources`, `/search`, `/sources/{id}/categories` and `/objects/{id}`. Services reuse authorization, effective comments and structure redaction. Hidden objects stay absent even when an administrator opens the reader. Administrator APIs and routes retain their existing purpose.

Integration tests cover object/field comment search, overrides, cross-source search, hidden/denied filtering, pagination totals, direct category objects and Other. Frontend tests cover category counts, dialect identifier escaping and effective field matching. Actual platform and browser validation results are recorded in this iteration's external runtime reports; structural checks do not imply live source-connection testing.

## Reading refinements — 2026-11-22

Search scope/target are approximately 120px/76px, wider for English when needed; the combined search is capped near 720px with space after the brand. The search button is 32px wide with a 16px icon. The category-heading row is removed and Collapse sits beside the source label. When collapsed, an icon-only menu button shares the source breadcrumb/search heading row. Reopening preserves directory state. The directory uses an approximately 5px rounded pale-blue scrollbar. The management entry uses a theme-blue gear; the administrator dictionary entry retains its open-book icon. Reader Back to list text and arrow are both 12px.

Breadcrumbs show the source and real category path, without virtual Other or schema. Missing labels/descriptions/metadata stay blank. Navigation, search, fields, sample headers and export selection use effective comments; an intentionally empty override stays empty instead of falling back to source text. Export selection now uses the same manual-first resolution as document generation.

Overflow cells use read-only tooltips that close on pointer exit or blur, without click-copy or pinning, while preserving normal selection and keyboard reading. Long descriptions use the explicit full-text action.

The engineering gate runs the actual TypeScript default-SQL generator for ordinary and quote-containing identifiers in all four dialects, then passes those drafts to the real Java read-only planner. The shared administrator/reader interactive-query entry removes one final ASCII semicolon outside quotes and following whitespace while retaining editor text. Repeated separators, multiple statements, writes and unauthorized objects/fields remain rejected; sample-rule and internal DDL planner paths are unchanged. Semicolons within literals are not removed and retain the planner's existing restrictions; such values can use bound parameters. Regression checks cover terminator/quote boundaries, primary-key exclusion, composite unique indexes, comment override/clear/inherit and export search consistency. Execution results belong to the external runtime acceptance report.

Before parsing, MySQL backtick and SQL Server bracket identifier tokens are normalized to parser-compatible quoting, including doubled closing delimiters. String literals are excluded from that conversion, and the same AST allowlist and metadata resolution still apply. Doubled single quotes in string literals are decoded once before parameter binding to preserve value semantics.

The administrator workspace retains iJob's soft blue/violet gradient. The reader returns to a solid surface, white in light mode and dark in dark mode, clearly separated from table headers. Query drawers and sample tables share header colors, including fixed columns and drawer themes. Object lists use a fixed row-number column and proportional content columns, with an 800px minimum readable width. Ordinary desktop layouts avoid unnecessary horizontal scrolling; narrow screens retain scrolling inside the table and truncated text remains readable on hover.

Export removes the standalone DDL heading and places help beside DDL mode. Parentheses contain the selected single source type, such as MYSQL; unresolved types show only the reconstruction label. DDL directly downloads SQL. Preflight shows generated/skipped/warning counts and expandable reasons; no supported objects disables generation. History distinguishes complete success, warnings, partial generation and failure, with inspectable diagnostics. See [P5](p5.md) for details and limits.


## Category editing and preview — 2026-11-22

Long reader field remarks retain dismiss-on-exit tooltips and gain an overflow-only ellipsis action opening full text with the field name and label in its title. Text preserves line breaks and supports selection/copying. Effective remarks retain manual override and intentional-empty precedence. Administrator and reader samples omit the row-limit banner while collection limits remain enforced.

## Query result density — 2026-11-22

Administrator and reader query results omit both result-size-limit (BYTES) and row-limit (ROWS) banners. Backend size and row limits and returned truncation metadata remain enforced; cell-truncation markers and errors retain their existing behavior. Query tables share the compact administration sample density: 30px standard data rows and an approximately 40px two-line header, retaining row numbers, field names, labels or types, NULL tags and overflow tooltips. Long or multiline values use single-line ellipsis; result row counts and elapsed time remain in the toolbar.

Query annotations follow field origins resolved by the SQL planner instead of comparing SQL text with a page template. Qualified or unqualified names, dialect quoting, table/column aliases, filters and sorting share the same origin resolution. Star expansion, unambiguous joins, CTEs and derived tables preserve origins. Set results retain an annotation only when every branch at that position refers to the same source field; computed, aggregate and mixed-origin columns do not guess annotations. Existing SQL support, permissions, hidden objects, denied/masked fields and read-only restrictions remain unchanged.

After execution the backend rechecks permissions and structure, then returns an optional fieldLabel by result-column position using the dictionary's effective field label: manual overrides and intentional empty values take precedence, otherwise source-comment parsing applies. A result/plan column-count mismatch receives no annotations; output aliases are never matched to similarly named fields. The frontend renders each returned annotation without the current page's name map. Results with no nonempty labels use a 30px single-line header; annotated results use a 40px two-line header, while unmatched columns show only their titles without Text/Decimal fallback subtitles. Sample headers are unaffected.
