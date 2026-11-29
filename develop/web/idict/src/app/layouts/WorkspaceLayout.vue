<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import { computed, ref, onMounted, onBeforeUnmount, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { NAlert, NButton } from 'naive-ui'
import { useAuth } from '../../modules/auth/public/session'
import { CurrentUserMenu, AccountDrawer } from '../../modules/auth/public/components'
import AppIcon from '../../shared/ui/AppIcon.vue'
import BrandMark from '../../shared/ui/BrandMark.vue'
import PreferencesControl from '../../shared/ui/PreferencesControl.vue'
import ErrorNotice from '../../shared/ui/ErrorNotice.vue'
const auth = useAuth(),
  route = useRoute(),
  router = useRouter(),
  { t } = useI18n()
const accountOpen = ref(false)
const accountDrawer = ref<InstanceType<typeof AccountDrawer> | null>(null)
const admin = computed(() => route.path.startsWith('/admin'))
const displayName = computed(() => auth.user?.displayName || auth.user?.loginName || '')
const pageTitle = computed(() => {
  if (!admin.value) return t('catalogSpace')
  if (route.path.startsWith('/admin/audits')) return t('audit.title')
  if (route.path.startsWith('/admin/users')) return t('users')
  if (route.path.startsWith('/admin/roles')) return t('roles')
  if (route.path.startsWith('/admin/datasources')) return t('source.title')
  if (route.path.startsWith('/admin/search') || route.path.startsWith('/admin/catalog/'))
    return t('knowledge.openSearch')
  return t('overview')
})
const tabletQuery = window.matchMedia('(max-width: 900px)')
const mobileQuery = window.matchMedia('(max-width: 640px)')
const collapsed = ref(tabletQuery.matches),
  mobile = ref(mobileQuery.matches),
  mobileOpen = ref(false)
const navigationButton = ref<HTMLButtonElement | null>(null)
const tabletChanged = () => {
  collapsed.value = tabletQuery.matches
}
const mobileChanged = () => {
  mobile.value = mobileQuery.matches
  mobileOpen.value = false
}
function closeMobile() {
  mobileOpen.value = false
  navigationButton.value?.focus()
}
function navigationKey(event: KeyboardEvent) {
  if (event.key === 'Escape' && mobileOpen.value) closeMobile()
}
watch(
  () => route.fullPath,
  () => {
    mobileOpen.value = false
  },
)
watch(
  () => auth.user?.id,
  (value) => {
    if (!value) accountOpen.value = false
  },
)
const error = ref<unknown>(null),
  busy = ref(false)
async function accountAction(value: 'password' | 'logout') {
  if (value === 'password') {
    accountOpen.value = true
    return
  }
  if (busy.value) return
  busy.value = true
  try {
    // End the session only after all mounted draft guards have accepted leaving.
    await router.push({ path: '/login', query: auth.user ? { logout: '1' } : {} })
  } catch (e) {
    error.value = e
  } finally {
    busy.value = false
  }
}
const accountRequest = (event: Event) => {
  if ((event as CustomEvent).detail === 'password') void accountAction('password')
}
const preferenceError = (event: Event) => {
  error.value = (event as CustomEvent).detail
}
onMounted(() => {
  window.addEventListener('idict:preference-error', preferenceError)
  window.addEventListener('idict:account-open', accountRequest)
  window.addEventListener('keydown', navigationKey)
  tabletQuery.addEventListener('change', tabletChanged)
  mobileQuery.addEventListener('change', mobileChanged)
})
onBeforeUnmount(() => {
  window.removeEventListener('idict:preference-error', preferenceError)
  window.removeEventListener('idict:account-open', accountRequest)
  window.removeEventListener('keydown', navigationKey)
  tabletQuery.removeEventListener('change', tabletChanged)
  mobileQuery.removeEventListener('change', mobileChanged)
})
</script>
<template>
  <div
    :class="[
      'workspace',
      { 'portal-workspace': !admin, 'is-collapsed': collapsed, 'mobile-open': mobileOpen },
    ]"
  >
    <header class="workspace-header">
      <button
        v-if="admin"
        ref="navigationButton"
        type="button"
        class="mobile-navigation-toggle"
        :aria-label="t('visual.navigation')"
        :aria-expanded="mobileOpen"
        aria-controls="workspace-sidebar"
        @click="mobileOpen = !mobileOpen"
      >
        <AppIcon name="menu" />
      </button>
      <RouterLink v-if="!admin" to="/portal" class="portal-brand"
        ><BrandMark /><span class="portal-brand-caption">{{ t('catalogSpace') }}</span></RouterLink
      >
      <div v-if="!admin" id="portal-search-slot" />
      <nav v-if="admin" class="workspace-breadcrumb" :aria-label="t('identity.breadcrumb')">
        <RouterLink :to="admin ? '/admin' : '/portal'">{{ t('identity.home') }}</RouterLink>
        <AppIcon name="chevron" /><strong aria-current="page">{{ pageTitle }}</strong>
      </nav>
      <div class="header-actions">
        <NButton
          v-if="!admin && auth.user?.managementActions.length"
          class="admin-entry"
          quaternary
          size="small"
          :title="t('openAdmin')"
          :aria-label="t('openAdmin')"
          @click="router.push('/admin')"
        >
          <span class="admin-entry-label">{{ t('visual.adminEntry') }}</span
          ><AppIcon name="settings" />
        </NButton>
        <PreferencesControl />
        <CurrentUserMenu
          v-if="auth.user"
          :busy="busy || accountDrawer?.busy"
          @select="accountAction"
        />
        <NButton v-else quaternary size="small" @click="router.push('/login')">{{
          t('signIn')
        }}</NButton>
      </div>
    </header>
    <button
      v-if="admin && mobileOpen"
      class="sidebar-backdrop"
      :aria-label="t('identity.collapseNavigation')"
      @click="closeMobile"
    />
    <aside
      v-if="admin"
      id="workspace-sidebar"
      class="sidebar"
      :inert="mobile && !mobileOpen"
      :aria-label="t('visual.navigationLabel')"
    >
      <RouterLink
        to="/admin"
        class="workspace-brand"
        :aria-label="'iDict · ' + t('identity.platformName')"
      >
        <BrandMark :compact="collapsed && !mobile" :subtitle="t('identity.platformName')" />
      </RouterLink>
      <nav class="sidebar-navigation" :aria-label="t('visual.navigationLabel')">
        <RouterLink
          to="/admin"
          :aria-label="t('overview')"
          :title="t('overview')"
          :class="{ active: route.path === '/admin' }"
        >
          <AppIcon name="home" /><span class="nav-label">{{ t('overview') }}</span></RouterLink
        >
        <RouterLink
          v-if="auth.user?.managementActions.includes('SYSTEM_MANAGE')"
          to="/admin/datasources"
          :aria-label="t('source.title')"
          :title="t('source.title')"
          active-class="active"
        >
          <AppIcon name="database" /><span class="nav-label">{{
            t('source.title')
          }}</span></RouterLink
        >
        <RouterLink
          to="/admin/search"
          :aria-label="t('knowledge.openSearch')"
          :title="t('knowledge.openSearch')"
          :class="{
            active: route.path === '/admin/search' || route.path.startsWith('/admin/catalog/'),
          }"
        >
          <AppIcon name="book" /><span class="nav-label">{{
            t('knowledge.openSearch')
          }}</span></RouterLink
        >
        <div v-if="auth.user?.globalActions.includes('SYSTEM_MANAGE')" class="nav-caption">
          {{ t('accessManagement') }}
        </div>
        <RouterLink
          v-if="auth.user?.globalActions.includes('SYSTEM_MANAGE')"
          to="/admin/users"
          :aria-label="t('users')"
          :title="t('users')"
          active-class="active"
        >
          <AppIcon name="users" /><span class="nav-label">{{ t('users') }}</span></RouterLink
        >
        <RouterLink
          v-if="auth.user?.globalActions.includes('SYSTEM_MANAGE')"
          to="/admin/roles"
          :aria-label="t('roles')"
          :title="t('roles')"
          active-class="active"
        >
          <AppIcon name="shield" /><span class="nav-label">{{ t('roles') }}</span></RouterLink
        >
        <RouterLink
          v-if="auth.user?.globalActions.includes('SYSTEM_MANAGE')"
          to="/admin/audits"
          :aria-label="t('audit.title')"
          :title="t('audit.title')"
          active-class="active"
          ><AppIcon name="audit" /><span class="nav-label">{{ t('audit.title') }}</span></RouterLink
        >
      </nav>
      <div class="sidebar-bottom">
        <RouterLink
          to="/portal"
          class="dictionary-entry"
          :title="t('openCatalog')"
          :aria-label="t('openCatalog')"
          ><AppIcon name="book-open-text" /><span class="nav-label">{{
            t('openCatalog')
          }}</span></RouterLink
        >
        <div class="sidebar-user-row">
          <div class="sidebar-user" :title="displayName + ' · ' + (auth.user?.loginName || '')">
            <AppIcon name="user-circle" /><span class="sidebar-user-label"
              ><strong>{{ displayName }}</strong
              ><span>{{ auth.user?.loginName }}</span></span
            >
          </div>
          <button
            type="button"
            class="sidebar-toggle"
            :aria-label="
              t(mobile || !collapsed ? 'identity.collapseNavigation' : 'identity.expandNavigation')
            "
            :aria-expanded="mobile ? mobileOpen : !collapsed"
            @click="mobile ? closeMobile() : (collapsed = !collapsed)"
          >
            <AppIcon :name="!mobile && collapsed ? 'expand' : 'collapse'" />
          </button>
        </div>
      </div>
    </aside>
    <main class="workspace-main" :inert="mobileOpen">
      <NAlert v-if="!auth.user" type="warning" role="alert" :show-icon="false"
        >{{ t('sessionDraftHint') }}
        <NButton text type="primary" @click="router.push('/login')">{{
          t('signIn')
        }}</NButton></NAlert
      >
      <ErrorNotice :error="error" /><RouterView />
      <AccountDrawer
        v-if="accountOpen && auth.user"
        ref="accountDrawer"
        @close="accountOpen = false"
      />
    </main>
  </div>
</template>
