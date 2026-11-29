<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import { computed, h, reactive, ref, watch, onMounted } from 'vue'
import { useI18n } from 'vue-i18n'
import { useQuery } from '@tanstack/vue-query'
import {
  NButton,
  NCard,
  NDatePicker,
  NDataTable,
  NInput,
  NSelect,
  NTag,
  NSpin,
  type DataTableColumns,
} from 'naive-ui'
import { api, type Page } from '../../../shared/api/http'
import { useAuth } from '../../auth/public/session'
import ErrorNotice from '../../../shared/ui/ErrorNotice.vue'
import ListPagination from '../../../shared/ui/ListPagination.vue'
import CompactDrawer from '../../../shared/ui/CompactDrawer.vue'
import { recentAuditRange } from '../model/recent-range'
import type { AuditEntry } from '../model/contracts'

const { t, te } = useI18n()
const auth = useAuth()
const canRead = computed(() => !!auth.user?.systemAdmin)
const draft = reactive({
  operator: '',
  actionGroup: null as string | null,
  resultGroup: null as string | null,
  target: '',
})
const dates = ref<[string, string] | null>(null)
const initialDates = ref<[string, string] | null>(null)
const initialized = ref(false)
const initialError = ref<unknown>(null)
const filters = ref<Record<string, string>>({})
const page = ref(1),
  size = ref(20),
  selectedId = ref<string | null>(null)
const validation = ref('')
const searchRevision = ref(0)
const query = computed(() =>
  new URLSearchParams({
    ...filters.value,
    pageNo: String(page.value),
    pageSize: String(size.value),
  }).toString(),
)
const list = useQuery({
  queryKey: computed(() => ['audit', query.value, searchRevision.value, auth.user?.policyVersion]),
  enabled: computed(() => canRead.value && initialized.value),
  queryFn: () => api<Page<AuditEntry>>('/admin/audits?' + query.value),
})
const detail = useQuery({
  queryKey: computed(() => ['audit-detail', selectedId.value, auth.user?.policyVersion]),
  enabled: computed(() => canRead.value && !!selectedId.value),
  queryFn: () => api<AuditEntry>('/admin/audits/' + selectedId.value),
})
const actions = computed(() =>
  ['SECURITY', 'IDENTITY', 'SOURCE', 'COLLECTION', 'OUTPUT', 'OTHER'].map((value) => ({
    value,
    label: t('audit.actionGroups.' + value),
  })),
)
const results = computed(() =>
  ['SUCCESS', 'ATTENTION', 'FAILED', 'OTHER'].map((value) => ({
    value,
    label: t('audit.resultGroups.' + value),
  })),
)
function actionName(code: string) {
  return te('audit.actions.' + code)
    ? t('audit.actions.' + code)
    : t('audit.unknownAction', { code })
}
function resultName(code: string) {
  if (['OK', 'SUCCESS'].includes(code)) return t('audit.success')
  if (code === 'FAILED') return t('audit.failed')
  if (['PARTIAL_SUCCESS', 'SUCCESS_WITH_WARNINGS'].includes(code)) return t('audit.warning')
  return te('error.' + code) ? t('error.' + code) : t('audit.unknownResult', { code })
}
function actorName(row: AuditEntry) {
  return (
    row.actorName ||
    (row.actorId
      ? t('audit.numbered', { type: t('audit.types.USER'), id: row.actorId })
      : t('audit.unknownActor'))
  )
}
function targetKind(row: AuditEntry) {
  return row.targetKind || row.targetType || 'UNKNOWN'
}
function targetName(row: AuditEntry) {
  if (row.targetName) {
    const kind = targetKind(row)
    if (
      ['TASK', 'SCHEDULE'].includes(kind) &&
      ['METADATA_SYNC', 'SAMPLE_SYNC'].includes(row.targetName)
    )
      return t('audit.taskNames.' + row.targetName)
    if (kind === 'EXPORT' && ['DOCX', 'PDF', 'XLSX', 'DDL'].includes(row.targetName))
      return t('audit.exportName', {
        format:
          row.targetName === 'DOCX' ? 'Word' : row.targetName === 'XLSX' ? 'Excel' : row.targetName,
      })
    if (kind === 'ACTION' && te('permissionAction.' + row.targetName))
      return t('permissionAction.' + row.targetName)
    return row.targetName
  }
  return row.targetId
    ? t('audit.numbered', {
        type:
          targetKind(row) === 'UNKNOWN' ? t('audit.target') : t('audit.types.' + targetKind(row)),
        id: row.targetId,
      })
    : '—'
}
function sourceName(row: AuditEntry) {
  return (
    row.sourceName ||
    (row.sourceId ? t('audit.numbered', { type: t('audit.source'), id: row.sourceId }) : '')
  )
}
function secondarySource(row: AuditEntry) {
  const source = sourceName(row)
  return targetKind(row) === 'SOURCE' &&
    (row.sourceId === row.targetId || source === targetName(row))
    ? ''
    : source
}
function resultType(row: AuditEntry) {
  return row.resultGroup === 'SUCCESS'
    ? 'success'
    : row.resultGroup === 'ATTENTION'
      ? 'warning'
      : row.resultGroup === 'FAILED'
        ? 'error'
        : 'default'
}
function summary(row: AuditEntry) {
  const match = /^objects=(\d+)$/.exec(row.summary || '')
  if (match && row.action === 'METADATA_SYNC_FINISH')
    return t('audit.collectedObjects', { count: match[1] })
  if (match && row.action.startsWith('EXPORT_'))
    return t('audit.exportedObjects', { count: match[1] })
  return row.summary || t('audit.noSummary')
}
const record = computed(() => (canRead.value ? detail.data.value : undefined))
const columns = computed<DataTableColumns<AuditEntry>>(() => [
  { key: 'occurredAt', title: t('audit.time'), width: 174 },
  {
    key: 'actorName',
    title: t('audit.operator'),
    width: 140,
    ellipsis: { tooltip: true },
    render: actorName,
  },
  {
    key: 'action',
    title: t('audit.action'),
    width: 184,
    ellipsis: { tooltip: true },
    render: (row) => actionName(row.action),
  },
  {
    key: 'targetName',
    title: t('audit.target'),
    minWidth: 220,
    render: (row) =>
      h('div', { class: 'audit-object' }, [
        h('span', { title: targetName(row) }, targetName(row)),
        secondarySource(row)
          ? h('small', { title: secondarySource(row) }, secondarySource(row))
          : null,
      ]),
  },
  {
    key: 'resultCode',
    title: t('audit.result'),
    width: 140,
    render: (row) =>
      h(
        NTag,
        {
          size: 'small',
          bordered: false,
          title: resultName(row.resultCode),
          type: resultType(row),
        },
        () => t('audit.resultGroups.' + row.resultGroup),
      ),
  },
  {
    key: 'details',
    title: t('ui.details'),
    width: 86,
    fixed: 'right',
    render: (row) =>
      h(
        NButton,
        {
          size: 'small',
          text: true,
          type: 'primary',
          onClick: () => {
            selectedId.value = row.id
          },
        },
        () => t('ui.details'),
      ),
  },
])
function apply() {
  validation.value = ''
  if (dates.value && dates.value[0] > dates.value[1]) {
    validation.value = 'audit.invalidRange'
    return
  }
  const next: Record<string, string> = {}
  for (const [key, value] of Object.entries(draft)) if (value?.trim()) next[key] = value.trim()
  if (dates.value) {
    next.from = dates.value[0]
    next.until = dates.value[1]
  }
  filters.value = next
  page.value = 1
  searchRevision.value++
}
function reset() {
  Object.assign(draft, { operator: '', actionGroup: null, resultGroup: null, target: '' })
  dates.value = initialDates.value ? [...initialDates.value] : null
  apply()
}
onMounted(async () => {
  try {
    const system = await api<{ serverTime: string }>('/system')
    initialDates.value = recentAuditRange(system.serverTime)
    // A response must not overwrite a filter the administrator has already edited.
    if (!dates.value && Object.values(draft).every((value) => !value)) {
      dates.value = [...initialDates.value]
      apply()
    }
  } catch (error) {
    initialError.value = error
  } finally {
    initialized.value = true
  }
})
watch(canRead, (allowed) => {
  if (!allowed) selectedId.value = null
})
</script>

<template>
  <div class="audit-page">
    <section class="page-heading heading-row">
      <div>
        <div class="eyebrow">{{ t('accessManagement') }}</div>
        <h1>{{ t('audit.title') }}</h1>
        <p>{{ t('audit.intro') }}</p>
      </div>
    </section>
    <ErrorNotice :error="initialError || list.error.value" />
    <NCard :bordered="false" class="table-card">
      <form class="audit-filters" @submit.prevent="apply">
        <div class="audit-filter-row">
          <NDatePicker
            v-model:formatted-value="dates"
            class="audit-date-filter"
            type="datetimerange"
            value-format="yyyy-MM-dd HH:mm:ss"
            clearable
            size="small"
            :aria-label="t('audit.timeRange')"
            :title="t('audit.timeRange')"
          />
          <NSelect
            v-model:value="draft.actionGroup"
            class="audit-action-filter"
            size="small"
            clearable
            :options="actions"
            :placeholder="t('audit.allActions')"
            :aria-label="t('audit.action')"
          />
          <NSelect
            v-model:value="draft.resultGroup"
            class="audit-result-filter"
            size="small"
            clearable
            :options="results"
            :placeholder="t('audit.allResults')"
            :aria-label="t('audit.result')"
          />
        </div>
        <div class="audit-filter-row">
          <NInput
            v-model:value="draft.operator"
            class="audit-operator-filter"
            size="small"
            clearable
            :maxlength="128"
            :placeholder="t('audit.operatorHint')"
            :input-props="{ 'aria-label': t('audit.operator') }"
          />
          <NInput
            v-model:value="draft.target"
            class="audit-target-filter"
            size="small"
            clearable
            :maxlength="128"
            :placeholder="t('audit.targetHint')"
            :input-props="{ 'aria-label': t('audit.target') }"
          />
          <div class="audit-filter-actions">
            <NButton
              attr-type="submit"
              type="primary"
              size="small"
              :loading="list.isFetching.value"
              >{{ t('search') }}</NButton
            ><NButton size="small" @click="reset">{{ t('audit.reset') }}</NButton>
          </div>
        </div>
      </form>
      <p v-if="validation" role="alert" class="audit-validation">{{ t(validation) }}</p>
      <NDataTable
        size="small"
        :bordered="false"
        :columns="columns"
        :data="canRead ? list.data.value?.list || [] : []"
        :row-key="(row: AuditEntry) => row.id"
        :loading="list.isFetching.value"
        :scroll-x="950"
      />
      <ListPagination
        v-model:page="page"
        v-model:page-size="size"
        :total="list.data.value?.total || 0"
        size-picker
      />
    </NCard>
  </div>
  <CompactDrawer
    :show="!!selectedId && canRead"
    :title="t('audit.details')"
    :width="480"
    @close="selectedId = null"
  >
    <ErrorNotice :error="detail.error.value" />
    <NSpin :show="detail.isFetching.value">
      <div v-if="record" class="audit-detail">
        <div class="audit-detail-heading">
          <strong>{{ actionName(record.action) }}</strong>
          <NTag
            size="small"
            :bordered="false"
            :type="resultType(record)"
            :title="resultName(record.resultCode)"
            >{{ t('audit.resultGroups.' + record.resultGroup) }}</NTag
          >
        </div>
        <dl class="audit-fields">
          <dt>{{ t('audit.time') }}</dt>
          <dd>{{ record.occurredAt }}</dd>
          <dt>{{ t('audit.operator') }}</dt>
          <dd>{{ actorName(record) }}</dd>
          <dt>{{ t('audit.target') }}</dt>
          <dd>{{ targetName(record) }}</dd>
          <template v-if="secondarySource(record)">
            <dt>{{ t('audit.source') }}</dt>
            <dd>{{ secondarySource(record) }}</dd>
          </template>
          <dt>{{ t('audit.summary') }}</dt>
          <dd>{{ summary(record) }}</dd>
        </dl>
        <details class="audit-technical">
          <summary>{{ t('audit.technical') }}</summary>
          <dl class="audit-fields">
            <dt>{{ t('audit.id') }}</dt>
            <dd>{{ record.id }}</dd>
            <dt>{{ t('audit.actorId') }}</dt>
            <dd>{{ record.actorId || '—' }}</dd>
            <dt>{{ t('audit.targetType') }}</dt>
            <dd>{{ record.targetType || t('audit.historical') }}</dd>
            <dt>{{ t('audit.targetId') }}</dt>
            <dd>{{ record.targetId || '—' }}</dd>
            <dt>{{ t('audit.sourceId') }}</dt>
            <dd>{{ record.sourceId || '—' }}</dd>
            <dt>{{ t('audit.actionCode') }}</dt>
            <dd>{{ record.action }}</dd>
            <dt>{{ t('audit.resultCode') }}</dt>
            <dd>{{ record.resultCode }}</dd>
            <dt>{{ t('trace') }}</dt>
            <dd>{{ record.traceId || t('audit.historical') }}</dd>
          </dl>
        </details>
      </div>
    </NSpin>
  </CompactDrawer>
</template>

<style scoped>
.audit-filters {
  display: flex;
  flex-direction: column;
  gap: 10px;
  margin-bottom: 18px;
}
.audit-filter-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
}
.audit-filter-row > * {
  min-width: 0;
  flex: none;
  max-width: 100%;
}
.audit-date-filter {
  width: 350px;
}
.audit-action-filter {
  width: 190px;
}
.audit-result-filter {
  width: 180px;
}
.audit-operator-filter {
  width: 220px;
}
.audit-target-filter {
  width: 260px;
}
.audit-filter-actions {
  display: flex;
  gap: 8px;
}
.audit-validation {
  color: var(--error-color, #c74646);
  margin: 0 0 10px;
}
.audit-detail-heading {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 20px;
}
.audit-detail-heading strong {
  font-size: 16px;
}
.audit-fields {
  display: grid;
  grid-template-columns: 104px minmax(0, 1fr);
  gap: 12px 16px;
  margin: 0 0 20px;
  line-height: 1.6;
}
.audit-fields dt {
  margin: 0;
  color: var(--muted);
}
.audit-fields dd {
  margin: 0;
  overflow-wrap: anywhere;
  white-space: pre-wrap;
}
.audit-technical {
  border-top: 1px solid var(--line);
  padding-top: 14px;
}
.audit-technical summary {
  cursor: pointer;
  color: var(--muted);
}
.audit-technical .audit-fields {
  margin-top: 16px;
}
:deep(.audit-object) {
  display: flex;
  flex-direction: column;
  min-width: 0;
}
:deep(.audit-object > *) {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
:deep(.audit-object small) {
  color: var(--muted);
}
@media (max-width: 640px) {
  .audit-date-filter,
  .audit-operator-filter,
  .audit-target-filter {
    width: 100%;
  }
  .audit-action-filter,
  .audit-result-filter {
    width: calc(50% - 5px);
  }
  .audit-fields {
    grid-template-columns: 90px minmax(0, 1fr);
    gap: 10px 12px;
  }
}
</style>
