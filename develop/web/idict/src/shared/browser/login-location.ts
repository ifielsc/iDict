// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
export function internalDestination(value: unknown): string | undefined {
  return typeof value === 'string' &&
    /^\/(?:portal|admin)(?:[/?#]|$)/.test(value) &&
    !/[\\\r\n]/.test(value)
    ? value
    : undefined
}
export function loginLocation(path: string) {
  const redirect = internalDestination(path)
  return { path: '/login', query: redirect ? { redirect } : {} }
}
