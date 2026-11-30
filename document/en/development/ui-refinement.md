# Page layout and interaction

[简体中文](../../zh-CN/development/ui-refinement.md) · [Developer guide](README.md)

Fields, samples and query results keep natural row heights and one main scrolling region. Long text wraps; object lists, categories and pagination remain reachable on narrow screens. Export selection supports search, filters and cross-page retention; changing source or format clears incompatible selections according to the contract.

Field editing summarizes pending changes, clears successful drafts and preserves failures; revocation stops further submission. The portal shows read-only annotation columns, descriptions, attachments and controlled samples, with queries/exports gated by permissions.

Help contains purpose, steps, examples and expandable advanced details. [Campus public resources](campus-public-resources.md) is the shared example; example configuration never executes automatically.

The default idle session timeout is one day (24 hours), using server.servlet.session.timeout. Logout, authentication-version revocation and application restart still invalidate sessions. See [UI consistency](ui-consistency.md) for dimensions and [1.0.0 acceptance](p6.md) for executed coverage.
