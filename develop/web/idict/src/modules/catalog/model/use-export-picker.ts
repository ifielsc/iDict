// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
import { computed, ref, watch } from 'vue'
import { useQuery } from '@tanstack/vue-query'
import { api, type Page } from '../../../shared/api/http'

export interface PickObject {
  id: string
  sourceId: string
  sourceName: string
  schema: string
  objectName: string
  objectType: string
  comment: string | null
}

/** Selection is owned by one source/format; paging changes preserve other selected pages. */
export function useExportPicker(options: {
  sourceId: string
  format: () => string
  includeHidden: () => boolean
  enabled: () => boolean
}) {
  const selected = ref<string[]>([])
  const source = ref<string | null>(options.sourceId || null)
  const kind = ref<string | null>(null)
  const search = ref('')
  const page = ref(1)
  const query = useQuery({
    queryKey: computed(() => [
      'export-objects',
      source.value,
      kind.value,
      search.value,
      page.value,
      options.format(),
      options.includeHidden(),
    ]),
    queryFn: () =>
      api<Page<PickObject>>(
        '/exports/objects?' +
          new URLSearchParams({
            pageNo: String(page.value),
            pageSize: '20',
            format: options.format(),
            includeHidden: String(options.includeHidden()),
            keywords: search.value,
            sourceId: source.value || '',
            ...(kind.value ? { kind: kind.value } : {}),
          }),
      ),
    enabled: computed(() => options.enabled() && !!source.value),
  })
  watch([kind, search], () => {
    page.value = 1
  })
  watch(
    source,
    () => {
      selected.value = []
      page.value = 1
      kind.value = null
      search.value = ''
    },
    { flush: 'sync' },
  )
  watch(
    () => [options.format(), options.includeHidden()],
    () => {
      selected.value = []
      page.value = 1
    },
  )
  function updateSelection(keys: (string | number)[]) {
    const ids = new Set(
      query.data.value?.list.filter((row) => row.sourceId === source.value).map((row) => row.id) ||
        [],
    )
    selected.value = [
      ...selected.value.filter((id) => !ids.has(id)),
      ...keys.map(String).filter((id) => ids.has(id)),
    ]
  }
  return { selected, source, kind, search, page, query, updateSelection }
}
