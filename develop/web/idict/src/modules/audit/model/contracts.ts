// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
export interface AuditEntry {
  id: string
  actorId: string | null
  actorName: string | null
  action: string
  targetType: string | null
  targetId: string | null
  targetName: string | null
  sourceId: string | null
  sourceName: string | null
  occurredAt: string
  resultCode: string
  summary: string | null
  traceId: string | null
  targetKind: string
  resultGroup: string
}
