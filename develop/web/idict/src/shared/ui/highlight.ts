// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
export interface TextPart {
  text: string
  matched: boolean
}

/** Literal, case-insensitive matching, preserving original text and code points. */
export function highlightParts(text: string, term = ''): TextPart[] {
  const needle = term.trim().toLocaleLowerCase()
  if (!needle) return [{ text, matched: false }]
  const folded = text.toLocaleLowerCase()
  if (!folded.includes(needle)) return [{ text, matched: false }]
  // Lowercasing can expand a character (e.g. İ). Map folded offsets back to the
  // original string instead of slicing it with potentially shifted indices.
  const starts: number[] = [],
    ends: number[] = []
  let offset = 0
  for (const character of text) {
    for (let i = 0; i < character.toLocaleLowerCase().length; i++) {
      starts.push(offset)
      ends.push(offset + character.length)
    }
    offset += character.length
  }
  const parts: TextPart[] = []
  let cursor = 0,
    from = 0
  while (from < folded.length) {
    const found = folded.indexOf(needle, from)
    if (found < 0) break
    const start = starts[found]!,
      end = ends[found + needle.length - 1]!
    if (start >= cursor) {
      if (start > cursor) parts.push({ text: text.slice(cursor, start), matched: false })
      parts.push({ text: text.slice(start, end), matched: true })
      cursor = end
    }
    from = found + needle.length
  }
  if (cursor < text.length || !parts.length)
    parts.push({ text: text.slice(cursor), matched: false })
  return parts
}
