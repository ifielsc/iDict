// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
import type { RuleCondition } from './contracts'

export interface NameClause {
  operator: string
  value: string
}
export interface SimpleCategoryCondition {
  include: NameClause[]
  exclude: NameClause[]
  includeMode: 'any' | 'all'
  excludeMode: 'any' | 'all'
}
export const nameClause = (): NameClause => ({ operator: 'STARTS_WITH', value: '' })
const operators = ['EQUALS', 'CONTAINS', 'STARTS_WITH', 'ENDS_WITH']
const fields = ['NAME', 'SCHEMA', 'TYPE', 'COMMENT', 'COLUMN_NAME', 'COLUMN_COMMENT']

export function conditionIssue(
  value: unknown,
  allowBlank = false,
): { path: string; reason: string } | null {
  let nodes = 0
  function visit(
    value: unknown,
    depth: number,
    path: string,
  ): { path: string; reason: string } | null {
    if (!value || typeof value !== 'object' || Array.isArray(value) || depth > 8 || ++nodes > 64)
      return { path, reason: depth > 8 || nodes > 64 ? 'limits' : 'object' }
    const c = value as RuleCondition
    if (
      Object.entries(c).some(
        ([k, v]) => v != null && !['field', 'operator', 'value', 'all', 'any', 'not'].includes(k),
      )
    )
      return { path, reason: 'keys' }
    if ([c.field, c.all, c.any, c.not].filter((v) => v != null).length !== 1)
      return { path, reason: 'form' }
    if (c.field != null) {
      if (!fields.includes(c.field)) return { path: path + '.field', reason: 'field' }
      if (!operators.includes(c.operator || ''))
        return { path: path + '.operator', reason: 'operator' }
      if (typeof c.value !== 'string' || c.value.length > 128 || (!allowBlank && !c.value.trim()))
        return { path: path + '.value', reason: 'value' }
      return null
    }
    if (c.operator != null || c.value != null) return { path, reason: 'group' }
    if (c.not != null) return visit(c.not, depth + 1, path + '.not')
    const children = c.all ?? c.any
    if (!Array.isArray(children) || !children.length || children.length > 32)
      return { path, reason: 'children' }
    for (const [i, child] of children.entries()) {
      const issue = visit(child, depth + 1, path + (c.all ? '.all' : '.any') + '[' + i + ']')
      if (issue) return issue
    }
    return null
  }
  return visit(value, 0, '$')
}

export function validCondition(value: unknown, allowBlank = false): boolean {
  return !conditionIssue(value, allowBlank)
}

// Only project flat name groups with exactly the same Boolean meaning.
// Unsupported expressions stay in the advanced editor without rewriting their JSON.
export function simpleCondition(value: unknown): SimpleCategoryCondition | null {
  if (!validCondition(value, true)) return null
  type Group = { mode: 'any' | 'all'; rows: NameClause[] }
  function combine(groups: Group[], mode: Group['mode']): Group | null {
    if (!groups.length) return null
    if (groups.length === 1) return groups[0]!
    if (groups.some((g) => g.mode !== mode && g.rows.length > 1)) return null
    return { mode, rows: groups.flatMap((g) => g.rows) }
  }
  function names(c: RuleCondition): Group | null {
    if (c.field === 'NAME')
      return { mode: 'any', rows: [{ operator: c.operator!, value: c.value! }] }
    const children = c.any || c.all
    if (children) {
      const mode = c.any ? 'any' : 'all'
      const groups = children.map(names)
      if (groups.some((g) => !g)) return null
      if (groups.length === 1 && groups[0]!.rows.length === 1)
        return { mode, rows: groups[0]!.rows }
      return combine(groups as Group[], mode)
    }
    return null
  }
  const c = value as RuleCondition
  const direct = names(c)
  if (direct)
    return { include: direct.rows, includeMode: direct.mode, exclude: [], excludeMode: 'any' }
  if (!c.all) return null
  const positive: Group[] = [],
    negative: Group[] = []
  for (const item of c.all) {
    const group = names(item.not || item)
    if (!group) return null
    ;(item.not ? negative : positive).push(group)
  }
  const include = combine(positive, 'all'),
    exclude = combine(negative, 'any')
  if (!include || (negative.length && !exclude)) return null
  return {
    include: include.rows,
    includeMode: include.mode,
    exclude: exclude?.rows || [],
    excludeMode: exclude?.mode || 'any',
  }
}

export function buildCondition(
  simple: Pick<SimpleCategoryCondition, 'include' | 'exclude'> &
    Partial<Pick<SimpleCategoryCondition, 'includeMode' | 'excludeMode'>>,
): RuleCondition {
  const group = (rows: NameClause[], mode: 'any' | 'all' = 'any'): RuleCondition => {
    const children = rows.map((c) => ({ field: 'NAME', ...c }))
    return { [mode]: children }
  }
  const include = group(simple.include, simple.includeMode)
  return simple.exclude.length
    ? { all: [include, { not: group(simple.exclude, simple.excludeMode) }] }
    : include
}

export function conditionSummary(c: RuleCondition, t: (key: string) => string): string {
  if (!validCondition(c, true)) return t('ui.advancedRule')
  if (c.all || c.any)
    return (
      '(' +
      (c.all || c.any)!
        .map((v) => conditionSummary(v, t))
        .join(' ' + t(c.all ? 'categoryUi.and' : 'categoryUi.or') + ' ') +
      ')'
    )
  if (c.not) return t('categoryUi.not') + ' ' + conditionSummary(c.not, t)
  return `${t('ui.conditionField.' + c.field)} ${t('ui.conditionOperator.' + c.operator)} ${c.value || ''}`
}
