// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
export function validPassword(value: string) {
  return value.length >= 12 && new TextEncoder().encode(value).length <= 72
}
export function validEmail(value: string) {
  return !value.trim() || /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(value.trim())
}
export interface ProfileDraft {
  displayName: string
  department: string
  phone: string
  email: string
  remark: string
}
