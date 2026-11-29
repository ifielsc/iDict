// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
import type { RuleCondition } from './contracts'

// Synthetic documentation examples only. Opening help never creates source data or rules.
export const campusRoomCondition: RuleCondition = {
  any: ['campus_building', 'campus_room', 'campus_room_overview'].map((value) => ({
    field: 'NAME',
    operator: 'EQUALS',
    value,
  })),
}
export const campusTextbookCondition: RuleCondition = {
  all: [
    {
      all: [
        { field: 'NAME', operator: 'STARTS_WITH', value: 'crs_' },
        { field: 'NAME', operator: 'ENDS_WITH', value: '_textbook' },
      ],
    },
    { not: { any: [{ field: 'NAME', operator: 'CONTAINS', value: '_tmp_' }] } },
  ],
}
export const campusSampleSql =
  'SELECT room_id, building_id, room_code, room_type, capacity\nFROM campus_demo.campus_room\nWHERE capacity >= ?\nORDER BY building_id ASC, room_code ASC, room_id ASC'

export function campusCommentExample(parseType: string, locale: string): string {
  const label = locale === 'en' ? 'Room type' : '房间类型'
  const remark =
    locale === 'en' ? '1=Classroom;2=Laboratory;3=Meeting room' : '1=普通教室；2=实验室；3=会议室'
  return parseType === 'BRACKET' ? `${label}(${remark})` : `${label}，${remark}`
}
