// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
import { createRouter, createWebHistory } from 'vue-router'
import { loginLocation } from '../shared/browser/login-location'
import { useAuth } from '../modules/auth/public/session'
import { LoginPage } from '../modules/auth/public/components'
import WorkspaceLayout from './layouts/WorkspaceLayout.vue'
export const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/login', component: LoginPage },
    { path: '/', redirect: '/portal' },
    {
      path: '/admin',
      component: WorkspaceLayout,
      meta: { admin: true },
      children: [
        {
          path: 'search',
          component: () =>
            import('../modules/catalog/public/components').then((m) => m.CatalogWorkspace),
          props: { sourceId: '' },
        },
        {
          path: 'datasources',
          component: () =>
            import('../modules/datasource/public/components').then((m) => m.SourcesPage),
        },
        {
          path: 'catalog/:sourceId',
          component: () =>
            import('../modules/catalog/public/components').then((m) => m.CatalogWorkspace),
          props: true,
        },
        {
          path: '',
          component: () =>
            import('../modules/identity/public/components').then((m) => m.OverviewPage),
        },
        {
          path: 'audits',
          meta: { action: 'SYSTEM_MANAGE' },
          component: () => import('../modules/audit/public/components').then((m) => m.AuditPage),
        },
        {
          path: 'users',
          meta: { action: 'SYSTEM_MANAGE' },
          component: () =>
            import('../modules/identity/public/components').then((m) => m.IdentityPage),
          props: { kind: 'users' },
        },
        {
          path: 'roles',
          meta: { action: 'SYSTEM_MANAGE' },
          component: () =>
            import('../modules/identity/public/components').then((m) => m.IdentityPage),
          props: { kind: 'roles' },
        },
      ],
    },
    {
      path: '/portal',
      component: WorkspaceLayout,
      children: [
        {
          path: '',
          component: () =>
            import('../modules/catalog/public/components').then((m) => m.CatalogPage),
        },
      ],
    },
    { path: '/:pathMatch(.*)*', redirect: '/portal' },
  ],
})
router.beforeEach(async (to) => {
  const auth = useAuth()
  if (to.path === '/login') return true
  if (!auth.ready) {
    try {
      await auth.initialize()
    } catch {
      return loginLocation(to.fullPath)
    }
  }
  if (!auth.user) return loginLocation(to.fullPath)
  if (to.matched.some((r) => r.meta.admin) && !auth.user.managementActions.length) return '/portal'
  if (
    to.meta.action &&
    !auth.user.systemAdmin &&
    !auth.user.globalActions.includes(String(to.meta.action))
  )
    return '/portal'
  return true
})
router.beforeResolve(async (to) => {
  if (to.path === '/login' && to.query.logout === '1') {
    const auth = useAuth()
    if (auth.user) await auth.logout()
    // Finish this accepted navigation; redirecting here would ask draft guards a second time.
    return true
  }
  return true
})
