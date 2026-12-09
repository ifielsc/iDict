// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
import { createApp, watch } from 'vue'
import { createPinia } from 'pinia'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import App from './App.vue'
import { router } from './router'
import { i18n } from '../shared/i18n'
import { usePreferences } from '../shared/preferences/store'
import { useAuth } from '../modules/auth/public/session'
import { api, configureHttp } from '../shared/api/http'
import './styles.css'
import './refinement.css'
import './compact.css'
import './identity.css'
import './shell.css'
import './portal.css'
import { palettes } from '../shared/ui/theme'
const app = createApp(App)
app.use(createPinia())
const preferences = usePreferences(),
  auth = useAuth()
const queryClient = new QueryClient({
  defaultOptions: {
    queries: { retry: false, refetchOnWindowFocus: false },
    mutations: { retry: false },
  },
})
watch(
  () => auth.user?.id,
  () => queryClient.clear(),
)
let refreshing = false
async function refreshPermissions() {
  if (!auth.user || refreshing) return
  refreshing = true
  try {
    await auth.initialize()
  } catch {
    /* Subsequent requests remain server-authorized. */
  } finally {
    refreshing = false
  }
}
watch(
  () => auth.user?.policyVersion,
  (value, previous) => {
    if (previous && value !== previous) {
      window.dispatchEvent(new Event('idict:permissions-changed'))
      void queryClient.resetQueries()
    }
  },
)
window.setInterval(() => {
  if (!document.hidden) void refreshPermissions()
}, 2000)
window.addEventListener('focus', () => {
  void refreshPermissions()
})
configureHttp({
  onPolicyChanged: () => {
    void refreshPermissions()
  },
  onExpired: () => {
    auth.clear()
    queryClient.clear()
    void router.replace({ path: '/login', query: { redirect: router.currentRoute.value.fullPath } })
  },
})
watch(
  () => preferences.locale,
  (value) => {
    i18n.global.locale.value = value
    document.documentElement.lang = value
    configureHttp({ locale: value })
  },
  { immediate: true },
)
watch(
  () => preferences.locale,
  async (value) => {
    if (!auth.user) return
    try {
      await api('/auth/preferences', 'PUT', { locale: value })
      if (auth.user) auth.user.locale = value
    } catch (e) {
      window.dispatchEvent(new CustomEvent('idict:preference-error', { detail: e }))
    }
  },
)
watch(
  () => preferences.dark,
  (value) => {
    document.documentElement.dataset.theme = value ? 'dark' : 'light'
    for (const [key, color] of Object.entries(palettes[value ? 'dark' : 'light']))
      document.documentElement.style.setProperty('--' + key, color)
  },
  { immediate: true },
)
app.use(VueQueryPlugin, { queryClient }).use(i18n).use(router).mount('#app')
