// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
export interface DdlReport {
  status: string
  objectCount: number
  exportedCount: number
  skippedCount: number
  warningCount: number
  issues: {
    object: string | null
    member: string | null
    code: string
    severity: string
    message: string
  }[]
}
export interface ExportJob {
  id: string
  format: 'XLSX' | 'DOCX' | 'PDF' | 'DDL'
  locale: string
  status: 'RUNNING' | 'SUCCESS' | 'SUCCESS_WITH_WARNINGS' | 'PARTIAL_SUCCESS' | 'FAILED' | 'INVALID'
  startedAt: string
  finishedAt: string | null
  expiresAt: string
  errorCode: string | null
  filename: string
  objectCount: number
  fileSizeBytes?: number | null
  ddl?: DdlReport | null
}
export function exportFileSize(bytes: number | null | undefined): string {
  if (bytes == null || !Number.isFinite(bytes) || bytes < 0) return ''
  const units = ['B', 'KB', 'MB', 'GB']
  let value = bytes,
    unit = 0
  while (value >= 1000 && unit < units.length - 1) {
    value /= 1000
    unit++
  }
  return `${Number(value.toFixed(unit === 0 ? 0 : 1))} ${units[unit]}`
}
export function exportSelection(sourceId: string, objectIds: string[], scope: string) {
  if (scope !== 'source' && scope !== 'selected') throw new Error('Invalid export scope')
  if (scope === 'selected') return { sourceId, objectIds: [...objectIds] }
  return { sourceId }
}
