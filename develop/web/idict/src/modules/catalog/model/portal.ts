// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
import type { Category, Column, Note, ObjectSummary, ObjectDetail } from './contracts'

export type SearchTarget = 'ALL' | 'OBJECT' | 'FIELD'
export interface PortalObject {
  summary: ObjectSummary
  sourceName: string
  categoryId: string | null
  categoryPath: string[]
  description: string
}
export function portalParams(filter: {
  sourceId?: string | null
  keywords?: string
  target?: SearchTarget
  categoryId?: string | null
  includeDescendants?: boolean
  page?: number
  pageSize?: number
}) {
  return new URLSearchParams({
    pageNo: String(filter.page || 1),
    pageSize: String(filter.pageSize || 20),
    target: filter.target || 'ALL',
    keywords: filter.keywords || '',
    ...(filter.sourceId ? { sourceId: filter.sourceId } : {}),
    ...(filter.categoryId === 'other'
      ? { uncategorized: 'true' }
      : filter.categoryId
        ? {
            categoryId: filter.categoryId,
            ...(filter.includeDescendants ? { includeDescendants: 'true' } : {}),
          }
        : {}),
  })
}
export function categoryAncestors(categories: Category[], id: string | null): string[] {
  const result: string[] = [],
    seen = new Set<string>()
  while (id && !seen.has(id)) {
    seen.add(id)
    const node = categories.find((c) => c.id === id)
    if (!node) break
    result.unshift(id)
    id = node.parentId
  }
  return result
}
export function categoryTotal(categories: Category[], id: string | null): number {
  return categories.reduce(
    (total, node) =>
      total +
      (node.id === id || (id !== null && categoryAncestors(categories, node.id).includes(id))
        ? node.objectCount
        : 0),
    0,
  )
}
export function descriptionPreview(text: string): string {
  return text
    .replace(/!\[([^\]]*)\]\(attachment:\d+\)/g, '$1')
    .replace(/^\s*#{1,3}\s+/gm, '')
    .replace(/\s+/g, ' ')
    .trim()
}
export function fieldType(column: Column): string {
  if (column.displayType != null) return column.displayType
  const raw = column.rawType
  if (raw.includes('(')) return raw
  if (/^(?:n?varchar2?|n?char|varbinary|binary)$/i.test(raw) && column.length != null)
    return raw + '(' + column.length + ')'
  if (/^(?:decimal|numeric|number)$/i.test(raw) && column.precision != null)
    return raw + '(' + column.precision + (column.scale == null ? '' : ',' + column.scale) + ')'
  return raw
}
export function matchesField(name: string, note: Note | undefined, term: string): boolean {
  if (!term.trim()) return false
  const query = term.trim().toLocaleLowerCase()
  return [name, note?.fieldLabel, note?.fieldRemark].some((v) =>
    v?.toLocaleLowerCase().includes(query),
  )
}
export function selectTemplate(object: ObjectSummary, databaseType: string): string {
  const quote = (value: string) =>
    databaseType === 'MYSQL'
      ? '`' + value.replaceAll('`', '``') + '`'
      : databaseType === 'SQLSERVER'
        ? '[' + value.replaceAll(']', ']]') + ']'
        : '"' + value.replaceAll('"', '""') + '"'
  const schema = databaseType === 'MYSQL' ? object.catalog || object.schema : object.schema
  return (
    'SELECT *\nFROM ' +
    [schema, object.objectName]
      .filter((v): v is string => !!v)
      .map(quote)
      .join('.')
  )
}

export function uniqueIndexFields(structure: ObjectDetail['structure']): string {
  const primary = structure.constraints
    .filter((c) => c.kind === 'PRIMARY_KEY')
    .map((c) =>
      c.columns
        .map((column) => column.columnName)
        .sort()
        .join('\u0000'),
    )
  const groups = structure.indexes
    .filter((i) => i.uniqueFlag)
    .flatMap((index) => {
      const keys = index.columns
        .filter((c) => !c.includedFlag)
        .sort((a, b) => a.ordinal - b.ordinal)
      if (!keys.length || keys.some((c) => !c.columnName || c.expression)) return []
      const names = keys.map((c) => c.columnName as string)
      if (primary.includes([...names].sort().join('\u0000'))) return []
      return [names.join(', ')]
    })
  return [...new Set(groups)].join('; ')
}
