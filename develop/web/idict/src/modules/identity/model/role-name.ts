// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
export function roleDisplayName(
  role: { code?: string; name?: string },
  t: (key: string) => string,
) {
  if (role.code === 'SYSTEM_ADMIN') return t('systemAdmin')
  if (role.code === 'VIEWER' && role.name === 'Viewer') return t('viewer')
  return role.name || role.code || ''
}
