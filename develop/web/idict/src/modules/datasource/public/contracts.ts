// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
export interface SourceDTO {
  actions: string[]
  id: string
  name: string
  enabled: boolean
  databaseType: string
  host: string
  port: number
  databaseName: string
  schemaName: string
  username: string
  credentialConfigured: boolean
  tls: boolean
  revision: string
  lastSyncAt: string | null
  objectCount: number
}
export interface SourceForm {
  name: string
  enabled: boolean
  databaseType: string
  host: string
  port: number | null
  databaseName: string
  schemaName: string
  username: string
  credentialAction: 'KEEP' | 'CLEAR' | 'REPLACE'
  password: string
  tls: boolean
}
export interface DeleteSummary {
  sourceId: string
  name: string
  revision: string
  confirmationToken: string
  counts: Record<string, number>
}
