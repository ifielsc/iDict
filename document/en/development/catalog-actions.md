# Catalog actions and structure display

[简体中文](../../zh-CN/development/catalog-actions.md) · [Design home](../design/README.md)

Six changes approved on 2026-11-19:

- Toolbar order is Refresh, Synchronize, Collect samples, More actions. Narrow windows wrap in the same order. Sample collection no longer appears in More actions. The catalog source DTO includes enabled state; disabled sources disable both collection buttons with a hover explanation. Server state and permission checks remain mandatory.
- Structure details default to Original definition for every object type and reset to this tab when switching objects. Original definition has no copy button. Origin information and manually selectable SQL remain.
- Object directory tooltips cannot receive pointer interaction or text selection. Leaving an object, clicking, scrolling, switching sources or collapsing the directory hides them immediately. Keyboard focus can still reveal a tooltip.
- Category rule preview Close and Apply buttons align right with a 12px gap and can wrap on narrow windows.
- Synchronization and sample submission feedback uses top messages. Errors dismiss after approximately four seconds and can also be closed manually without consuming layout space. Source changes, permission revocation and page disposal clear this page's feedback. Late responses cannot change the new source's tab, feedback or pending state. Execution failures remain in task history; loading and form errors remain near their content.
- Constraint and index columns appear one per line without display ordinals, preserving database order. Foreign keys show local column → referenced column per line. Index direction, expression and included-column markers remain. For example, a composite index displays `customer_id ASC` and `created_at DESC` on separate lines. Parameters remain one per table row.

Acceptance covers disabled buttons, automatic error dismissal, message cleanup, delayed old requests, composite column ordering and long expression wrapping, multiple window sizes and native browser zoom at 125%/150%. Executed results are recorded in the independent runtime reports.
