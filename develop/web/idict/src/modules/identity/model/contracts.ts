// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
export interface IdentityRow {
  id: string
  displayName?: string | null
  department?: string | null
  phone?: string | null
  email?: string | null
  remark?: string | null
  loginName?: string
  code?: string
  name?: string
  enabled: boolean
  locale?: 'zh-CN' | 'en'
  roleIds?: string[]
  systemAdmin?: boolean
  revision: string
  createdAt: string
  updatedAt: string
}
export interface SystemInfo {
  version: string
  platformDatabase: string
  serverTime: string
  catalogAvailable: boolean
}
