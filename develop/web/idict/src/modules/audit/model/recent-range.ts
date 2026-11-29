// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT

/** Calendar arithmetic on server-local fields, without interpreting them as a browser instant. */
export function recentAuditRange(serverTime: string): [string, string] {
  const match = /^(\d{4})-(\d{2})-(\d{2})[ T]/.exec(serverTime)
  if (!match) throw new Error('Invalid server local date')
  const year = Number(match[1]),
    month = Number(match[2]),
    day = Number(match[3])
  const calendar = new Date(year, month - 1, day, 12)
  calendar.setDate(calendar.getDate() - 6)
  const start = [
    calendar.getFullYear(),
    String(calendar.getMonth() + 1).padStart(2, '0'),
    String(calendar.getDate()).padStart(2, '0'),
  ].join('-')
  return [start + ' 00:00:00', serverTime.slice(0, 10) + ' 23:59:59']
}
