// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
import type { RuleCondition } from './contracts'
export interface TypedResult {
  columns: { name: string; type: string; fieldLabel?: string | null }[]
  rows: { type: string; value: string | null; truncated: boolean }[][]
  truncated: boolean
  truncationReason: string | null
  elapsedMillis: number
}
export interface Sample {
  status: string
  sampledAt: string | null
  result: TypedResult | null
  errorCode: string | null
}
export interface SampleConfig {
  accountMode: 'INHERIT' | 'SEPARATE' | 'RECONFIGURE'
  storeType: string
  databaseType: string
  host: string
  port: number
  databaseName: string
  schemaName: string | null
  structureUsername: string
  username: string | null
  tls: boolean
  credentialConfigured: boolean
  revision: string | null
  sourceRevision: string
}
export interface QueryParameter {
  type: string
  value: string | null
}
export interface SampleAction {
  rowLimit: number
  columns: string[]
  filters: { column: string; operator: string; value: QueryParameter | null }[]
  orderBy: { column: string; descending: boolean }[]
  method: string
  customSql: string | null
  parameters: QueryParameter[]
  masks: Record<string, string>
}
export interface SampleRule {
  id: string
  name: string
  priority: number
  enabled: boolean
  condition: RuleCondition | null
  action: SampleAction
  revision: string
}
export interface SamplePreview {
  revision: string
  matches: {
    objectId: string
    objectName: string
    ruleId: string | null
    ruleName: string | null
    state: string
  }[]
}
export interface Schedule {
  id: string
  taskType: string
  cron: string
  enabled: boolean
  nextRunAt: string | null
  revision: string
}
