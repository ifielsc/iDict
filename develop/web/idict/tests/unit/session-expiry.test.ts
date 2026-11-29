// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { api, configureHttp, expireSession, imageBlob } from '../../src/shared/api/http'
import { createPinia, setActivePinia } from 'pinia'
import { useAuth } from '../../src/modules/auth/public/session'

const expiredResponse = () =>
  new Response(JSON.stringify({ code: 'UNAUTHENTICATED' }), { status: 401 })
describe('session expiry coordination', () => {
  beforeEach(() => configureHttp({ authenticated: true, policy: '' }))
  afterEach(() => vi.unstubAllGlobals())
  it('notifies once for concurrent failures and stops polling requests until sign-in', async () => {
    const expired = vi.fn()
    configureHttp({ onExpired: expired })
    const fetch = vi.fn().mockImplementation(async () => expiredResponse())
    vi.stubGlobal('fetch', fetch)
    const results = await Promise.allSettled([api('/datasources'), api('/catalog/search')])
    expect(results.every((result) => result.status === 'rejected')).toBe(true)
    expect(expired).toHaveBeenCalledTimes(1)
    await expect(api('/datasources')).rejects.toMatchObject({ status: 401 })
    expect(fetch).toHaveBeenCalledTimes(2)
    configureHttp({ authenticated: true })
    await expect(api('/datasources')).rejects.toMatchObject({ status: 401 })
    expect(expired).toHaveBeenCalledTimes(2)
  })
  it('does not let a late old-session 401 invalidate a new sign-in', async () => {
    const expired = vi.fn()
    configureHttp({ onExpired: expired })
    let finish!: (response: Response) => void
    vi.stubGlobal(
      'fetch',
      vi.fn(() => new Promise<Response>((resolve) => (finish = resolve))),
    )
    const pending = api('/auth/session')
    expireSession()
    configureHttp({ authenticated: true })
    finish(expiredResponse())
    await expect(pending).rejects.toMatchObject({ detail: { code: 'AUTHORIZATION_CHANGED' } })
    expect(expired).toHaveBeenCalledTimes(1)
  })
  it('rejects an old session body that finishes parsing after expiry', async () => {
    let finish!: (body: unknown) => void
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue({
        ok: true,
        headers: new Headers(),
        json: () => new Promise((resolve) => (finish = resolve)),
      }),
    )
    const pending = api('/auth/session')
    await vi.waitFor(() => expect(finish).toBeTypeOf('function'))
    expireSession()
    finish({ data: { user: { id: 'old-session' } } })
    await expect(pending).rejects.toMatchObject({ status: 401 })
  })
  it('coordinates expiry when the session refresh returns a guest instead of a 401', async () => {
    setActivePinia(createPinia())
    const auth = useAuth()
    const expired = vi.fn(() => auth.clear())
    configureHttp({ onExpired: expired })
    const fetch = vi
      .fn()
      .mockResolvedValueOnce(
        new Response(
          JSON.stringify({
            data: { csrfToken: 'synthetic', user: { id: '1', policyVersion: 'test' } },
          }),
        ),
      )
      .mockResolvedValueOnce(
        new Response(JSON.stringify({ data: { csrfToken: 'guest', user: null } })),
      )
    vi.stubGlobal('fetch', fetch)
    await auth.initialize()
    expect(auth.user?.id).toBe('1')
    await auth.initialize()
    expect(auth.user).toBeNull()
    expect(expired).toHaveBeenCalledTimes(1)
  })
  it('rejects a JSON body completed after permission revocation', async () => {
    configureHttp({ policy: 'before' })
    let finish!: (body: unknown) => void
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue({
        ok: true,
        headers: new Headers({ 'X-Idict-Policy': 'before' }),
        json: () => new Promise((resolve) => (finish = resolve)),
      }),
    )
    const pending = api('/catalog/search')
    await vi.waitFor(() => expect(finish).toBeTypeOf('function'))
    configureHttp({ policy: 'after' })
    finish({ data: ['old'] })
    await expect(pending).rejects.toMatchObject({ detail: { code: 'AUTHORIZATION_CHANGED' } })
  })
  it('rejects an attachment completed after session expiry', async () => {
    let finish!: (body: Blob) => void
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue({
        ok: true,
        headers: new Headers(),
        blob: () => new Promise<Blob>((resolve) => (finish = resolve)),
      }),
    )
    const pending = imageBlob('/attachments/1')
    await vi.waitFor(() => expect(finish).toBeTypeOf('function'))
    expireSession()
    finish(new Blob(['synthetic']))
    await expect(pending).rejects.toMatchObject({ status: 401 })
  })
  it('does not restore a user from a refresh completed after logout', async () => {
    setActivePinia(createPinia())
    const auth = useAuth()
    let finish!: (body: unknown) => void
    vi.stubGlobal(
      'fetch',
      vi
        .fn()
        .mockResolvedValueOnce({
          ok: true,
          headers: new Headers(),
          json: () => new Promise((resolve) => (finish = resolve)),
        })
        .mockResolvedValueOnce(new Response(JSON.stringify({ data: null }))),
    )
    const refresh = auth.initialize()
    await vi.waitFor(() => expect(finish).toBeTypeOf('function'))
    await auth.logout()
    finish({ data: { csrfToken: 'old', user: { id: 'old', policyVersion: 'old' } } })
    await expect(refresh).rejects.toBeDefined()
    expect(auth.user).toBeNull()
  })
})
