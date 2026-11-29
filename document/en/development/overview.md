# Management overview

[简体中文](../../zh-CN/development/overview.md) · [Development home](README.md) · [Design home](../design/README.md)

## Layout and navigation

The overview retains the administration shell and presents four metrics, four guidance steps, then recent collections and items needing attention. Metrics cover data sources, tables/views, fields and objects with samples. User and role management remain in the sidebar and access guidance. Header actions open the reader portal or the existing source form; they never submit a form or test a connection automatically.

Connect, collect, curate and grant access are guidance, not a completion indicator. Rules, classification and execution records first select a source and open the existing tab; a single eligible source opens directly. Theme/language changes preserve the selection. Source creation uses a one-time create=1 route parameter removed after entry so refresh does not reopen the form.

Recent collections contain at most three completed metadata or sample tasks, ordered by finish time and ID descending. Times use server local time with the complete date in a tooltip. Source names open their execution records. Uncategorized objects are optional maintenance suggestions. Failures/partial success and running collections are shown separately. Only the latest task per source and task type contributes attention; later success resolves previous failures, and a running retry is shown as in progress.

The single-instance, server-time and version footer is removed. Page headings use 24px, section headings 15px, body text 13px, metric values 28px and buttons 32px; sections have 16px gaps. Desktop layout is compact without internal vertical card scrolling. Narrow windows and browser zoom allow natural wrapping and page scrolling, never clipping content with hidden overflow. Both languages and themes reuse shared tokens, tables and drawers.

## Read-only summary contract

The getting-started card adds modest vertical padding when a desktop viewport has spare height, increasing its height by roughly 8–24px. Shorter windows reduce the increase; the compact 620px-high viewport adds none. Typography, steps, metrics and all three recent records remain unchanged, avoiding scrolling solely to enlarge the guide.

2026-11-26 refinement: recent collections use the same refresh-cw icon as reader samples. Desktop viewports no taller than 700px reduce outer spacing, card padding and row spacing while retaining 13px body text, 24px headings and all three records. Independent previews verified both languages/themes without vertical scrolling at 1280×640 and 1366×620. Widths at or below 1100px and shorter heights still permit natural scrolling. The user's current Edge viewport/zoom was not directly measured; these checks do not establish verification of that current window.

GET /api/admin/overview requires enabled system administrator membership at both API and service boundaries, consistent with the existing management workspace. Ordinary readers cannot obtain installation-wide statistics, source names or tasks. No database migration, source connection, collection action or sample-value reading is introduced.

- sourceCount: current sources, including uncollected and disabled sources; not a live connectivity health count.
- tableCount/viewCount: current tables and views, including materialized views; excludes functions, sequences and other structures.
- fieldCount: fields of these current tables and views.
- sampledObjectCount: current valid, nonempty collection records with matching structure/rule fingerprints and no latest collection error. Platform payloads must be non-null; Redis checks only exact installation-owned reference keys for presence, without fetching sample values. Existing payload validation still occurs when samples are opened; this count is not an integrity check.
- sampleEligibleCount: tables and ordinary views supported by sample collection; materialized views are currently excluded. Successful zero-row collections are shown as successful tasks but are not objects with samples.
- uncategorizedCount/sources[].uncategorizedCount: current tables/views without assigned categories; sources contain string id, name and uncategorizedCount.
- recentTasks: at most three tasks with string id/sourceId, sourceName, taskType, status and finishedAt.
- attentionTasks: latest failed, partially successful or running task for each source/type, with the same task fields. The UI groups by status and deduplicates sources; different task types may yield both failure and running notices for one source.

Redis presence checks run outside the platform transaction; unavailable entries do not contribute coverage. Management permission is rechecked before returning. Statistics use platform summaries, never source row counts. Loading uses skeletons/dashes; empty state shows actual zeroes and connection guidance. Errors retain a retry action and are not misrepresented as zero. Refresh does not trigger collection.

## Verification

Isolated tests cover empty state, object/field definitions, invalid/empty/missing samples, recent-task bounds, resolved failures, authorization and read-only behavior. Evidence is stored in this task's runtime. Browser acceptance includes desktop viewport fit, both languages/themes, source-selection preservation and existing destination navigation. Only executed environments may be reported as passing; this does not establish real execution on every platform database.
