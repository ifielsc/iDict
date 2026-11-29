# Users, roles and personal profiles

[简体中文](../../zh-CN/development/identity-management.md) · [Design index](../design/README.md)

The design was approved on 2026-11-19. The subsequent decision removes Updated at from both user and role lists. Details still show creation/update times; APIs and storage retain those values.

## Lists and drawers

User columns are login, display name, department, roles, status and actions. Phone, email and notes remain in profile drawers. Keywords cover only login, display name and department. Status/role filters and pagination totals are computed on the server. The status filter is approximately 108px in Chinese and 120px in English. Both lists omit reset; clearing keywords returns to page one. Text actions stay on one line, with table scrolling on narrow screens.

The approximately 600px user drawer uses grouped pairs of fields, a single column on narrow screens and a fixed footer. Editing has Profile & account and Set password tabs. Creation requires an initial password and confirmation.

Role selection and Enable account use compact spacing without empty feedback placeholders or two-column alignment gaps. The sidebar Open catalog link uses an open-book icon matching the existing icon style.

| Field | Constraint |
| --- | --- |
| loginName | Required; existing 3–64 character rule; immutable after creation |
| displayName | Optional, 128 characters; falls back to login |
| department | Optional, 128 characters; plain text managed by administrators |
| phone | Optional, 32 characters; accepts international prefixes and extensions |
| email | Optional, 254 characters; validated when supplied |
| remark | Optional, 1000 characters; multiline plain text visible/editable only in administration |
| enabled / roleIds | Explicit boolean and role array; an empty array warns about absent resource access |

Missing/null/blank optional profile fields become null. Updates submit the complete profile; omission does not mean preserve. Values are trimmed; single-line fields reject control characters. V11 is appended for all five platform dialects. Existing accounts get empty profile fields without changing passwords, roles, versions or timestamps.

User creation, editing and details omit the default-language field. The header switch updates the saved account preference. New accounts default to Chinese and profile requests without locale preserve the current preference; legacy API clients may still supply the optional locale. Default Viewer names share localization across lists, details, editing and preview while the VIEWER code stays stable. Saving an unchanged name does not persist translated text; custom names remain unchanged.

## Current user and passwords

Approved layout implemented on 2026-11-21: the full-height management sidebar is 240px expanded and 64px collapsed. Its top shows iDict and “Data Dictionary Platform” with an empty reserved logo slot; the old administration-space label is removed. The bottom displays an outline user icon, display name and login beside the collapse control, with no personal-profile entry. Administrators inspect and maintain profiles through User management. The header contains breadcrumbs, current theme/language labels with sun/moon and globe icons, and a text display name falling back to login. Its hover menu contains only Change password and Sign out, with keyboard, click and touch support. Mobile navigation uses an expandable sidebar.

The retained self-service profile API accepts only display name, phone, email and language. Department is read-only; administrative notes are not returned. Role, enabled, department and notes are not writable self-service fields; unknown fields are rejected.

Passwords retain the minimum of 12 characters and maximum of 72 UTF-8 bytes. Setting another user's password requires a new password, confirmation and current revision. Self-service requires current/new/confirmation; the server verifies the current password and rejects reusing it. The administrator command cannot bypass the current-password check for the actor's own account. Ten incorrect current-password attempts trigger a five-minute limit.

Both password commands increment the authentication version so all existing sessions fail on their next request. Self-service also invalidates the current session immediately and returns to sign-in. Profile-only updates preserve sessions; actual enabled/role changes increment the version. Passwords are not cached, persisted, retried automatically or logged, and inputs clear on leaving and after requests. Audits distinguish USER_PROFILE_UPDATE, USER_PASSWORD_CHANGE and USER_PASSWORD_SET.

## Resource permissions

The 600px drawer contains Grant rules and Permission preview with role name/code in its subtitle. Actions sharing a scope, target and effect form one row of tags; allows and denies remain separate. Resource labels use “Data source: name”, “Schema: path” or “Object: path”, with full paths available.

Create/edit replaces the list with a dedicated form without shrinking the table. Choose scope, target and effect once, then select multiple resource actions with Select all/clear and a count. System management is excluded. A shortcut includes Read resources when prerequisites are missing; deny choices never change automatically. Save/cancel restores filters and pagination. Existing targets are immutable and require revoke/create to replace.

Batch creation, replacement and revocation are atomic. Duplicate additions are skipped and reported; allows never overwrite existing denies. Group edits/deletions supply all original id/revision pairs and reject changed members, versions, mixed targets or incomplete groups. The 500-grant limit remains.

Preview evaluates saved permissions across all user roles, using one label/value line for each resource and role. Results include matching rules, read prerequisites and administrator-only system management. Drafts are excluded, changed inputs clear results and stale responses cannot overwrite newer conditions. System management comes only from the system administrator role. Legacy management grants are shown inactive/read-only and can be revoked; ordinary roles cannot create or edit management grants.

Default deny, explicit-deny precedence, source inheritance, hidden-object rules and last-enabled-administrator protection remain.

## Validation

Automated checks cover fields, literal keyword/combined filters, revision conflicts, self-service field boundaries, password errors/confirmation/current-password/multiple-session invalidation, throttling and SQLite V10→V11 preservation. Browser checks cover user/role operations, profiles, permission editing/preview, both languages/themes, narrow windows and native 125%/150% zoom. Actual execution results live in the registered environment reports. Unconfigured external platform/source checks are not treated as passed.

Acceptance on 2026-11-20: 110 Java tests, 16 frontend unit tests and 7 browser scenarios passed; 8 Java tests requiring unconfigured external environments were skipped. Migration structure checks passed for all five platforms. SQLite underwent a real migration; the other four platforms were not tested against real databases in this change. The existing local preview was upgraded to V11 with accounts, roles, grants, data sources, current metadata and samples preserved.

Layout acceptance on 2026-11-21: 110 Java tests, 16 frontend unit tests and 8 browser scenarios passed; 8 Java tests requiring external environments were skipped. Checks cover excluding phone/email from search, hover and keyboard menus, collapsed/mobile navigation, password/logout draft protection, grant editing/preview, both languages/themes and native 125%/150% zoom. The final drawer width is 600px, with no new database migration. Results are saved in this change's isolated registered environment.

Permission optimization acceptance on 2026-11-21: 114 Java tests and 16 frontend unit tests passed; 8 Java tests requiring external environments were skipped. All 9 browser scenarios were verified (8 passed initially; the batch-grant scenario passed its targeted rerun after a selector was scoped away from hidden help text). Coverage includes atomic rollback, duplicate skipping, concurrent group conflicts, denies/read prerequisites, unified management, omitted language fields with preserved preferences, role names, dedicated editing and narrow/zoomed layouts. SQLite was tested on a real platform; other platforms remain structure-only, with no real source connection tests or new migration in this change.
