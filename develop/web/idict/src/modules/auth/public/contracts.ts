// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
export interface CurrentUser {
  id: string
  displayName: string | null
  loginName: string
  locale: 'zh-CN' | 'en'
  policyVersion: string
  globalActions: string[]
  managementActions: string[]
  systemAdmin: boolean
  roleCodes: string[]
}
export interface SessionResponse {
  csrfToken: string
  user: CurrentUser | null
}
