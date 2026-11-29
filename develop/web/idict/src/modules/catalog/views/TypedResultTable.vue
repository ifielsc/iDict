<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import { computed, h } from 'vue'
import { useI18n } from 'vue-i18n'
import { NAlert, NTag, type DataTableColumns } from 'naive-ui'
import ViewportTable from '../../../shared/ui/ViewportTable.vue'
import OverflowText from '../../../shared/ui/OverflowText.vue'
import type { TypedResult } from '../model/samples'
const props = defineProps<{
  result: TypedResult
  labels?: Record<string, string>
  natural?: boolean
  ordinalLabel?: string
  emptyText?: string
  hideRowLimit?: boolean
  hideSizeLimit?: boolean
  singleLineHeader?: boolean
  queryHeaders?: boolean
}>()
const { t } = useI18n()
const columns = computed<DataTableColumns<TypedResult['rows'][number]>>(() => [
  {
    key: '__row',
    title: props.ordinalLabel || '#',
    width: props.ordinalLabel ? 52 : 44,
    minWidth: props.ordinalLabel ? 52 : 44,
    maxWidth: props.ordinalLabel ? 52 : 44,
    fixed: 'left',
    render: (_row, index) => index + 1,
  },
  ...props.result.columns.map((c, i) => ({
    key: String(i),
    title: () =>
      h('div', { class: 'result-column-heading' }, [
        h('strong', c.name),
        props.singleLineHeader
          ? null
          : props.queryHeaders
            ? c.fieldLabel
              ? h('small', c.fieldLabel)
              : null
            : h(
                'small',
                props.labels && c.name in props.labels
                  ? props.labels[c.name]
                  : t('sampleType.' + c.type),
              ),
      ]),
    align:
      ['INTEGER', 'DECIMAL', 'NUMBER'].includes(c.type) &&
      !/(?:^id$|_id$|code$|编号|编码)/i.test(c.name)
        ? ('right' as const)
        : ('left' as const),
    width:
      i === props.result.columns.length - 1
        ? undefined
        : /date|time|_at$/i.test(c.name)
          ? 180
          : /description|remark|notes/i.test(c.name)
            ? 240
            : Math.max(110, Math.min(190, c.name.length * 9 + 28)),
    minWidth: 110,
    ellipsis: props.ordinalLabel ? false : { tooltip: true },
    render: (row: TypedResult['rows'][number]) =>
      row[i]?.value === null
        ? h(NTag, { size: 'small', bordered: false }, { default: () => 'NULL' })
        : props.ordinalLabel
          ? h(OverflowText, {
              text:
                (row[i]?.value ?? '') +
                (row[i]?.truncated ? ' … [' + t('sample.cellTruncated') + ']' : ''),
            })
          : h(
              'span',
              { class: 'typed-cell' },
              (row[i]?.value ?? '') +
                (row[i]?.truncated ? ' … [' + t('sample.cellTruncated') + ']' : ''),
            ),
  })),
])
</script>
<template>
  <div class="typed-result" :class="{ 'single-line-header': singleLineHeader }">
    <NAlert
      v-if="
        result.truncated &&
        !(hideRowLimit && result.truncationReason === 'ROWS') &&
        !(hideSizeLimit && result.truncationReason === 'BYTES')
      "
      type="warning"
      :show-icon="false"
      >{{ t('sample.limit.' + result.truncationReason) }}</NAlert
    >
    <ViewportTable
      :natural="natural"
      :columns="columns"
      :data="result.rows"
      :scroll-x="
        columns.reduce(
          (sum, c) => sum + Number(c.width || ('minWidth' in c && c.minWidth) || 120),
          0,
        )
      "
      :bordered="false"
      ><template v-if="emptyText" #empty
        ><span class="sample-empty-message" role="status">{{ emptyText }}</span></template
      ></ViewportTable
    >
  </div>
</template>
<style scoped>
.typed-cell {
  white-space: pre-wrap;
  overflow-wrap: anywhere;
  font-family: var(--font-mono, monospace);
}
</style>
