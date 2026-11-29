// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
import type { HTMLAttributes } from 'vue'
export function tabProps(selected?: boolean): HTMLAttributes {
  return {
    role: 'tab',
    tabindex: selected === false ? -1 : 0,
    'aria-selected': selected,
    onKeydown(event: KeyboardEvent) {
      const current = event.currentTarget as HTMLElement
      if (event.key === 'Enter' || event.key === ' ') {
        event.preventDefault()
        current.click()
        return
      }
      if (!['ArrowLeft', 'ArrowRight', 'Home', 'End'].includes(event.key)) return
      const tabs = Array.from(
        current.closest('.n-tabs-nav')?.querySelectorAll<HTMLElement>('[role="tab"]') || [],
      ).filter((el) => el.getClientRects().length > 0)
      const index = tabs.indexOf(current)
      if (index < 0) return
      event.preventDefault()
      const next =
        event.key === 'Home'
          ? 0
          : event.key === 'End'
            ? tabs.length - 1
            : (index + (event.key === 'ArrowRight' ? 1 : -1) + tabs.length) % tabs.length
      tabs[next]?.focus()
      tabs[next]?.click()
    },
  }
}
