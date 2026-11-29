// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
export interface DirectoryFilter {
  sourceId: string
  keywords: string
  categoryId: string | null
}
export interface ObjectKindCount {
  objectType: string
  objectCount: number
}
export function directoryParams(filter: DirectoryFilter) {
  return new URLSearchParams({
    ...(filter.sourceId ? { sourceId: filter.sourceId } : {}),
    keywords: filter.keywords,
    ...(filter.categoryId === 'unclassified'
      ? { uncategorized: 'true' }
      : filter.categoryId
        ? { categoryId: filter.categoryId, includeDescendants: 'true' }
        : {}),
  })
}
export function hasFields(kind: string) {
  return ['TABLE', 'VIEW', 'MATERIALIZED_VIEW', 'TYPE'].includes(kind)
}
