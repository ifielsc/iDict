<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import { categoryTotal } from '../model/portal'
import { computed, h, ref, watch, onBeforeUnmount } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { useQuery, useQueryClient } from '@tanstack/vue-query'
import {
  NAlert,
  NButton,
  NCard,
  NDataTable,
  NDescriptions,
  NDescriptionsItem,
  NDropdown,
  NEmpty,
  NInput,
  NSelect,
  NSpace,
  NSpin,
  NTabPane,
  NTabs,
  NTag,
  NTooltip,
  useMessage,
  type MessageReactive,
  type DataTableColumns,
  type DropdownOption,
} from 'naive-ui'
import { api, ApiError, type Page } from '../../../shared/api/http'
import { tabProps } from '../../../shared/ui/tabs'
import ViewportTable from '../../../shared/ui/ViewportTable.vue'
import CompactDrawer from '../../../shared/ui/CompactDrawer.vue'
import ListPagination from '../../../shared/ui/ListPagination.vue'
import ErrorNotice from '../../../shared/ui/ErrorNotice.vue'
import { useAvailableHeight } from '../../../shared/ui/use-available-height'
import ObjectDirectory from './ObjectDirectory.vue'
import { directoryParams, hasFields, type ObjectKindCount } from '../model/directory'
import { useAuth } from '../../auth/public/session'
import AnnotationPanel from './AnnotationPanel.vue'
import FieldEditor from './FieldEditor.vue'
import AssignmentPanel from './AssignmentPanel.vue'
import RulesManagement from './RulesManagement.vue'
import AppIcon from '../../../shared/ui/AppIcon.vue'
import BackLink from '../../../shared/ui/BackLink.vue'
import SamplePanel from './SamplePanel.vue'
import QueryPanel from './QueryPanel.vue'
import SchedulePanel from './SchedulePanel.vue'
import ConfigurationHelp from './ConfigurationHelp.vue'
import ExportPanel from './ExportPanel.vue'
import type {
  CatalogSource,
  Category,
  ObjectSummary,
  ObjectDetail,
  Task,
  Difference,
  Constraint,
  Index,
  Parameter,
} from '../model/contracts'
const props = withDefaults(defineProps<{ sourceId: string; readOnly?: boolean }>(), {
  readOnly: false,
})
const { t, te } = useI18n(),
  queryClient = useQueryClient(),
  message = useMessage(),
  route = useRoute(),
  router = useRouter()
const auth = useAuth(),
  chosenSource = ref<string | null>(null),
  categoryId = ref<string | null>(null)
const sourceId = computed(() => props.sourceId || chosenSource.value || '')
const sourceList = useQuery({
  queryKey: ['catalog-sources'],
  queryFn: () => api<CatalogSource[]>('/catalog/sources'),
})
const sourceInfo = computed(() => sourceList.data.value?.find((s) => s.id === sourceId.value))
const sourceActions = computed(() =>
  auth.user?.systemAdmin
    ? ['SYSTEM_MANAGE', 'QUERY_EXECUTE', 'DOCUMENT_EXPORT', 'DDL_EXPORT']
    : sourceInfo.value?.actions || [],
)
const canSync = computed(
  () => !props.readOnly && !!sourceId.value && sourceActions.value.includes('SYSTEM_MANAGE'),
)
const explorerOpen = ref(window.innerWidth > 900)
const moreOpen = ref(false)
const explorerWidth = ref(270)
const layout = ref<HTMLElement | null>(null)
useAvailableHeight(layout)
let resizeOrigin: { x: number; width: number } | null = null
function startResize(event: PointerEvent) {
  resizeOrigin = { x: event.clientX, width: explorerWidth.value }
  ;(event.currentTarget as HTMLElement).setPointerCapture(event.pointerId)
}
function resizeExplorer(event: PointerEvent) {
  if (resizeOrigin)
    explorerWidth.value = Math.min(
      360,
      Math.max(220, resizeOrigin.width + event.clientX - resizeOrigin.x),
    )
}
function resizeKey(event: KeyboardEvent) {
  if (!['ArrowLeft', 'ArrowRight', 'Home', 'End'].includes(event.key)) return
  event.preventDefault()
  explorerWidth.value =
    event.key === 'Home'
      ? 220
      : event.key === 'End'
        ? 360
        : Math.min(360, Math.max(220, explorerWidth.value + (event.key === 'ArrowLeft' ? -10 : 10)))
}
const pageSize = ref(20)
const page = ref(1),
  taskPage = ref(1),
  search = ref(''),
  keywords = ref(''),
  kind = ref<string | null>(null),
  activeTab = ref(
    route.query.tab === 'tasks' ? 'tasks' : route.query.tab === 'rules' ? 'rules' : 'objects',
  )
const workspaceGroup = computed(() =>
  activeTab.value === 'objects' ? 'dictionary' : 'configuration',
)
const rulesManagement = ref<InstanceType<typeof RulesManagement> | null>(null)
const canRules = computed(
  () => !props.readOnly && !!sourceId.value && sourceActions.value.includes('SYSTEM_MANAGE'),
)
const fieldName = ref<string | null>(null)
const fieldPanel = ref<InstanceType<typeof AnnotationPanel> | null>(null)
const fieldEditor = ref<InstanceType<typeof FieldEditor> | null>(null)
const detailTab = ref('columns')
const structureTab = ref('definition')
const annotationPanel = ref<InstanceType<typeof AnnotationPanel> | null>(null)
const assignmentPanel = ref<InstanceType<typeof AssignmentPanel> | null>(null)
const schedulePanel = ref<InstanceType<typeof SchedulePanel> | null>(null)
const exportPanel = ref<InstanceType<typeof ExportPanel> | null>(null)
const queryPanel = ref<InstanceType<typeof QueryPanel> | null>(null)
async function changeSource(value: string | null) {
  // Route guards already protect all panels when changing a source-specific URL.
  if (props.sourceId) {
    await router.push(value ? '/admin/catalog/' + value : '/admin/search')
    return
  }
  for (const panel of [
    fieldEditor,
    rulesManagement,
    annotationPanel,
    assignmentPanel,
    schedulePanel,
    queryPanel,
    exportPanel,
    fieldPanel,
  ])
    if (panel.value && !(await panel.value.confirmClose())) return
  chosenSource.value = value
}
async function closeDetail(show: boolean) {
  if (
    !show &&
    (!fieldEditor.value || (await fieldEditor.value.confirmClose())) &&
    (!annotationPanel.value || (await annotationPanel.value.confirmClose())) &&
    (!assignmentPanel.value || (await assignmentPanel.value.confirmClose())) &&
    (!fieldPanel.value || (await fieldPanel.value.confirmClose()))
  )
    selectedId.value = null
}
async function chooseObject(object: ObjectSummary) {
  if (selectedId.value === object.id) return
  for (const panel of [fieldEditor, annotationPanel, assignmentPanel, fieldPanel])
    if (panel.value && !(await panel.value.confirmClose())) return
  fieldName.value = null
  selectedId.value = object.id
  activeTab.value = 'objects'
  detailTab.value = hasFields(object.objectType) ? 'columns' : 'structure'
  structureTab.value = 'definition'
}
async function chooseKind(value: string | null) {
  await closeDetail(false)
  if (selectedId.value) return
  kind.value = value
  activeTab.value = 'objects'
  page.value = 1
}
async function chooseCategory(id: string | null) {
  await closeDetail(false)
  if (selectedId.value) return
  categoryId.value = id
  page.value = 1
}
async function fieldDetails(name: string) {
  if (fieldEditor.value && !(await fieldEditor.value.confirmClose())) return
  if (fieldPanel.value && !(await fieldPanel.value.confirmClose())) return
  fieldEditor.value?.resetDrafts()
  fieldName.value = name
}
async function closeField() {
  if (!fieldPanel.value || (await fieldPanel.value.confirmClose())) {
    fieldName.value = null
    fieldEditor.value?.finishEditing()
  }
}
function categoryDepth(c: Category) {
  let depth = 0,
    parent = c.parentId
  while (parent && depth < 4) {
    depth++
    parent = categories.data.value?.find((x) => x.id === parent)?.parentId || null
  }
  return depth
}
const selectedId = ref<string | null>(null),
  diffId = ref<string | null>(null)
const submitting = ref<'structure' | 'sample' | null>(null)
let submissionVersion = 0
let submissionMessage: MessageReactive | undefined
function clearSubmission() {
  submissionVersion++
  submitting.value = null
  submissionMessage?.destroy()
  submissionMessage = undefined
}
const syncDisabled = computed(
  () =>
    sourceInfo.value?.enabled !== true ||
    !!submitting.value ||
    tasks.data.value?.list.some((task) => task.status === 'RUNNING'),
)
watch(selectedId, () => {
  fieldName.value = null
})
const categories = useQuery({
  queryKey: computed(() => ['categories', sourceId.value, 'browse', keywords.value]),
  queryFn: () =>
    api<Category[]>(
      '/datasources/' +
        sourceId.value +
        '/categories?keywords=' +
        encodeURIComponent(keywords.value),
    ),
  enabled: computed(() => !!sourceId.value),
})
const categoryOptions = computed(
  () =>
    categories.data.value?.map((c) => ({
      value: c.id || 'unclassified',
      label:
        '　'.repeat(categoryDepth(c)) +
        (c.name || t('knowledge.unclassified')) +
        ' (' +
        categoryTotal(categories.data.value || [], c.id) +
        ')',
    })) || [],
)
const kindCounts = useQuery({
  queryKey: computed(() => ['catalog', 'kinds', sourceId.value, keywords.value, categoryId.value]),
  queryFn: () =>
    api<ObjectKindCount[]>(
      '/catalog/kinds?' +
        directoryParams({
          sourceId: sourceId.value,
          keywords: keywords.value,
          categoryId: categoryId.value,
        }),
    ),
})
const objects = useQuery({
  queryKey: computed(() => [
    'catalog',
    sourceId.value,
    page.value,
    pageSize.value,
    keywords.value,
    kind.value,
    categoryId.value,
  ]),
  queryFn: () => {
    const params = directoryParams({
      sourceId: sourceId.value,
      keywords: keywords.value,
      categoryId: categoryId.value,
    })
    params.set('pageNo', String(page.value))
    params.set('pageSize', String(pageSize.value))
    if (kind.value) params.set('kind', kind.value)
    return api<Page<ObjectSummary>>('/catalog/search?' + params)
  },
})
const tasks = useQuery({
  queryKey: computed(() => ['tasks', sourceId.value, taskPage.value]),
  queryFn: () =>
    api<Page<Task>>('/datasources/' + sourceId.value + '/tasks?pageNo=' + taskPage.value),
  enabled: canSync,
  refetchInterval: 1500,
})
const detail = useQuery({
  queryKey: computed(() => ['object', selectedId.value]),
  queryFn: () => api<ObjectDetail>('/catalog/objects/' + selectedId.value),
  enabled: computed(() => !!selectedId.value),
})
const differences = useQuery({
  queryKey: computed(() => ['differences', diffId.value]),
  queryFn: () => api<Difference[]>('/task-runs/' + diffId.value + '/differences'),
  enabled: computed(() => !!diffId.value),
})
const kindOptions = computed(() =>
  (kindCounts.data.value || []).map((group) => ({
    value: group.objectType,
    label: t('objectType.' + group.objectType) + ' (' + group.objectCount + ')',
  })),
)
const canExport = computed(
  () =>
    sourceActions.value.some((a) => a === 'DOCUMENT_EXPORT' || a === 'DDL_EXPORT') ||
    (!sourceId.value &&
      sourceList.data.value?.some((s) =>
        s.actions.some((a) => a === 'DOCUMENT_EXPORT' || a === 'DDL_EXPORT'),
      )),
)
const exportActions = computed(() =>
  sourceId.value
    ? sourceActions.value
    : [...new Set(sourceList.data.value?.flatMap((s) => s.actions) || [])],
)
const columns = computed<DataTableColumns<ObjectSummary>>(() => [
  {
    title: t('catalog.objectName'),
    key: 'objectName',
    minWidth: 180,
    render: (row) =>
      h(
        NButton,
        { text: true, type: 'primary', onClick: () => chooseObject(row) },
        { default: () => row.objectName },
      ),
  },
  {
    title: t('catalog.type'),
    key: 'objectType',
    width: 145,
    render: (row) => t('objectType.' + row.objectType),
  },
  {
    title: t('knowledge.effectiveComment'),
    key: 'effectiveComment',
    minWidth: 180,
    ellipsis: { tooltip: true },
  },
  ...(!sourceId.value
    ? [
        {
          title: t('source.title'),
          key: 'sourceId',
          minWidth: 140,
          render: (row: ObjectSummary) =>
            sourceList.data.value?.find((v) => v.id === row.sourceId)?.name || row.sourceId,
        },
        { title: t('source.schema'), key: 'schema', minWidth: 100 },
      ]
    : []),
  { title: t('updatedAt'), key: 'updatedAt', width: 180 },
])
const taskColumns = computed<DataTableColumns<Task>>(() => [
  { title: 'ID', key: 'id', width: 80 },
  {
    title: t('sample.taskType'),
    key: 'taskType',
    width: 140,
    render: (r) => t('taskType.' + r.taskType),
  },
  {
    title: t('sample.triggerType'),
    key: 'triggerType',
    width: 110,
    render: (r) => t('triggerType.' + r.triggerType),
  },
  {
    title: t('catalog.status'),
    key: 'status',
    width: 125,
    render: (row) =>
      h(
        NTag,
        {
          bordered: false,
          type: row.status === 'SUCCESS' ? 'success' : row.status === 'FAILED' ? 'error' : 'info',
          size: 'small',
        },
        { default: () => t('task.' + row.status) },
      ),
  },
  { title: t('catalog.startedAt'), key: 'startedAt', width: 180 },
  { title: t('catalog.finishedAt'), key: 'finishedAt', width: 180 },
  {
    title: t('catalog.counts'),
    key: 'counts',
    width: 180,
    render: (row) =>
      row.taskType === 'SAMPLE_SYNC'
        ? t('sample.counts', {
            total: row.totalCount,
            success: row.successCount,
            failure: row.failureCount,
          })
        : row.addedCount + ' / ' + row.changedCount + ' / ' + row.deletedCount,
  },
  {
    title: t('catalog.details'),
    key: 'errorCode',
    minWidth: 240,
    render: (row) =>
      row.errorCode ? errorText(row.errorCode) : row.warningCode ? errorText(row.warningCode) : '—',
  },
  {
    title: t('actions'),
    key: 'action',
    fixed: 'right',
    width: 120,
    render: (row) =>
      h(
        NButton,
        {
          text: true,
          type: 'primary',
          disabled: row.status !== 'SUCCESS' || row.taskType !== 'METADATA_SYNC',
          size: 'small',
          onClick: () => (diffId.value = row.id),
        },
        { default: () => t('catalog.diff') },
      ),
  },
])
function columnLines(values: string[]) {
  return h(
    'div',
    { class: 'structure-column-list' },
    values.map((value) => h('div', value)),
  )
}
const constraintFields = computed<DataTableColumns<Constraint>>(() => [
  { title: t('catalog.objectName'), key: 'name', minWidth: 150 },
  { title: t('catalog.type'), key: 'kind', width: 140 },
  {
    title: t('catalog.columns'),
    key: 'columns',
    minWidth: 180,
    render: (row) =>
      columnLines(
        row.columns.map(
          (c) => c.columnName + (c.referencedColumnName ? ' → ' + c.referencedColumnName : ''),
        ),
      ),
  },
  {
    title: t('catalog.reference'),
    key: 'reference',
    minWidth: 180,
    render: (row) =>
      row.reference
        ? [row.reference.catalog, row.reference.schema, row.reference.objectName]
            .filter((v) => v != null)
            .join('.')
        : '—',
  },
  { title: t('catalog.expression'), key: 'expression', minWidth: 220 },
  {
    title: t('catalog.rule'),
    key: 'rule',
    minWidth: 150,
    render: (row) => [row.updateRule, row.deleteRule].filter(Boolean).join(' / '),
  },
])
const indexFields = computed<DataTableColumns<Index>>(() => [
  { title: t('catalog.objectName'), key: 'name', minWidth: 160 },
  {
    title: t('catalog.unique'),
    key: 'uniqueFlag',
    width: 75,
    render: (row) => t(row.uniqueFlag ? 'catalog.yes' : 'catalog.no'),
  },
  { title: t('catalog.type'), key: 'method', width: 120 },
  {
    title: t('catalog.columns'),
    key: 'columns',
    minWidth: 280,
    render: (row) =>
      columnLines(
        row.columns.map(
          (c) =>
            (c.expression || c.columnName || '?') +
            (c.direction ? ' ' + c.direction : '') +
            (c.includedFlag ? ' [' + t('catalog.included') + ']' : ''),
        ),
      ),
  },
  { title: t('catalog.expression'), key: 'predicate', minWidth: 180 },
  {
    title: t('catalog.properties'),
    key: 'properties',
    minWidth: 180,
    render: (row) => JSON.stringify(row.properties),
  },
])
const parameterFields = computed<DataTableColumns<Parameter>>(() => [
  { title: '#', key: 'ordinal', width: 50 },
  { title: t('catalog.objectName'), key: 'name', minWidth: 150 },
  { title: t('catalog.mode'), key: 'mode', width: 100 },
  { title: t('catalog.rawType'), key: 'rawType', minWidth: 200 },
  { title: t('catalog.default'), key: 'defaultExpr', minWidth: 150 },
])
const diffColumns = computed<DataTableColumns<Difference>>(() => [
  { title: t('catalog.objectName'), key: 'objectName', minWidth: 180 },
  {
    title: t('catalog.type'),
    key: 'objectType',
    width: 130,
    render: (row) => t('objectType.' + row.objectType),
  },
  { title: t('actions'), key: 'change', width: 90, render: (row) => t('task.' + row.change) },
  {
    title: t('catalog.parts'),
    key: 'changedParts',
    minWidth: 160,
    render: (row) => row.changedParts.map((p) => t('task.' + p)).join(', '),
  },
])
function errorText(code: string) {
  return te('error.' + code) ? t('error.' + code) : t('error.INTERNAL_ERROR')
}
async function synchronize(sample = false) {
  if (!canSync.value || syncDisabled.value) return
  clearSubmission()
  const version = submissionVersion
  const requestedSource = sourceId.value
  const isCurrent = () => version === submissionVersion && sourceId.value === requestedSource
  submitting.value = sample ? 'sample' : 'structure'
  try {
    await api('/datasources/' + requestedSource + (sample ? '/samples/sync' : '/sync'), 'POST', {})
    if (!isCurrent()) return
    activeTab.value = 'tasks'
    taskPage.value = 1
    await queryClient.invalidateQueries({ queryKey: ['tasks', requestedSource] })
    if (isCurrent())
      submissionMessage = message.success(() => t('source.started'), {
        duration: 4000,
        closable: true,
      })
  } catch (e) {
    if (!isCurrent()) return
    const code = e instanceof ApiError ? e.detail.code : 'INTERNAL_ERROR'
    submissionMessage = message.error(() => errorText(code), {
      duration: 4000,
      closable: true,
      keepAliveOnHover: false,
    })
    if (code === 'SOURCE_DISABLED') void sourceList.refetch()
  } finally {
    if (isCurrent()) submitting.value = null
  }
}
async function refresh() {
  await Promise.all([
    queryClient.invalidateQueries({ queryKey: ['catalog'] }),
    sourceList.refetch(),
    queryClient.invalidateQueries({ queryKey: ['object'] }),
    queryClient.invalidateQueries({ queryKey: ['categories'] }),
  ])
}
watch(
  () => tasks.data.value?.list.map((t) => t.id + t.status + t.warningCode).join(','),
  () => {
    void refresh()
  },
)
watch(
  () => sourceId.value,
  () => {
    clearSubmission()
    activeTab.value = 'objects'
    page.value = 1
    categoryId.value = null
    taskPage.value = 1
    selectedId.value = null
    diffId.value = null
    search.value = ''
    keywords.value = ''
    kind.value = null
  },
  { flush: 'sync' },
)
async function applySearch() {
  await closeDetail(false)
  if (selectedId.value) {
    search.value = keywords.value
    return
  }
  keywords.value = search.value.trim()
  kind.value = null
  page.value = 1
}
function clearSearch() {
  search.value = ''
  void applySearch()
}
const workspaceOptions = computed(() => [
  { key: 'objects', label: t('catalog.objectTab') },
  ...(canRules.value ? [{ key: 'rules', label: t('refine.rulesManagement') }] : []),
  ...(canSync.value
    ? [
        { key: 'schedules', label: t('sample.schedule') },
        { key: 'tasks', label: t('catalog.taskTab') },
      ]
    : []),
  ...(sourceId.value && sourceActions.value.includes('QUERY_EXECUTE')
    ? [{ key: 'query', label: t('sample.query') }]
    : []),
  ...(canExport.value ? [{ key: 'exports', label: t('export.title') }] : []),
])
function selectWorkspace(value: string) {
  activeTab.value = value
}
function workspaceMenuProps() {
  return { role: 'menu', 'aria-label': t('ui.moreActions') }
}
function workspaceNodeProps(option: DropdownOption) {
  return { role: 'menuitem', 'aria-disabled': option.disabled ? ('true' as const) : undefined }
}
const activePanelTitle = computed(() =>
  activeTab.value === 'objects' && kind.value
    ? t('objectType.' + kind.value)
    : workspaceOptions.value.find((option) => option.key === activeTab.value)?.label ||
      t('catalog.taskTab'),
)
function revoked() {
  selectedId.value = null
  diffId.value = null
  clearSubmission()
  activeTab.value = 'objects'
}
window.addEventListener('idict:permissions-changed', revoked)
onBeforeUnmount(() => {
  clearSubmission()
  window.removeEventListener('idict:permissions-changed', revoked)
})
</script>
<template>
  <section class="page-heading heading-row catalog-heading">
    <h1>{{ t(readOnly ? 'knowledge.title' : 'knowledge.openSearch') }}</h1>
    <BackLink v-if="!readOnly" @click="router.push('/admin/datasources')">{{
      t('catalog.back')
    }}</BackLink>
  </section>
  <ErrorNotice :error="sourceList.error.value" />
  <div class="catalog-context">
    <NButton
      v-if="sourceId && workspaceGroup === 'dictionary'"
      size="small"
      :aria-expanded="explorerOpen"
      :aria-label="t(explorerOpen ? 'ui.hideDirectory' : 'ui.showDirectory')"
      :title="t(explorerOpen ? 'ui.hideDirectory' : 'ui.showDirectory')"
      @click="explorerOpen = !explorerOpen"
      ><AppIcon name="menu"
    /></NButton>
    <NSelect
      :value="sourceId || null"
      filterable
      clearable
      class="catalog-source-picker"
      :aria-label="t('source.title')"
      :placeholder="t('knowledge.allSources')"
      :options="sourceList.data.value?.map((s) => ({ value: s.id, label: s.name })) || []"
      @update:value="changeSource"
    />
    <NSpace class="catalog-context-actions" align="center" :size="8">
      <NButton size="small" @click="refresh">{{ t('refresh') }}</NButton>
      <NTooltip
        v-if="canSync"
        :disabled="sourceInfo?.enabled !== false"
        :keep-alive-on-hover="false"
      >
        <template #trigger
          ><span class="catalog-action-trigger"
            ><NButton
              size="small"
              type="primary"
              :loading="submitting === 'structure'"
              :disabled="syncDisabled"
              @click="synchronize()"
              >{{ t('source.sync') }}</NButton
            ></span
          ></template
        >
        {{ t('error.SOURCE_DISABLED') }}
      </NTooltip>
      <NTooltip
        v-if="canSync"
        :disabled="sourceInfo?.enabled !== false"
        :keep-alive-on-hover="false"
      >
        <template #trigger
          ><span class="catalog-action-trigger"
            ><NButton
              size="small"
              :loading="submitting === 'sample'"
              :disabled="syncDisabled"
              @click="synchronize(true)"
              >{{ t('sample.sync') }}</NButton
            ></span
          ></template
        >
        {{ t('error.SOURCE_DISABLED') }}
      </NTooltip>
      <NDropdown
        v-model:show="moreOpen"
        trigger="click"
        :options="workspaceOptions"
        :menu-props="workspaceMenuProps"
        :node-props="workspaceNodeProps"
        @select="selectWorkspace"
        ><NButton size="small" aria-haspopup="menu" :aria-expanded="moreOpen"
          >{{ t('ui.moreActions') }} ▾</NButton
        ></NDropdown
      >
    </NSpace>
  </div>
  <div
    ref="layout"
    class="catalog-layout"
    :class="{ 'with-explorer': !!sourceId && workspaceGroup === 'dictionary' && explorerOpen }"
    :style="{ '--explorer-width': explorerWidth + 'px' }"
  >
    <aside
      v-if="sourceId"
      v-show="workspaceGroup === 'dictionary' && explorerOpen"
      class="catalog-explorer"
      :aria-label="t('ui.explorer')"
    >
      <form class="directory-search" @submit.prevent="applySearch">
        <NInput
          v-model:value="search"
          clearable
          size="small"
          :maxlength="128"
          :placeholder="t('ui.searchHint')"
          :input-props="{ 'aria-label': t('search') }"
          @clear="clearSearch"
        />
        <NButton size="small" attr-type="submit">{{ t('search') }}</NButton>
      </form>
      <NSelect
        :value="categoryId"
        clearable
        size="small"
        :aria-label="t('knowledge.categories')"
        :placeholder="t('knowledge.allCategories')"
        :options="categoryOptions"
        @update:value="chooseCategory"
      />
      <ErrorNotice :error="kindCounts.error.value || categories.error.value" />
      <ObjectDirectory
        :key="sourceId"
        :source-id="sourceId"
        :keywords="keywords"
        :category-id="categoryId"
        :groups="kindCounts.data.value || []"
        :loading="kindCounts.isPending.value"
        :active="explorerOpen && workspaceGroup === 'dictionary'"
        :selected-id="selectedId"
        :selected-kind="kind"
        @choose="chooseObject"
        @choose-kind="chooseKind"
      />
    </aside>
    <div
      v-if="sourceId && workspaceGroup === 'dictionary' && explorerOpen"
      class="directory-resizer"
      role="separator"
      tabindex="0"
      aria-orientation="vertical"
      :aria-label="t('ui.directoryWidth')"
      :aria-valuemin="220"
      :aria-valuemax="360"
      :aria-valuenow="explorerWidth"
      @pointerdown="startResize"
      @pointermove="resizeExplorer"
      @pointerup="resizeOrigin = null"
      @lostpointercapture="resizeOrigin = null"
      @keydown="resizeKey"
    />
    <div class="catalog-stage">
      <NCard
        v-show="!selectedId || activeTab !== 'objects'"
        :key="sourceId"
        class="table-card catalog-panels-card"
      >
        <div class="catalog-panel-heading">
          <div class="catalog-heading-title">
            <h2>{{ activePanelTitle }}</h2>
            <ConfigurationHelp v-if="activeTab === 'schedules'" topic="schedule" />
          </div>
          <BackLink v-if="activeTab !== 'objects'" @click="activeTab = 'objects'">{{
            t('refine.backToStructure')
          }}</BackLink>
        </div>
        <NTabs v-model:value="activeTab" class="workspace-panels" type="line">
          <NTabPane name="objects" :tab="t('catalog.objectTab')"
            ><ErrorNotice :error="objects.error.value || kindCounts.error.value" />
            <div v-if="!sourceId || !explorerOpen" class="table-toolbar">
              <form class="search-form" @submit.prevent="applySearch">
                <NInput
                  v-model:value="search"
                  :placeholder="t('ui.searchHint')"
                  :input-props="{ 'aria-label': t('search') }"
                  clearable
                  :maxlength="128"
                  @clear="clearSearch"
                /><NButton attr-type="submit">{{ t('search') }}</NButton>
              </form>
              <NSelect
                :value="kind"
                style="width: 190px"
                clearable
                :placeholder="t('catalog.all')"
                :options="kindOptions"
                @update:value="chooseKind"
              />
              <NSelect
                v-if="sourceId && !explorerOpen"
                :value="categoryId"
                clearable
                style="width: 240px"
                :placeholder="t('knowledge.allCategories')"
                :options="categoryOptions"
                @update:value="chooseCategory"
              />
            </div>
            <ViewportTable
              :columns="columns"
              :row-key="(row: ObjectSummary) => row.id"
              :data="objects.data.value?.list || []"
              :loading="objects.isPending.value"
              :bordered="false"
              :scroll-x="sourceId ? 740 : 1000" />
            <ListPagination
              v-model:page="page"
              v-model:page-size="pageSize"
              :total="objects.data.value?.total || 0"
              size-picker
          /></NTabPane>
          <NTabPane
            v-if="canRules"
            name="rules"
            :tab="t('refine.rulesManagement')"
            display-directive="show:lazy"
            ><RulesManagement ref="rulesManagement" :source-id="sourceId" :actions="sourceActions"
          /></NTabPane>
          <NTabPane
            v-if="sourceId && sourceActions.includes('QUERY_EXECUTE')"
            name="query"
            :tab="t('sample.query')"
            display-directive="show:lazy"
            ><QueryPanel ref="queryPanel" :source-id="sourceId"
          /></NTabPane>
          <NTabPane
            v-if="canExport"
            name="exports"
            :tab="t('export.title')"
            display-directive="show:lazy"
            ><ExportPanel ref="exportPanel" :source-id="sourceId" :actions="exportActions"
          /></NTabPane>
          <NTabPane v-if="canSync" name="tasks" :tab="t('catalog.taskTab')"
            ><ErrorNotice :error="tasks.error.value" /><ViewportTable
              :columns="taskColumns"
              :data="tasks.data.value?.list || []"
              :bordered="false"
              :scroll-x="1100" />
            <ListPagination v-model:page="taskPage" :total="tasks.data.value?.total || 0"
          /></NTabPane>
          <NTabPane
            v-if="canSync"
            name="schedules"
            :tab="t('sample.schedule')"
            display-directive="show:lazy"
            ><SchedulePanel ref="schedulePanel" :source-id="sourceId"
          /></NTabPane>
        </NTabs>
      </NCard>
      <section v-if="selectedId" v-show="activeTab === 'objects'" class="object-workspace">
        <nav
          v-if="detail.data.value"
          class="object-breadcrumb"
          :aria-label="t('ui.objectLocation')"
        >
          <span>{{
            sourceList.data.value?.find((s) => s.id === detail.data.value?.summary.sourceId)?.name
          }}</span
          ><span aria-hidden="true">›</span> <span>{{ detail.data.value.summary.schema }}</span
          ><span aria-hidden="true">›</span>
          <button type="button" @click="chooseKind(detail.data.value!.summary.objectType)">
            {{ t('objectType.' + detail.data.value.summary.objectType) }}
          </button>
        </nav>
        <div class="object-heading">
          <div>
            <h2>{{ detail.data.value?.summary.objectName || t('catalog.details') }}</h2>
            <p
              v-if="detail.data.value?.summary.effectiveComment"
              class="muted"
              :title="detail.data.value.summary.effectiveComment"
            >
              {{ detail.data.value.summary.effectiveComment }}
            </p>
          </div>
          <BackLink @click="closeDetail(false)">{{ t('ui.backToList') }}</BackLink>
        </div>
        <NSpin :show="detail.isPending.value"
          ><ErrorNotice :error="detail.error.value" />
          <template v-if="detail.data.value && !detail.error.value">
            <NTabs v-model:value="detailTab" type="line" class="metadata-tabs"
              ><NTabPane
                v-if="
                  hasFields(detail.data.value.summary.objectType) ||
                  detail.data.value.structure.columns.length
                "
                :tab-props="tabProps(detailTab === 'columns')"
                name="columns"
                class="pane-table"
                :tab="
                  t('catalog.columns') + ' (' + detail.data.value.structure.columns.length + ')'
                "
                display-directive="show"
                ><FieldEditor
                  ref="fieldEditor"
                  :detail="detail.data.value"
                  :read-only="readOnly"
                  @saved="refresh"
                  @details="fieldDetails"
              /></NTabPane>
              <NTabPane
                v-if="['TABLE', 'VIEW'].includes(detail.data.value.summary.objectType)"
                :tab-props="tabProps(detailTab === 'notes')"
                name="notes"
                :tab="t('ui.notes')"
                display-directive="show:lazy"
              >
                <AnnotationPanel
                  ref="annotationPanel"
                  :detail="detail.data.value"
                  :read-only="readOnly"
                >
                  <template #category
                    ><AssignmentPanel
                      ref="assignmentPanel"
                      :detail="detail.data.value"
                      :can-manage="!readOnly && sourceActions.includes('SYSTEM_MANAGE')"
                  /></template> </AnnotationPanel
              ></NTabPane>
              <NTabPane
                v-if="
                  detail.data.value.actions.includes('SAMPLE_READ') &&
                  ['TABLE', 'VIEW'].includes(detail.data.value.summary.objectType)
                "
                :tab-props="tabProps()"
                name="sample"
                class="pane-table"
                :tab="t('sample.title')"
                display-directive="show:lazy"
                ><SamplePanel
                  :key="detail.data.value.summary.id"
                  :object-id="detail.data.value.summary.id"
                  :labels="
                    Object.fromEntries(
                      Object.entries(detail.data.value.columnNotes).map(([key, note]) => [
                        key,
                        note.fieldLabel || '',
                      ]),
                    )
                  "
              /></NTabPane>

              <NTabPane
                :tab-props="tabProps(detailTab === 'structure')"
                name="structure"
                :tab="t('ui.structure')"
                ><NTabs v-model:value="structureTab" type="line">
                  <NTabPane
                    :tab-props="tabProps()"
                    name="definition"
                    :tab="t('catalog.definition')"
                  >
                    <p
                      v-if="detail.data.value.structure.definition"
                      class="form-hint definition-origin"
                    >
                      {{
                        t(
                          detail.data.value.structure.properties.definitionOrigin === 'GENERATED'
                            ? 'readAccount.generatedDefinition'
                            : 'readAccount.sourceDefinition',
                        )
                      }}
                      <span
                        v-if="detail.data.value.structure.properties.definitionCounterOmitted"
                        >{{ t('readAccount.counterOmitted') }}</span
                      >
                      <span
                        v-if="
                          detail.data.value.structure.properties.definitionCoverage ===
                          'COLLECTED_STRUCTURE'
                        "
                        >{{ t('readAccount.definitionCoverage') }}</span
                      >
                    </p>
                    <pre v-if="detail.data.value.structure.definition" class="definition-code">{{
                      detail.data.value.structure.definition
                    }}</pre>
                    <NEmpty
                      v-else
                      :description="
                        t(
                          detail.data.value.actions.includes('DDL_EXPORT')
                            ? 'catalog.notApplicable'
                            : 'knowledge.definitionRestricted',
                        )
                      "
                  /></NTabPane>
                  <NTabPane
                    v-if="
                      hasFields(detail.data.value.summary.objectType) ||
                      detail.data.value.structure.constraints.length
                    "
                    :tab-props="tabProps()"
                    name="constraints"
                    :tab="t('catalog.constraints')"
                    ><NDataTable
                      :columns="constraintFields"
                      :data="detail.data.value.structure.constraints"
                      :scroll-x="1050"
                      :bordered="false"
                  /></NTabPane>
                  <NTabPane
                    v-if="
                      hasFields(detail.data.value.summary.objectType) ||
                      detail.data.value.structure.indexes.length
                    "
                    :tab-props="tabProps()"
                    name="indexes"
                    :tab="t('catalog.indexes')"
                    ><NDataTable
                      :columns="indexFields"
                      :data="detail.data.value.structure.indexes"
                      :scroll-x="1050"
                      :bordered="false"
                  /></NTabPane>
                  <NTabPane
                    v-if="
                      ['FUNCTION', 'PROCEDURE', 'PACKAGE', 'PACKAGE_BODY'].includes(
                        detail.data.value.summary.objectType,
                      ) || detail.data.value.structure.parameters.length
                    "
                    :tab-props="tabProps()"
                    name="parameters"
                    :tab="t('catalog.parameters')"
                    ><NDataTable
                      :columns="parameterFields"
                      :data="detail.data.value.structure.parameters"
                      :scroll-x="700"
                      :bordered="false"
                  /></NTabPane>
                  <NTabPane
                    :tab-props="tabProps()"
                    name="dependencies"
                    :tab="t('catalog.dependencies')"
                    ><NDescriptions bordered :column="1"
                      ><NDescriptionsItem
                        v-for="(item, index) in detail.data.value.structure.dependencies"
                        :key="index"
                        :label="item.kind"
                        >{{ item.referencedLocator }}</NDescriptionsItem
                      ></NDescriptions
                    ><NEmpty v-if="!detail.data.value.structure.dependencies.length"
                  /></NTabPane>
                  <NTabPane :tab-props="tabProps()" name="properties" :tab="t('catalog.properties')"
                    ><NDescriptions bordered :column="1"
                      ><NDescriptionsItem
                        v-for="(value, key) in detail.data.value.structure.properties"
                        :key="key"
                        :label="key"
                        >{{ value }}</NDescriptionsItem
                      ></NDescriptions
                    ><NEmpty
                      v-if="
                        !Object.keys(detail.data.value.structure.properties).length
                      " /></NTabPane></NTabs></NTabPane></NTabs></template
        ></NSpin>
      </section>
    </div>
  </div>
  <CompactDrawer
    :show="!!fieldName && !!detail.data.value"
    :title="t('visual.fieldDetails')"
    :width="600"
    :busy="fieldPanel?.busy"
    @close="closeField"
  >
    <AnnotationPanel
      v-if="fieldName && detail.data.value"
      ref="fieldPanel"
      :detail="detail.data.value"
      :field="fieldName"
      :read-only="readOnly"
      in-drawer
    />
    <template #footer
      ><NSpace
        ><NButton :disabled="fieldPanel?.busy" @click="closeField">{{
          t(fieldPanel?.editing ? 'cancel' : 'visual.close')
        }}</NButton
        ><NButton
          v-if="!readOnly && detail.data.value?.actions.includes('SYSTEM_MANAGE')"
          type="primary"
          :loading="fieldPanel?.busy"
          @click="fieldPanel?.editing ? fieldPanel.save() : fieldPanel?.begin()"
          >{{ t(fieldPanel?.editing ? 'save' : 'visual.editNote') }}</NButton
        ></NSpace
      ></template
    >
  </CompactDrawer>
  <CompactDrawer
    :show="!!diffId"
    class="diff-drawer"
    :width="680"
    :title="t('catalog.diff')"
    @close="diffId = null"
    ><ErrorNotice :error="differences.error.value" /><NAlert
      v-if="differences.data.value && !differences.data.value.length"
      type="success"
      :show-icon="false"
      >{{ t('catalog.noChanges') }}</NAlert
    ><ViewportTable
      v-else
      :columns="diffColumns"
      :data="differences.data.value || []"
      :loading="differences.isPending.value"
      :scroll-x="620"
      :bordered="false"
  /></CompactDrawer>
</template>
