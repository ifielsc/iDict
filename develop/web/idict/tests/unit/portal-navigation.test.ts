// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
import { afterEach, describe, expect, it, vi } from 'vitest'
import { portalLocation, portalQuery } from '../../src/modules/catalog/model/portal-navigation'
import { internalDestination } from '../../src/shared/browser/login-location'
import {
  clearRecentObjects,
  readRecentObjects,
  rememberObject,
  writeRecentObjects,
} from '../../src/shared/browser/recent-objects'

afterEach(() => vi.unstubAllGlobals())
describe('reader navigation', () => {
  it('round-trips source/object and list context without translating names', () => {
    const query = {
      source: '8',
      object: 'a'.repeat(64),
      q: '教室 room',
      scope: 'all',
      target: 'FIELD',
      category: '3',
      page: '2',
      size: '50',
      tab: 'sample',
    }
    expect(portalQuery(portalLocation(query))).toEqual(query)
    expect(
      portalLocation({ page: '-1', size: '5000', source: ['8', '9'], tab: 'other' }),
    ).toMatchObject({ page: 1, pageSize: 20, sourceId: '', tab: 'basic' })
  })
  it('retains only allowed internal login destinations', () => {
    expect(internalDestination('/portal?source=8&object=abc')).toBe('/portal?source=8&object=abc')
    for (const target of [
      'https://elsewhere.invalid',
      '//elsewhere.invalid',
      '/portal\\evil',
      '/portal-evil',
      '/login',
      ['/portal'],
    ])
      expect(internalDestination(target)).toBeUndefined()
  })
  it('keeps four unique visits and stores only identifiers per user', () => {
    const memory = new Map<string, string>()
    vi.stubGlobal('sessionStorage', {
      getItem: (k: string) => memory.get(k),
      setItem: (k: string, v: string) => memory.set(k, v),
      removeItem: (k: string) => memory.delete(k),
    })
    const objects = ['a', 'b', 'c', 'd', 'e'].map((v) => ({
      sourceId: '8',
      resourceKey: v.repeat(64),
    }))
    let visits = objects.reduce((items, v) => rememberObject(items, v), [] as typeof objects)
    expect(visits.map((v) => v.resourceKey[0])).toEqual(['e', 'd', 'c', 'b'])
    visits = rememberObject(visits, objects[2]!)
    expect(visits.map((v) => v.resourceKey[0])).toEqual(['c', 'e', 'd', 'b'])
    writeRecentObjects(
      '1',
      visits.map((v) => ({ ...v, secret: 'must not persist' })),
    )
    expect(readRecentObjects('1')).toEqual(visits)
    expect(readRecentObjects('2')).toEqual([])
    expect([...memory.values()].join('')).not.toContain('secret')
    clearRecentObjects('1')
    expect(readRecentObjects('1')).toEqual([])
  })
  it('tolerates disabled browser storage', () => {
    vi.stubGlobal('sessionStorage', {
      getItem: () => {
        throw new Error('disabled')
      },
      setItem: () => {
        throw new Error('disabled')
      },
      removeItem: () => {
        throw new Error('disabled')
      },
    })
    expect(readRecentObjects('1')).toEqual([])
    expect(() => writeRecentObjects('1', [])).not.toThrow()
    expect(() => clearRecentObjects('1')).not.toThrow()
  })
})
