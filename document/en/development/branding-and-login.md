# Branding and sign-in

[简体中文](../../zh-CN/development/branding-and-login.md) · [Design home](../design/README.md)

The approved integration on 2026-11-27 uses the P2.1 soft amethyst mark, BG13 linked layers light background, D2 deep indigo dark background and window A with a soft gradient outline. D2 supersedes the earlier D4 selection. The light iDict wordmark uses iJob's `#3064DA`; the dark version retains its light wordmark. Marks are SVG assets; backgrounds are lossless WebP files preserving the approved pixels.

The right-hand sign-in window uses a centered 22px heading, 13px body and input text, 38px inputs, a 40px primary button and a static blue-purple gradient outline. Narrow screens center the card and allow natural scrolling. The page contains only the upper-left brand, theme/language controls and sign-in window, without promotional text, background captions or a copyright footer. Account/password fields, errors and administrator contact guidance remain inside the window.

The shared `BrandMark` appears on sign-in, the management sidebar and the reader header. A collapsed sidebar shows only the symbol; expanded and mobile navigation retain the wordmark. The browser tab uses the same symbol. Reader header rules that hide a caption apply only to the section caption.

The management sidebar follows iJob's compact proportions: 208px expanded/mobile width and 64px collapsed width, a 124px full mark, a 32px collapsed symbol and a 96px brand area. Menu rows are 38px high with a 10px icon/text gap and 4px row spacing; group and bottom profile spacing are also tightened. Long menu labels use a single-line ellipsis while hover titles and accessible names retain the full text. The existing top bar and overview content layout remain in place. This refinement affects only the management sidebar; sign-in and the reader portal stay unchanged.

Existing authentication, authorization, error handling, password clearing, loading state and redirects remain in place. Inputs retain real labels, autofill, password visibility controls and keyboard submission. Language and theme changes preserve field values and focus without remounting the form. Login theme overrides apply only to this page.

Acceptance covers both languages and themes at desktop, short and mobile sizes; draft/focus retention; login errors, loading and redirects; branding in expanded/collapsed/mobile navigation; and the actual local preview. Executed results belong in the environment report; this document does not claim unperformed browser checks passed. There are no database migrations, account changes or source database changes.
