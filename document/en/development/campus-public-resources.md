# Campus public resources and configuration help

[简体中文](../../zh-CN/development/campus-public-resources.md) · [Design](../design/README.md) · [UI optimization](ui-optimization.md)

On 2026-11-25 the user selected campus public resources as the shared example for admin help and the future website, and requested an independent demonstration source. This document defines reusable synthetic content. Runtime directories, connections, accounts, secrets and verification records are registered externally. Examples do not reference existing real sources or automatically change user rules.

## Categories and objects

The source name is outside the category hierarchy. Most branches have two levels; course resources and buildings/rooms use three. Categories organize tables by business topic; record values such as room types belong in fields and lookup tables.

| Category path | Tables / views |
| --- | --- |
| Organization / Colleges and departments | edu_college colleges, edu_department departments |
| Organization / Majors | edu_major majors, edu_major_type major types |
| Teaching resources / Course resources / Course catalog | crs_course courses, crs_category course categories, crs_course_overview course overview view |
| Teaching resources / Course resources / Textbooks | crs_textbook textbooks, crs_course_textbook course/textbook associations |
| Campus facilities / Spaces / Buildings and rooms | campus_building buildings, campus_room rooms, campus_room_overview room overview view |
| Campus facilities / Equipment | campus_equipment equipment, campus_equipment_type equipment types |

The set contains 12 tables and 2 views. campus_room includes the unique room_id primary key, building_id, room_code, room_type, capacity and status. Department contact_phone/contact_email values are synthetic and demonstrate column protection.

## Shared rule and parsing examples

The buildings/rooms rule uses Include / any: object name equals campus_building, campus_room or campus_room_overview. Target Campus facilities / Spaces / Buildings and rooms; priority 10; enabled. The textbook rule demonstrates Include / all: starts with crs_, ends with _textbook; Exclude / any: contains _tmp_. crs_textbook and crs_course_textbook match; crs_course and the illustrative crs_tmp_textbook do not match this rule. The comparison name does not require a real table.

The room sample rule matches campus_room, uses ORDERED with at most 20 rows, filters capacity GTE INTEGER 40, and sorts by building_id, room_code and unique room_id ascending. The SQL example uses the same object and filter, with parameters bound in question-mark order; its illustrative location is campus_demo. The protection example uses REDACT for edu_department.contact_phone and DENY for contact_email. Actual collection uses the separately registered read-only source connection.

The source-comment example is “Room type，1=Classroom;2=Laboratory;3=Meeting room”. SPLIT with ，|, produces label “Room type” and the complete enumeration as remarks. BRACKET uses “Room type(1=Classroom;2=Laboratory;3=Meeting room)”. Chinese help uses equivalent synthetic text; real user content is never translated on locale changes.

Unmatched input preserves the full text as label with empty remarks. Complex, incomplete, nested or trailing-prose brackets are not split. Split only at the earliest occurrence, retaining subsequent delimiters/newlines. Manual values and explicit blanks retain precedence; restoring inheritance reparses both values together.

## Help and hints

Categories, category rules, samples, comment parsing, reading configuration and schedules share structured help: one-sentence purpose, steps, entry tables, input/output examples, essential notices and one expandable advanced area. Retain the 720px modal, scrolling content and fixed close bar. Stable section IDs preserve expansion on locale changes; themes use shared tokens.

Merge redundant title question marks into Guide & examples. Keep category application order, sample invalidation and manual-value precedence visible. Field hints remain brief; field enumerations and JSON move into advanced details. Rename Default rule to All tables and views without changing sample condition=null or its normal priority behavior.

Parsing guidance follows the selected method. Use an example for this method explicitly replaces only the example text, not the method or rule. Initial loading may select a preset for the saved method; subsequent locale/theme/help/method changes never overwrite entered examples. Preview/save contracts remain unchanged. No automatic saving, automatic classification, full synchronization or metadata-reset operation is introduced.

## Follow-up adjustments

2026-11-25: Category management totals include the category and all descendants, counting each object once. In this synthetic case, Campus facilities has 5 objects; Space resources and Buildings and rooms each have 3. Selecting them in the reader lists that scope. Category APIs retain direct counts and the UI aggregates them once. New sources default TLS to off; editing retains the stored value. The new-user form reduces space above its first heading. The comment-example label and preset button share a row, and non-validating fields no longer reserve empty feedback space. Language/theme switches retain drafts.

## Verification scope

Implementation evidence is recorded in the external runtime environment. Source contracts, frontend checks, synthetic UI and the deployed real demonstration are recorded separately; unexecuted checks do not count as passes. A new demo source and local preview update do not constitute website publication or the complete P6 database matrix.
