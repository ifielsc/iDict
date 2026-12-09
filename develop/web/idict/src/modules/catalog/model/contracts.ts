// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
export interface ObjectSummary {
  id: string
  sourceId: string
  resourceKey: string
  catalog: string | null
  schema: string | null
  objectType: string
  objectName: string
  routineSignature: string | null
  effectiveComment: string | null
  sourceComment: string | null
  definitionStatus: string
  updatedAt: string
}
export interface Locator {
  catalog: string | null
  schema: string | null
  objectType: string
  objectName: string
  routineSignature: string | null
}
export interface Column {
  name: string
  ordinal: number
  rawType: string
  displayType?: string
  normalizedType: string
  length: number | null
  precision: number | null
  scale: number | null
  nullable: boolean | null
  defaultExpr: string | null
  identityExpr: string | null
  comment: string | null
  properties: Record<string, string>
}
export interface Constraint {
  name: string | null
  kind: string
  expression: string | null
  reference: Locator | null
  updateRule: string | null
  deleteRule: string | null
  columns: { ordinal: number; columnName: string; referencedColumnName: string | null }[]
}
export interface Index {
  name: string
  uniqueFlag: boolean
  method: string | null
  predicate: string | null
  properties: Record<string, string>
  columns: {
    ordinal: number
    columnName: string | null
    expression: string | null
    direction: string | null
    includedFlag: boolean
  }[]
}
export interface Parameter {
  ordinal: number
  name: string | null
  mode: string
  rawType: string | null
  defaultExpr: string | null
}
export interface Note {
  fieldLabel: string | null
  fieldRemark: string | null
  sourceComment: string | null
  parseStatus: string | null
  sourceFieldLabel: string | null
  sourceFieldRemark: string | null
  columnKey: string | null
  commentMode: 'INHERIT' | 'OVERRIDE'
  commentOverride: string | null
  effectiveComment: string | null
  description: string
  updateFrequency: string | null
  businessUpdatedAt: string | null
  visibleToUsers: boolean | null
  revision: string | null
  editedAt: string | null
}
export interface Attachment {
  id: string
  mimeType: string
  sizeBytes: number
  originalName: string
  createdAt: string
}
export interface CatalogSource {
  id: string
  name: string
  databaseType: string
  schemaKey: string
  enabled: boolean
  objectCount: number
  actions: string[]
}
export interface Category {
  id: string | null
  parentId: string | null
  name: string | null
  sortOrder: number
  revision: string | null
  objectCount: number
}
export interface Rule {
  id: string
  name: string
  priority: number
  enabled: boolean
  condition: RuleCondition
  categoryId: string
  revision: string
}
export interface RuleCondition {
  all?: RuleCondition[] | null
  any?: RuleCondition[] | null
  not?: RuleCondition | null
  field?: string | null
  operator?: string | null
  value?: string | null
}
export interface RulePreview {
  revision: string
  matches: {
    objectId: string
    objectName: string
    categoryId: string | null
    origin: string
    ruleId: string | null
    previousCategoryId: string | null
  }[]
}
export interface ObjectDetail {
  note: Note
  columnNotes: Record<string, Note>
  attachments: Attachment[]
  category: { categoryId: string | null; origin: string; revision: string | null }
  actions: string[]
  summary: ObjectSummary
  structure: {
    identity: Locator
    comment: string | null
    definition: string | null
    definitionStatus: string
    properties: Record<string, string>
    columns: Column[]
    constraints: Constraint[]
    indexes: Index[]
    parameters: Parameter[]
    dependencies: { referencedLocator: string; kind: string }[]
  }
}
export interface Task {
  taskType: string
  triggerType: string
  id: string
  sourceId: string
  status: string
  startedAt: string
  finishedAt: string | null
  totalCount: number
  successCount: number
  failureCount: number
  addedCount: number
  changedCount: number
  deletedCount: number
  errorCode: string | null
  warningCode: string | null
}
export interface Difference {
  resourceKey: string
  objectType: string
  objectName: string
  change: string
  changedParts: string[]
}
