# System time and languages

[简体中文](../../zh-CN/design/time-and-i18n.md) · [Design home](README.md)

This contract implements D08 and D09. Platform time follows the deployment server's local clock. Chinese and English share business data, state values and error codes.

## Time contract

- Use Java LocalDateTime and an injectable system-local Clock. Generate platform write times in the application rather than mixing in a remote database's clock.
- Align server and JVM system zones and log their effective configuration for diagnosis. No user/schedule zone selection or UTC conversion.
- Platform APIs use `yyyy-MM-dd HH:mm:ss` for local date-time and `yyyy-MM-dd` for dates. Persist the same local semantics and sort by time plus ID for stability.
- Display frontend local-time strings directly, without Date parsing that infers zones or ISO/UTC conversion. Language switches do not alter time values.
- Cron uses system time. Register future triggers after startup without continuing interrupted tasks or replaying missed triggers. Clock changes do not trigger historical compensation.
- Measure durations/timeouts with a monotonic clock, rather than relying solely on subtraction of adjustable business timestamps.

For example, `2026-11-06 09:30:00` displays the same digits in both languages regardless of the browser zone. Source zoned times, business dates and raw sample values retain their original semantics rather than adopting the platform format.

Administrators or explicit rules provide business update time. Synchronization, manual edits and sample collection update their own timestamps. A structure synchronization timestamp must not claim to be the source table's latest data update time.

Business update time is manually maintained descriptive text, limited to 128 UTF-16 units with no line breaks or control characters. Trim surrounding whitespace and display an absent value as blank. It is not time-sorted or zone-converted; synchronization, sampling and annotation edit timestamps still follow this time contract.

## Language contract

UI locales are `zh-CN` and `en`, defaulting to `zh-CN`. Save user preferences; unauthenticated users may use local preferences, falling back to Chinese. Switching preserves drafts, focus, selections and query state. Both entry points share message resources.

APIs use Accept-Language, recognizing zh-CN/en and common variants, with zh-CN fallback. Errors use stable code, messageKey, messageArgs, displayMessage and traceId. Branch on code rather than translated text.

```json
{
  "code": "SOURCE_BUSY",
  "messageKey": "error.sourceBusy",
  "messageArgs": { "name": "demo" },
  "displayMessage": "Source demo is busy. Try again later.",
  "traceId": "example-trace"
}
```

Persist stable task/database enums, not translated labels. Store task errors as codes/keys/safe parameters and render in the viewer's language. Technical causes use sanitized English logs. Unknown errors display a generic message and traceId without connection details or stack traces.

## User-facing text

| Key or content | 简体中文 | English |
| --- | --- | --- |
| action.sync | 同步 | Synchronize |
| task.RUNNING | 运行中 | Running |
| task.SUCCESS | 成功 | Succeeded |
| task.PARTIAL_SUCCESS | 部分成功 | Partially succeeded |
| task.FAILED | 失败 | Failed |
| category.uncategorized | 未分类 | Uncategorized |
| sample.invalid | 样例已失效，请重新采集。 | This sample is no longer valid. Collect it again. |
| error.sourceBusy | 数据源 {name} 正在执行任务，请稍后重试。 | Source {name} is busy. Try again later. |

The source deletion dialog includes name, affected counts and consequences: deleting structures, samples, manual descriptions, images, categories, grants and schedules; adding the source again does not restore them. Both languages convey the same effect, with 删除数据源 / Delete source as the action. Synchronization has no mode selector.

Database/table/column identifiers and user-supplied notes, categories, descriptions and rule names remain unchanged. Both languages use the same business records without automatic translation.

## Exports and documentation

Export requests carry an explicit locale, defaulting to the current user's language, and pin it at task start. Localize contents, headers, empty states, page labels and system text while preserving business content. Word uses heading levels and a contents field whose page numbers are updated by a layout application. Embed appropriately licensed Chinese fonts in PDF and verify actual pagination/images.

Pair Chinese and English documents at matching relative paths with reciprocal links. Keep fields, APIs, configuration, enums, examples and acceptance IDs aligned. Code comments/technical logs follow English conventions. Check message keys and placeholder sets in both languages; translating navigation alone is insufficient.
