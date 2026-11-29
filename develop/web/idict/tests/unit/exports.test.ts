// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
import { describe, expect, it } from 'vitest'
import { exportSelection, exportFileSize } from '../../src/modules/catalog/model/exports'
describe('export selection', () => {
  it('formats final artifact bytes without fabricating a size for unfinished tasks', () => {
    expect(exportFileSize(null)).toBe('')
    expect(exportFileSize(undefined)).toBe('')
    expect(exportFileSize(Number.NaN)).toBe('')
    expect(exportFileSize(0)).toBe('0 B')
    expect(exportFileSize(2300000)).toBe('2.3 MB')
    expect(exportFileSize(1000)).toBe('1 KB')
  })
  it('rejects the removed entire-dictionary scope', () => {
    expect(() => exportSelection('10', ['1'], 'all')).toThrow('Invalid export scope')
  })
  it('binds a copied explicit selection to the selected source', () => {
    const ids = ['1', '2']
    const request = exportSelection('10', ids, 'selected')
    ids.push('3')
    expect(request).toEqual({ sourceId: '10', objectIds: ['1', '2'] })
  })
  it('exports the whole selected source without retaining a browsing category', () => {
    expect(exportSelection('10', [], 'source')).toEqual({ sourceId: '10' })
  })
})
