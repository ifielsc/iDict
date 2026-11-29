// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
const hooks = vi.hoisted(() => ({
  unmount: vi.fn(),
  leave: vi.fn(),
  update: vi.fn(),
  warning: vi.fn(),
  destroy: vi.fn(),
}))
vi.mock('vue', () => ({ onBeforeUnmount: hooks.unmount }))
vi.mock('vue-router', () => ({
  onBeforeRouteLeave: hooks.leave,
  onBeforeRouteUpdate: hooks.update,
}))
vi.mock('vue-i18n', () => ({ useI18n: () => ({ t: (key: string) => key }) }))
vi.mock('naive-ui', () => ({ useDialog: () => ({ warning: hooks.warning }) }))
import { useDraftGuard } from '../../src/shared/forms/use-draft-guard'

describe('draft leave confirmation', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    vi.stubGlobal('window', { addEventListener: vi.fn(), removeEventListener: vi.fn() })
    hooks.warning.mockReturnValue({ destroy: hooks.destroy })
  })
  afterEach(() => vi.unstubAllGlobals())
  it('shares one pending decision across buttons and overlapping navigations', async () => {
    const confirm = useDraftGuard(() => true)
    const first = confirm()
    expect(hooks.leave.mock.calls[0][0]()).toBe(first)
    expect(hooks.update.mock.calls[0][0]()).toBe(first)
    expect(hooks.warning).toHaveBeenCalledTimes(1)
    hooks.warning.mock.calls[0][0].onNegativeClick()
    await expect(first).resolves.toBe(false)
    expect(hooks.destroy).toHaveBeenCalledTimes(1)
    const next = confirm()
    expect(hooks.warning).toHaveBeenCalledTimes(2)
    hooks.warning.mock.calls[1][0].onPositiveClick()
    await expect(next).resolves.toBe(true)
  })
  it('cleans up a pending dialog when its owning page unmounts', async () => {
    const confirm = useDraftGuard(() => true)
    const pending = confirm()
    hooks.unmount.mock.calls[0][0]()
    await expect(pending).resolves.toBe(false)
    expect(hooks.destroy).toHaveBeenCalledTimes(1)
    expect(window.removeEventListener).toHaveBeenCalledWith('beforeunload', expect.any(Function))
  })
  it('treats Escape as keeping the draft and leaves clean forms immediately', async () => {
    const confirm = useDraftGuard(() => true)
    const pending = confirm()
    hooks.warning.mock.calls[0][0].onEsc()
    await expect(pending).resolves.toBe(false)
    await expect(useDraftGuard(() => false)()).resolves.toBe(true)
    expect(hooks.warning).toHaveBeenCalledTimes(1)
  })
})
