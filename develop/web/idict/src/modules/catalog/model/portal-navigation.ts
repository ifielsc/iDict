// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
import type { LocationQuery, LocationQueryRaw } from 'vue-router'
import type { SearchTarget } from './portal'

export interface PortalLocation {
  sourceId: string
  objectKey: string | null
  categoryId: string | null
  keywords: string
  scope: 'all' | 'current'
  target: SearchTarget
  page: number
  pageSize: number
  tab: string
}
const single = (v: unknown) => (typeof v === 'string' ? v : '')
const positive = (v: unknown, fallback: number, max: number) => {
  const s = single(v)
  return /^[1-9][0-9]*$/.test(s) && Number(s) <= max ? Number(s) : fallback
}
export function portalLocation(query: LocationQuery): PortalLocation {
  return {
    sourceId: single(query.source).slice(0, 64),
    objectKey: single(query.object).slice(0, 128) || null,
    categoryId: single(query.category) || null,
    keywords: single(query.q).slice(0, 128),
    scope: query.scope === 'all' ? 'all' : 'current',
    target: query.target === 'OBJECT' || query.target === 'FIELD' ? query.target : 'ALL',
    page: positive(query.page, 1, 1000000),
    pageSize: [10, 20, 50, 100].includes(positive(query.size, 20, 100))
      ? positive(query.size, 20, 100)
      : 20,
    tab: query.tab === 'sample' ? 'sample' : 'basic',
  }
}
export function portalQuery(value: PortalLocation): LocationQueryRaw {
  return {
    ...(value.sourceId ? { source: value.sourceId } : {}),
    ...(value.objectKey ? { object: value.objectKey } : {}),
    ...(value.categoryId ? { category: value.categoryId } : {}),
    ...(value.keywords ? { q: value.keywords } : {}),
    ...(value.scope === 'all' ? { scope: 'all' } : {}),
    ...(value.target !== 'ALL' ? { target: value.target } : {}),
    ...(value.page !== 1 ? { page: String(value.page) } : {}),
    ...(value.pageSize !== 20 ? { size: String(value.pageSize) } : {}),
    ...(value.objectKey && value.tab === 'sample' ? { tab: 'sample' } : {}),
  }
}

export function portalObjectPath(source: string, key: string) {
  return (
    '/catalog/portal/sources/' + encodeURIComponent(source) + '/objects/' + encodeURIComponent(key)
  )
}
