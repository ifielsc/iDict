// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
import { defineStore } from 'pinia'
import type { SearchTarget } from './portal'

export const usePortalState = defineStore('portal-browser', {
  state: () => ({
    account: '',
    sourceId: '',
    selectedId: null as string | null,
    categoryId: null as string | null,
    search: '',
    keywords: '',
    scope: 'current' as 'current' | 'all',
    target: 'ALL' as SearchTarget,
    page: 1,
    pageSize: 20,
    tab: 'basic',
  }),
})
