// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
import { describe, expect, it, vi } from 'vitest'
import { effectScope, nextTick, reactive, ref } from 'vue'
import { recentAuditRange } from '../../src/modules/audit/model/recent-range'

const result = ref({
  list: [
    { id: '1', sourceId: '7' },
    { id: '2', sourceId: '7' },
    { id: '3', sourceId: '8' },
  ],
})
vi.mock('@tanstack/vue-query', () => ({ useQuery: () => ({ data: result }) }))
import { useExportPicker } from '../../src/modules/catalog/model/use-export-picker'

describe('optimization behavior', () => {
  it('keeps server calendar days across month and year boundaries', () => {
    expect(recentAuditRange('2024-03-02 03:04:05')).toEqual([
      '2024-02-25 00:00:00',
      '2024-03-02 23:59:59',
    ])
    expect(recentAuditRange('2026-01-02T23:59:00')).toEqual([
      '2025-12-27 00:00:00',
      '2026-01-02 23:59:59',
    ])
  })
  it('preserves selection across pages but clears it when source or format changes', async () => {
    const scope = effectScope()
    const draft = reactive({ format: 'XLSX', hidden: false })
    const picker = scope.run(() =>
      useExportPicker({
        sourceId: '7',
        format: () => draft.format,
        includeHidden: () => draft.hidden,
        enabled: () => true,
      }),
    )!
    try {
      picker.selected.value = ['99']
      picker.updateSelection(['1', '3'])
      expect(picker.selected.value).toEqual(['99', '1'])
      picker.page.value = 2
      await nextTick()
      expect(picker.selected.value).toEqual(['99', '1'])
      draft.format = 'DDL'
      await nextTick()
      expect(picker.selected.value).toEqual([])
      expect(picker.page.value).toBe(1)
      picker.selected.value = ['1']
      picker.search.value = 'room'
      picker.source.value = '8'
      expect(picker.selected.value).toEqual([])
      expect(picker.search.value).toBe('')
      picker.updateSelection(['1', '3'])
      expect(picker.selected.value).toEqual(['3'])
    } finally {
      scope.stop()
    }
  })
})
