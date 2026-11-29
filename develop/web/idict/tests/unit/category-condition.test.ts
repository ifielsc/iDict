// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
import { describe, expect, it } from 'vitest'
import {
  buildCondition,
  simpleCondition,
  validCondition,
  conditionIssue,
} from '../../src/modules/catalog/model/category-condition'
import type { RuleCondition } from '../../src/modules/catalog/model/contracts'
const starts = (value: string) => ({ operator: 'STARTS_WITH', value })
const equals = (value: string) => ({ operator: 'EQUALS', value })
function match(c: RuleCondition, value: string): boolean {
  if (c.all) return c.all.every((v) => match(v, value))
  if (c.any) return c.any.some((v) => match(v, value))
  if (c.not) return !match(c.not, value)
  const name = value.toLowerCase(),
    term = c.value!.toLowerCase()
  return c.operator === 'EQUALS'
    ? name === term
    : c.operator === 'STARTS_WITH'
      ? name.startsWith(term)
      : c.operator === 'ENDS_WITH'
        ? name.endsWith(term)
        : name.includes(term)
}
describe('category conditions', () => {
  it('preserves inclusion unions and exact exclusions through the editor round trip', () => {
    const simple = {
      include: [starts('tbnd'), starts('ttrd_bidd')],
      exclude: [equals('tbnd_series')],
    }
    const condition = buildCondition(simple)
    expect(simpleCondition(JSON.parse(JSON.stringify(condition)))).toEqual({
      ...simple,
      includeMode: 'any',
      excludeMode: 'any',
    })
    expect(
      ['TBND', 'tbnd_amount', 'ttrd_bidd_quote', 'tbnd_series_extra'].map((n) =>
        match(condition, n),
      ),
    ).toEqual([true, true, true, true])
    expect(['tbnd_series', 'other', 'x_tbnd'].map((n) => match(condition, n))).toEqual([
      false,
      false,
      false,
    ])
  })
  it('excludes a whole prefix and combines alternative prefixes', () => {
    const rate = buildCondition({ include: [starts('tir')], exclude: [starts('tirswap')] })
    expect(['tir', 'tir_base', 'tirswap', 'tirswap_quote'].map((n) => match(rate, n))).toEqual([
      true,
      true,
      false,
      false,
    ])
    const config = buildCondition({ include: [starts('timp'), starts('ttsk')], exclude: [] })
    expect(['timp_a', 'ttsk_b', 'abc'].map((n) => match(config, n))).toEqual([true, true, false])
  })
  it('opens existing single-child groups and explicit null keys without changing their meaning', () => {
    expect(
      simpleCondition({
        all: [
          {
            field: 'NAME',
            operator: 'STARTS_WITH',
            value: 'tbnd',
            not: null,
            all: null,
            any: null,
          },
        ],
        field: null,
        any: null,
        not: null,
      }),
    ).toEqual({ include: [starts('tbnd')], includeMode: 'all', exclude: [], excludeMode: 'any' })
  })
  it('keeps unsupported advanced expressions intact instead of flattening them', () => {
    const a = { field: 'NAME', ...starts('a') },
      b = { field: 'NAME', ...starts('b') }
    for (const c of [
      { any: [{ all: [a, b] }, { field: 'NAME', ...equals('c') }] },
      { any: [a, { not: b }] },
      { field: 'COMMENT', ...starts('bond') },
      { ...a, regex: true },
    ])
      expect(simpleCondition(c)).toBeNull()
  })
  it('round trips all combinations of include/exclude relations without changing matches', () => {
    const ends = (value: string) => ({ operator: 'ENDS_WITH', value })
    const candidates = [
      'tbnd_eval',
      'TBND_EVAL',
      'tbnd_quote',
      'other_eval',
      'tbnd_bak_eval',
      'other_bak_eval',
      'tbnd_bak',
      'other',
    ]
    for (const includeMode of ['any', 'all'] as const)
      for (const excludeMode of ['any', 'all'] as const) {
        const simple = {
          include: [starts('tbnd'), ends('eval')],
          includeMode,
          exclude: [starts('tbnd_bak'), ends('eval')],
          excludeMode,
        }
        const ast = buildCondition(simple),
          recovered = simpleCondition(ast)!
        expect(recovered).toEqual(simple)
        for (const name of candidates) {
          const n = name.toLowerCase(),
            included = [n.startsWith('tbnd'), n.endsWith('eval')],
            excluded = [n.startsWith('tbnd_bak'), n.endsWith('eval')]
          const expected =
            (includeMode === 'all' ? included.every(Boolean) : included.some(Boolean)) &&
            !(excludeMode === 'all' ? excluded.every(Boolean) : excluded.some(Boolean))
          expect(match(buildCondition(recovered), name)).toBe(expected)
        }
      }
  })
  it('retains a single-row relation so adding the next row uses the selected mode', () => {
    const simple = {
      include: [starts('tbnd')],
      includeMode: 'all' as const,
      exclude: [equals('tbnd_bak')],
      excludeMode: 'all' as const,
    }
    expect(simpleCondition(buildCondition(simple))).toEqual(simple)
  })
  it('preserves legacy separately negated exclusions as exclude-any', () => {
    const ast = {
      all: [
        { field: 'NAME', ...starts('tbnd') },
        { not: { field: 'NAME', ...equals('tbnd_series') } },
        { not: { field: 'NAME', operator: 'ENDS_WITH', value: '_bak' } },
      ],
    }
    const simple = simpleCondition(ast)!
    expect(simple.excludeMode).toBe('any')
    for (const name of ['tbnd', 'tbnd_series', 'tbnd_bak', 'other'])
      expect(match(buildCondition(simple), name)).toBe(match(ast, name))
  })
  it('reports a structural error path for advanced JSON', () => {
    expect(conditionIssue({ all: [{ field: 'NAME', operator: 'ENDS_WITH', value: '' }] })).toEqual({
      path: '$.all[0].value',
      reason: 'value',
    })
    expect(conditionIssue({ all: [{ field: 'NAME', operator: 'REGEX', value: '.*' }] })).toEqual({
      path: '$.all[0].operator',
      reason: 'operator',
    })
  })
  it('rejects blank, oversized and malformed conditions before submission', () => {
    for (const c of [
      null,
      {},
      { field: 'NAME', ...starts('  ') },
      { field: 'NAME', ...starts('x'.repeat(129)) },
      { any: [] },
      { field: 'NAME', ...starts('a'), not: { field: 'NAME', ...starts('b') } },
    ])
      expect(validCondition(c)).toBe(false)
    expect(
      validCondition(
        buildCondition({
          include: Array.from({ length: 30 }, () => starts('a')),
          exclude: Array.from({ length: 30 }, () => starts('b')),
        }),
      ),
    ).toBe(true)
    expect(
      validCondition({
        any: Array.from({ length: 33 }, () => ({ field: 'NAME', ...starts('a') })),
      }),
    ).toBe(false)
  })
})
