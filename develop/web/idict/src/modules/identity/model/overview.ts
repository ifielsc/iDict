// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
export interface OverviewSource {
  id: string
  name: string
  uncategorizedCount: number
}
export interface OverviewTask {
  id: string
  sourceId: string
  sourceName: string
  taskType: string
  status: string
  finishedAt: string | null
}
export interface Overview {
  sourceCount: number
  tableCount: number
  viewCount: number
  fieldCount: number
  sampledObjectCount: number
  sampleEligibleCount: number
  uncategorizedCount: number
  sources: OverviewSource[]
  recentTasks: OverviewTask[]
  attentionTasks: OverviewTask[]
}
