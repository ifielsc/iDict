// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
export interface RecentObject {
  sourceId: string
  resourceKey: string
}
const prefix = 'idict:portal-recent:v1:'
export function validRecent(value: unknown): value is RecentObject {
  if (!value || typeof value !== 'object') return false
  const v = value as RecentObject
  return (
    typeof v.sourceId === 'string' &&
    /^[1-9][0-9]*$/.test(v.sourceId) &&
    typeof v.resourceKey === 'string' &&
    /^[a-f0-9]{64}$/.test(v.resourceKey)
  )
}
export function rememberObject(items: RecentObject[], item: RecentObject): RecentObject[] {
  if (!validRecent(item)) return items
  return [
    item,
    ...items.filter((v) => v.sourceId !== item.sourceId || v.resourceKey !== item.resourceKey),
  ].slice(0, 4)
}
export function readRecentObjects(account: string): RecentObject[] {
  try {
    const value: unknown = JSON.parse(sessionStorage.getItem(prefix + account) || '[]')
    if (!Array.isArray(value)) return []
    return value
      .filter(validRecent)
      .reduceRight((items: RecentObject[], item) => rememberObject(items, item), [])
  } catch {
    return []
  }
}
export function writeRecentObjects(account: string, items: RecentObject[]) {
  if (!account) return
  try {
    sessionStorage.setItem(
      prefix + account,
      JSON.stringify(
        items.slice(0, 4).map(({ sourceId, resourceKey }) => ({ sourceId, resourceKey })),
      ),
    )
  } catch {
    /* Memory-only browsing remains available. */
  }
}
export function clearRecentObjects(account?: string) {
  if (!account) return
  try {
    sessionStorage.removeItem(prefix + account)
  } catch {
    /* Storage can be disabled. */
  }
}
