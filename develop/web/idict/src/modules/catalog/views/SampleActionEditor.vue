<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import { computed, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { useQuery } from '@tanstack/vue-query'
import { NButton, NFormItem, NInput, NSelect } from 'naive-ui'
import { api, type Page } from '../../../shared/api/http'
import type { ObjectSummary, ObjectDetail } from '../model/contracts'
import type { SampleAction, QueryParameter } from '../model/samples'
const props = defineProps<{ sourceId: string; method: string; disabled?: boolean }>()
const columns = defineModel<string>('columns', { required: true }),
  filters = defineModel<string>('filters', { required: true }),
  orderBy = defineModel<string>('orderBy', { required: true }),
  masks = defineModel<string>('masks', { required: true }),
  parameters = defineModel<string>('parameters', { required: true })
const { t } = useI18n(),
  reference = ref<string | null>(null),
  search = ref('')
const objects = useQuery({
  queryKey: computed(() => ['sample-rule-objects', props.sourceId, search.value]),
  queryFn: () =>
    api<Page<ObjectSummary>>(
      '/catalog/search?' +
        new URLSearchParams({
          sourceId: props.sourceId,
          keywords: search.value,
          pageSize: '100',
          pageNo: '1',
        }),
    ),
})
const detail = useQuery({
  queryKey: computed(() => ['object', reference.value]),
  queryFn: () => api<ObjectDetail>('/catalog/objects/' + reference.value),
  enabled: computed(() => !!reference.value),
})
const fields = computed(() =>
  (detail.data.value?.structure.columns || []).map((c) => ({ value: c.name, label: c.name })),
)
const chosen = computed<string[]>({
  get: () => JSON.parse(columns.value),
  set: (value) => {
    columns.value = JSON.stringify(value)
  },
})
const filterRows = computed<SampleAction['filters']>(() => JSON.parse(filters.value))
const sorts = computed<SampleAction['orderBy']>(() => JSON.parse(orderBy.value))
const maskRows = computed<[string, string][]>(() => Object.entries(JSON.parse(masks.value)))
const params = computed<QueryParameter[]>(() => JSON.parse(parameters.value))
const types = [
  'STRING',
  'INTEGER',
  'DECIMAL',
  'FLOAT',
  'BOOLEAN',
  'DATE',
  'TIME',
  'TIMESTAMP',
  'NULL',
]
const typeOptions = computed(() =>
  types.map((value) => ({ value, label: t('sampleType.' + value) })),
)
const operators = ['EQUALS', 'NOT_EQUALS', 'GT', 'GTE', 'LT', 'LTE', 'IS_NULL', 'IS_NOT_NULL']
function filter(index: number, patch: Partial<SampleAction['filters'][number]>) {
  const rows = filterRows.value.map((r) => ({ ...r }))
  rows[index] = { ...rows[index]!, ...patch }
  const row = rows[index]!
  row.value = row.operator.startsWith('IS_') ? null : row.value || { type: 'STRING', value: '' }
  filters.value = JSON.stringify(rows)
}
function sort(index: number, patch: Partial<SampleAction['orderBy'][number]>) {
  const rows = [...sorts.value]
  rows[index] = { ...rows[index]!, ...patch }
  orderBy.value = JSON.stringify(rows)
}
function mask(index: number, name: string, value: string) {
  if (maskRows.value.some(([key], i) => i !== index && key === name)) return
  const rows = [...maskRows.value]
  rows[index] = [name, value]
  masks.value = JSON.stringify(Object.fromEntries(rows))
}
function parameter(index: number, patch: Partial<QueryParameter>) {
  const rows = [...params.value]
  rows[index] = { ...rows[index]!, ...patch }
  if (rows[index]!.type === 'NULL') rows[index]!.value = null
  parameters.value = JSON.stringify(rows)
}
</script>
<template>
  <div class="sample-action-editor">
    <NFormItem :label="t('refine.fieldReference')"
      ><NSelect
        v-model:value="reference"
        filterable
        clearable
        remote
        :options="
          (objects.data.value?.list || [])
            .filter((o) => ['TABLE', 'VIEW'].includes(o.objectType))
            .map((o) => ({ value: o.id, label: o.objectName }))
        "
        :loading="objects.isFetching.value"
        :disabled="disabled"
        :placeholder="t('refine.referenceHint')"
        @search="search = $event"
    /></NFormItem>
    <p class="form-hint">{{ t('formUi.referenceHint') }}</p>
    <NFormItem v-if="method !== 'SQL'" :label="t('refine.columns')"
      ><NSelect
        v-model:value="chosen"
        multiple
        filterable
        tag
        :options="fields"
        :disabled="disabled"
        :placeholder="t('refine.allColumns')"
    /></NFormItem>
    <section v-if="method === 'ORDERED'" class="action-section">
      <h4>{{ t('refine.sorting') }}</h4>
      <div v-for="(row, i) in sorts" :key="i" class="action-rule-row sort-row">
        <NSelect
          :value="row.column"
          filterable
          tag
          :options="fields"
          :disabled="disabled"
          :aria-label="t('refine.column')"
          @update:value="sort(i, { column: $event })"
        /><NSelect
          :value="row.descending ? 'DESC' : 'ASC'"
          :disabled="disabled"
          :options="[
            { value: 'ASC', label: t('refine.ascending') },
            { value: 'DESC', label: t('refine.descending') },
          ]"
          @update:value="sort(i, { descending: $event === 'DESC' })"
        /><NButton
          :disabled="disabled"
          :aria-label="t('delete')"
          @click="orderBy = JSON.stringify(sorts.filter((_, n) => n !== i))"
          >×</NButton
        >
      </div>
      <NButton
        size="small"
        :disabled="disabled || sorts.length >= 16"
        @click="orderBy = JSON.stringify([...sorts, { column: '', descending: false }])"
        >+ {{ t('refine.addSort') }}</NButton
      >
    </section>
    <details class="action-section" :open="filterRows.length > 0 || maskRows.length > 0">
      <summary>
        {{ t('formUi.advanced') }} ·
        {{ t('formUi.filtersSummary', { count: filterRows.length }) }} ·
        {{ t('formUi.maskSummary', { count: maskRows.length }) }}
      </summary>
      <section v-if="method !== 'SQL'">
        <h4>{{ t('refine.filters') }}</h4>
        <p class="form-hint">{{ t('formUi.filtersHint') }}</p>
        <div v-for="(row, i) in filterRows" :key="i" class="action-rule-row filter-row">
          <NSelect
            :value="row.column"
            tag
            filterable
            :options="fields"
            :disabled="disabled"
            :aria-label="t('refine.column')"
            @update:value="filter(i, { column: $event })"
          />
          <NSelect
            :value="row.operator"
            :options="operators.map((value) => ({ value, label: t('refine.operators.' + value) }))"
            :disabled="disabled"
            :aria-label="t('refine.operator')"
            @update:value="filter(i, { operator: $event })"
          />
          <template v-if="row.value"
            ><NSelect
              :value="row.value.type"
              :options="typeOptions"
              :disabled="disabled"
              :aria-label="t('refine.valueType')"
              @update:value="
                filter(i, {
                  value: { type: $event, value: $event === 'NULL' ? null : row.value?.value || '' },
                })
              " /><NInput
              :value="row.value.value || ''"
              :disabled="disabled || row.value.type === 'NULL'"
              :input-props="{ 'aria-label': t('refine.value') }"
              @update:value="filter(i, { value: { type: row.value!.type, value: $event } })"
          /></template>
          <NButton
            :disabled="disabled"
            :aria-label="t('delete')"
            @click="filters = JSON.stringify(filterRows.filter((_, n) => n !== i))"
            >×</NButton
          >
        </div>
        <NButton
          size="small"
          :disabled="disabled || filterRows.length >= 32"
          @click="
            filters = JSON.stringify([
              ...filterRows,
              { column: '', operator: 'EQUALS', value: { type: 'STRING', value: '' } },
            ])
          "
          >+ {{ t('refine.addCondition') }}</NButton
        >
      </section>
      <section>
        <h4>{{ t('refine.masks') }}</h4>
        <div v-for="(row, i) in maskRows" :key="i" class="action-rule-row sort-row">
          <NSelect
            :value="row[0]"
            tag
            filterable
            :options="fields"
            :disabled="disabled"
            :aria-label="t('refine.column')"
            @update:value="mask(i, $event, row[1])"
          /><NSelect
            :value="row[1]"
            :disabled="disabled"
            :options="[
              { value: 'REDACT', label: t('refine.redact') },
              { value: 'DENY', label: t('refine.deny') },
            ]"
            @update:value="mask(i, row[0], $event)"
          /><NButton
            :disabled="disabled"
            :aria-label="t('delete')"
            @click="masks = JSON.stringify(Object.fromEntries(maskRows.filter((_, n) => n !== i)))"
            >×</NButton
          >
        </div>
        <NButton
          size="small"
          :disabled="disabled || maskRows.some((row) => row[0] === '')"
          @click="masks = JSON.stringify({ ...JSON.parse(masks), '': 'REDACT' })"
          >+ {{ t('refine.addMask') }}</NButton
        >
        <p class="muted">{{ t('sample.maskHint') }}</p>
      </section>
    </details>
    <section v-if="method === 'SQL'" class="action-section">
      <h4>{{ t('refine.parameters') }}</h4>
      <div v-for="(row, i) in params" :key="i" class="action-rule-row parameter-row">
        <span>{{ i + 1 }}</span
        ><NSelect
          :value="row.type"
          :options="typeOptions"
          :disabled="disabled"
          @update:value="parameter(i, { type: $event })"
        /><NInput
          :value="row.value || ''"
          :disabled="disabled || row.type === 'NULL'"
          @update:value="parameter(i, { value: $event })"
        /><NButton
          :disabled="disabled"
          :aria-label="t('delete')"
          @click="parameters = JSON.stringify(params.filter((_, n) => n !== i))"
          >×</NButton
        >
      </div>
      <NButton
        size="small"
        :disabled="disabled || params.length >= 100"
        @click="parameters = JSON.stringify([...params, { type: 'STRING', value: '' }])"
        >+ {{ t('refine.addParameter') }}</NButton
      >
    </section>
  </div>
</template>
