// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { messages } from '../../src/shared/i18n/messages'
import { api, configureHttp, ApiError } from '../../src/shared/api/http'
function entries(value: Record<string, unknown>, prefix = ''): Record<string, string> {
  return Object.fromEntries(
    Object.entries(value).flatMap(([key, item]) =>
      typeof item === 'string'
        ? [[prefix + key, item]]
        : Object.entries(entries(item as Record<string, unknown>, prefix + key + '.')),
    ),
  )
}
describe('bilingual resources', () => {
  it('has matching keys and placeholders across all user messages', () => {
    const zh = entries(messages['zh-CN']),
      en = entries(messages.en)
    expect(Object.keys(zh).sort()).toEqual(Object.keys(en).sort())
    for (const key of Object.keys(zh))
      expect(zh[key].match(/\{[^}]+\}/g) || []).toEqual(en[key].match(/\{[^}]+\}/g) || [])
  })
})
describe('HTTP contract', () => {
  beforeEach(() => configureHttp({ authenticated: true, policy: '' }))
  afterEach(() => vi.unstubAllGlobals())
  it('sends CSRF on writes, keeps credentials same-origin, and never retries passwords', async () => {
    const fetch = vi.fn().mockResolvedValue({
      headers: new Headers(),
      ok: false,
      status: 401,
      json: async () => ({ code: 'INVALID_CREDENTIALS' }),
    })
    vi.stubGlobal('fetch', fetch)
    configureHttp({ csrf: 'test-token', locale: 'en' })
    await expect(
      api('/auth/login', 'POST', { loginName: 'synthetic', password: 'fixture-only' }),
    ).rejects.toBeInstanceOf(ApiError)
    expect(fetch).toHaveBeenCalledTimes(1)
    expect(fetch.mock.calls[0][1]).toMatchObject({
      credentials: 'same-origin',
      headers: { 'X-Idict-CSRF': 'test-token', 'Accept-Language': 'en' },
    })
  })
  it('invalidates the session only on UNAUTHENTICATED', async () => {
    const expired = vi.fn()
    configureHttp({ onExpired: expired })
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue({
        headers: new Headers(),
        ok: false,
        status: 401,
        json: async () => ({ code: 'UNAUTHENTICATED' }),
      }),
    )
    await expect(api('/auth/me')).rejects.toBeInstanceOf(ApiError)
    expect(expired).toHaveBeenCalledTimes(1)
  })
  it('preserves local timestamps without browser conversion', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue({
        headers: new Headers(),
        ok: true,
        json: async () => ({ data: { serverTime: '2026-11-06 09:30:00' } }),
      }),
    )
    expect(await api('/system')).toEqual({ serverTime: '2026-11-06 09:30:00' })
  })
  it('rejects stale responses after an account or permission generation changes', async () => {
    let finish!: (response: Response) => void
    configureHttp({ policy: 'old-policy' })
    vi.stubGlobal(
      'fetch',
      vi.fn().mockImplementation(
        () =>
          new Promise((resolve) => {
            finish = resolve
          }),
      ),
    )
    const pending = api('/catalog/search')
    configureHttp({ policy: 'new-policy' })
    finish(
      new Response(JSON.stringify({ data: { total: 99 } }), {
        headers: { 'X-Idict-Policy': 'old-policy' },
      }),
    )
    await expect(pending).rejects.toMatchObject({ detail: { code: 'AUTHORIZATION_CHANGED' } })
    configureHttp({ policy: '' })
  })
  it('uploads multipart images with CSRF without inventing a multipart boundary', async () => {
    configureHttp({ csrf: 'image-token', policy: '' })
    const fetch = vi.fn().mockResolvedValue(new Response(JSON.stringify({ data: { id: '17' } })))
    vi.stubGlobal('fetch', fetch)
    const form = new FormData()
    form.append('file', new Blob(['synthetic'], { type: 'image/png' }), 'fixture.png')
    expect(await api('/catalog/objects/3/attachments', 'POST', form)).toEqual({ id: '17' })
    expect(fetch.mock.calls[0][1].headers['Content-Type']).toBeUndefined()
    expect(fetch.mock.calls[0][1].headers['X-Idict-CSRF']).toBe('image-token')
    expect(fetch.mock.calls[0][1].body).toBe(form)
  })
})
