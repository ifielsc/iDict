// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
import { defineStore } from 'pinia'
import { ref } from 'vue'
import { clearRecentObjects } from '../../../shared/browser/recent-objects'
import { api, configureHttp, expireSession, invalidateSession } from '../../../shared/api/http'
import type { CurrentUser, SessionResponse } from './contracts'
export const useAuth = defineStore('auth', () => {
  const user = ref<CurrentUser | null>(null)
  const ready = ref(false)
  let revision = 0
  let transitioning = false
  function accept(session: SessionResponse) {
    const lostSession = !!user.value && !session.user
    if (user.value?.id && user.value.id !== session.user?.id) clearRecentObjects(user.value.id)
    user.value = session.user
    configureHttp({
      csrf: session.csrfToken,
      policy: session.user?.policyVersion || '',
      authenticated: !!session.user,
    })
    ready.value = true
    if (lostSession) expireSession()
  }
  async function initialize() {
    if (transitioning) return
    const started = revision
    const session = await api<SessionResponse>('/auth/session')
    if (started === revision) accept(session)
  }
  async function login(loginName: string, password: string) {
    const started = ++revision
    transitioning = true
    invalidateSession()
    try {
      const session = await api<SessionResponse>('/auth/login', 'POST', { loginName, password })
      if (started === revision) accept(session)
    } finally {
      if (started === revision) transitioning = false
    }
  }
  async function logout() {
    const started = ++revision
    transitioning = true
    invalidateSession()
    try {
      await api('/auth/logout', 'POST')
      if (started === revision) clear()
    } finally {
      if (started === revision) transitioning = false
    }
  }
  function clear() {
    clearRecentObjects(user.value?.id)
    revision++
    transitioning = false
    invalidateSession()
    user.value = null
    ready.value = false
    configureHttp({ csrf: '', policy: '' })
  }
  return { user, ready, initialize, login, logout, clear }
})
