// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
import { describe, expect, it } from 'vitest'
import { highlightParts } from '../../src/shared/ui/highlight'

describe('literal search highlights', () => {
  const matches = (text: string, term: string) => {
    const parts = highlightParts(text, term)
    expect(parts.map((p) => p.text).join('')).toBe(text)
    return parts.filter((p) => p.matched).map((p) => p.text)
  }
  it('marks repeated Chinese and case-insensitive Latin terms without changing displayed text', () => {
    expect(matches('房间类型，普通房间', ' 房间 ')).toEqual(['房间', '房间'])
    expect(matches('ROOM_id / room_code', 'room')).toEqual(['ROOM', 'room'])
    expect(matches('room', '')).toEqual([])
    expect(matches('room', 'missing')).toEqual([])
  })
  it('treats punctuation and markup-like values as literal text', () => {
    expect(matches('room.* <img> [room]', '.*')).toEqual(['.*'])
    expect(matches('room.* <img> [room]', '<img>')).toEqual(['<img>'])
    expect(matches('room.* <img> [room]', '[room]')).toEqual(['[room]'])
  })
  it('keeps original offsets after expanded lowercase characters and preserves surrogate pairs', () => {
    expect(matches('İx ROOM 🏫room', 'room')).toEqual(['ROOM', 'room'])
    expect(matches('İx', 'i')).toEqual(['İ'])
    expect(matches('楼🏫宇 🏫', '🏫')).toEqual(['🏫', '🏫'])
  })
})
