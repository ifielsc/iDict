// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
import { describe, expect, it } from 'vitest'
import { ddlGroups, type DdlReport } from '../../src/modules/catalog/model/exports'

describe('compatible DDL diagnostic grouping', () => {
  it('retains every parameter and location from older reports without changing severity', () => {
    const issues = [16, 80].map((n, i) => ({
      object: 'campus_building',
      member: `name_${i}`,
      code: 'TYPE_LENGTH_SEMANTICS',
      severity: 'WARNING',
      message: 'length',
      sourceType: `varchar(${n})`,
      targetType: `NVARCHAR2(${n})`,
    }))
    const report: DdlReport = {
      status: 'SUCCESS_WITH_WARNINGS',
      objectCount: 1,
      exportedCount: 1,
      skippedCount: 0,
      warningCount: 2,
      issues,
    }
    const groups = ddlGroups(report)
    expect(groups).toHaveLength(1)
    expect(groups[0]?.issues).toEqual(issues)
    expect(groups[0]?.severity).toBe('WARNING')
    expect(issues).toHaveLength(2)
  })
  it('does not combine different losses or hide errors in the same type family', () => {
    const issue = {
      object: 'campus_building',
      member: 'area',
      code: 'TYPE_SCALE_REDUCED',
      severity: 'WARNING',
      message: 'scale',
      sourceType: 'NUMBER(38,35)',
      targetType: 'DECIMAL(34,30)',
    }
    const report: DdlReport = {
      status: 'PARTIAL_SUCCESS',
      objectCount: 2,
      exportedCount: 1,
      skippedCount: 1,
      warningCount: 2,
      issues: [issue, { ...issue, code: 'TYPE_APPROXIMATE' }, { ...issue, severity: 'ERROR' }],
    }
    expect(ddlGroups(report)).toHaveLength(3)
    const groups = [{ ...ddlGroups(report)[0]!, severity: 'INFO' }]
    expect(ddlGroups({ ...report, groups })).toEqual(groups)
  })
})
