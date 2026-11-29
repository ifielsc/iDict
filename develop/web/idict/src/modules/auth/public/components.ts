// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
export { default as LoginPage } from '../views/LoginPage.vue'
import { defineAsyncComponent } from 'vue'
export const AccountDrawer = defineAsyncComponent(() => import('../views/AccountDrawer.vue'))
export { default as CurrentUserMenu } from '../views/CurrentUserMenu.vue'
