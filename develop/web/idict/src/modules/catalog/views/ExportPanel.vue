<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import { computed, h, reactive, ref, watch, onBeforeUnmount, onMounted } from 'vue'
import { useI18n } from 'vue-i18n'
import { useQuery } from '@tanstack/vue-query'
import {
  NButton,
  NCheckbox,
  NForm,
  NFormItem,
  NInput,
  NModal,
  NSelect,
  NSpace,
  NTag,
  NTabPane,
  NTabs,
  useMessage,
  type DataTableColumns,
} from 'naive-ui'
import { useAuth } from '../../auth/public/session'
import { api, imageBlob } from '../../../shared/api/http'
import ListPagination from '../../../shared/ui/ListPagination.vue'
import ViewportTable from '../../../shared/ui/ViewportTable.vue'
import OverflowText from '../../../shared/ui/OverflowText.vue'
import { tabProps } from '../../../shared/ui/tabs'
import HelpTip from '../../../shared/ui/HelpTip.vue'
import ErrorNotice from '../../../shared/ui/ErrorNotice.vue'
import { useDraftGuard } from '../../../shared/forms/use-draft-guard'
import DdlReportView from './DdlReportView.vue'
import { exportSelection, exportFileSize, type ExportJob, type DdlReport } from '../model/exports'
import { useExportPicker, type PickObject } from '../model/use-export-picker'
import type { CatalogSource } from '../model/contracts'
const auth = useAuth()
const props = defineProps<{
  sourceId: string
  actions: string[]
  portal?: boolean
  currentObject?: {
    id: string
    name: string
    label: string
    sourceName: string
    databaseType?: string
    actions: string[]
  }
  initialFormat?: string
}>()
const emit = defineEmits<{ close: []; drawerWidth: [number] }>()
const workspace = ref<HTMLElement | null>(null),
  compact = ref(false),
  short = ref(false),
  settingsOpen = ref(false)
let resizeObserver: ResizeObserver | undefined
function measure() {
  compact.value = (workspace.value?.clientWidth || window.innerWidth) < (props.portal ? 720 : 900)
  short.value = (workspace.value?.clientHeight || window.innerHeight) < 460
}
onMounted(() => {
  resizeObserver = new ResizeObserver(measure)
  if (workspace.value) resizeObserver.observe(workspace.value)
  window.addEventListener('resize', measure)
  measure()
})
onBeforeUnmount(() => {
  resizeObserver?.disconnect()
  window.removeEventListener('resize', measure)
})
const naturalTable = computed(() => compact.value || short.value)
const exportTab = ref('create')
const reportDialog = ref<DdlReport | null>(null)
const historyPage = ref(1),
  historySize = ref(20)
const { t, locale } = useI18n()
const message = useMessage(),
  form = ref<HTMLElement | null>(null)
const draft = reactive({
  format:
    props.initialFormat ||
    ((props.currentObject?.actions || props.actions).includes('DOCUMENT_EXPORT') ? 'XLSX' : 'DDL'),
  locale: locale.value,
  includeHidden: false,
  scope: props.currentObject ? 'current' : 'source',
  ddlMode: 'NATIVE',
  targetType: 'POSTGRESQL',
  targetSchema: '',
  oracleCharacterMode: 'STANDARD',
})
const {
  selected,
  source: selectedSource,
  kind: pickerKind,
  search: pickerSearch,
  page: pickerPage,
  query: picking,
  updateSelection,
} = useExportPicker({
  sourceId: props.sourceId,
  format: () => draft.format,
  includeHidden: () => draft.includeHidden,
  enabled: () => draft.scope === 'selected',
})
const signature = () =>
  JSON.stringify({ draft, selected: selected.value, source: selectedSource.value })
const initial = ref(signature()),
  error = ref<unknown>(null),
  busy = ref(false)
const guard = useDraftGuard(() => initial.value !== signature() || busy.value)
defineExpose({ confirmClose: async () => !busy.value && (await guard()), busy })
const jobs = useQuery({
  queryKey: ['exports'],
  queryFn: () => api<ExportJob[]>('/exports'),
  refetchInterval: (q) => (q.state.data?.some((r) => r.status === 'RUNNING') ? 1000 : false),
})
watch([() => jobs.data.value?.length || 0, historySize], ([total, size]) => {
  historyPage.value = Math.min(historyPage.value, Math.max(1, Math.ceil(total / size)))
})
const sources = useQuery({
  queryKey: ['catalog-sources'],
  queryFn: () => api<CatalogSource[]>('/catalog/sources'),
})
const currentObjectAvailable = computed(
  () => !!props.currentObject && selectedSource.value === props.sourceId,
)
const formatActions = computed(() =>
  draft.scope === 'current' && currentObjectAvailable.value && props.currentObject
    ? props.currentObject.actions
    : sources.data.value?.find((s) => s.id === selectedSource.value)?.actions || props.actions,
)
const formats = computed(() =>
  [
    ...(formatActions.value.includes('DOCUMENT_EXPORT') ? ['XLSX', 'DOCX', 'PDF'] : []),
    ...(formatActions.value.includes('DDL_EXPORT') ? ['DDL'] : []),
  ].map((value) => ({ value, label: t('export.' + value) })),
)
const scopes = computed(() => [
  ...(currentObjectAvailable.value ? [{ value: 'current', label: t('portal.currentObject') }] : []),
  { value: 'source', label: t('refine.sourceObjects') },
  { value: 'selected', label: t('refine.selectedObjects') },
])
watch(
  [() => draft.scope, exportTab, formatActions],
  () => {
    emit('drawerWidth', exportTab.value === 'history' || draft.scope === 'selected' ? 820 : 520)
    if (!selectedSource.value) settingsOpen.value = true
    if (!formats.value.some((f) => f.value === draft.format))
      draft.format = formats.value[0]?.value || 'XLSX'
  },
  { immediate: true },
)
interface Preview {
  ddl?: DdlReport | null
  objectCount: number
  packaged: boolean
  sources: { id: string; name: string; objectCount: number; tables: number; views: number }[]
}
const sourceOptions = computed(() =>
  (sources.data.value || [])
    .filter((s) => s.actions.some((a) => ['DOCUMENT_EXPORT', 'DDL_EXPORT'].includes(a)))
    .map((s) => ({ value: s.id, label: s.name })),
)
watch(
  selectedSource,
  () => {
    if (draft.scope === 'current' && !currentObjectAvailable.value) draft.scope = 'source'
  },
  { flush: 'sync' },
)
const pickColumns = computed<DataTableColumns<PickObject>>(() =>
  props.portal
    ? [
        { type: 'selection' },
        {
          title: t('portal.ordinal'),
          key: 'ordinal',
          width: 48,
          render: (_r, i) => (pickerPage.value - 1) * 20 + i + 1,
        },
        {
          title: t('portal.objectName'),
          key: 'objectName',
          minWidth: 180,
          render: (r) => h(OverflowText, { text: r.objectName }),
        },
        {
          title: t('portal.objectLabel'),
          key: 'comment',
          minWidth: 190,
          render: (r) => h(OverflowText, { text: r.comment || '' }),
        },
      ]
    : [
        { type: 'selection' },
        {
          title: t('catalog.objectName'),
          key: 'objectName',
          minWidth: 160,
          ellipsis: { tooltip: true },
        },
        {
          title: t('catalog.type'),
          key: 'objectType',
          width: 90,
          render: (row) => t('objectType.' + row.objectType),
        },
        { title: t('source.schema'), key: 'schema', minWidth: 100, ellipsis: { tooltip: true } },
        {
          title: t('portal.objectLabel'),
          key: 'comment',
          minWidth: 150,
          ellipsis: { tooltip: true },
        },
      ],
)
const request = computed(() => ({
  ...exportSelection(
    selectedSource.value || '',
    draft.scope === 'current' && props.currentObject ? [props.currentObject.id] : selected.value,
    draft.scope === 'current' ? 'selected' : draft.scope,
  ),
  format: draft.format,
  locale: draft.locale,
  packageFiles: false,
  includeHidden: props.portal ? false : draft.includeHidden,
  includeSamples: false,
  ...(draft.format === 'DDL'
    ? {
        ddlMode: draft.ddlMode,
        targetSchema: draft.targetSchema.trim(),
        ...(draft.ddlMode === 'CONVERT'
          ? {
              targetType: draft.targetType,
              ...(draft.targetType === 'ORACLE'
                ? { oracleCharacterMode: draft.oracleCharacterMode }
                : {}),
            }
          : {}),
      }
    : {}),
}))
const validScope = computed(
  () =>
    !!selectedSource.value &&
    sourceOptions.value.some((s) => s.value === selectedSource.value) &&
    formats.value.some((f) => f.value === draft.format) &&
    (draft.scope === 'current'
      ? currentObjectAvailable.value
      : draft.scope === 'selected'
        ? selected.value.length > 0
        : draft.scope === 'source'),
)
const preview = useQuery({
  queryKey: computed(() => ['export-preview', request.value]),
  queryFn: () => api<Preview>('/exports/preview', 'POST', request.value),
  enabled: computed(() => validScope.value),
  retry: false,
})
const sourceDialects = computed(() => {
  const type =
    sources.data.value?.find((source) => source.id === selectedSource.value)?.databaseType ||
    (currentObjectAvailable.value ? props.currentObject?.databaseType : undefined)
  return type ? [type.toUpperCase()] : []
})
const ddlOptions = computed(() => [
  {
    value: 'NATIVE',
    label: sourceDialects.value.length
      ? t('portal.ddlModeWithType', {
          mode: t('export.NATIVE'),
          types: sourceDialects.value.join(', '),
        })
      : t('export.NATIVE'),
  },
  { value: 'CONVERT', label: t('export.CONVERT') },
])
const ddlHint = computed(
  () =>
    t('export.ddlHint') +
    (sourceDialects.value.length
      ? '\n' + t('portal.sourceDialect') + ': ' + sourceDialects.value.join(', ')
      : ''),
)
async function create() {
  if (
    busy.value ||
    !validScope.value ||
    preview.isFetching.value ||
    preview.error.value ||
    !preview.data.value ||
    (draft.format === 'DDL' && !preview.data.value.ddl?.exportedCount)
  )
    return
  busy.value = true
  error.value = null
  try {
    await api<ExportJob>('/exports', 'POST', request.value)
    initial.value = signature()
    exportTab.value = 'history'
    await jobs.refetch()
  } catch (e) {
    error.value = e
    settingsOpen.value = true
  } finally {
    busy.value = false
  }
}
async function download(job: ExportJob) {
  error.value = null
  try {
    const blob = await imageBlob('/exports/' + job.id + '/download'),
      url = URL.createObjectURL(blob)
    const a = document.createElement('a')
    a.href = url
    a.download = job.filename
    a.click()
    URL.revokeObjectURL(url)
  } catch (e) {
    error.value = e
    await jobs.refetch()
  }
}
const columns = computed<DataTableColumns<ExportJob>>(() => [
  { title: t('export.format'), key: 'format', width: 100, render: (r) => t('export.' + r.format) },
  ...(!props.portal
    ? [
        {
          title: t('export.language'),
          key: 'locale',
          render: (r: ExportJob) => (r.locale === 'zh-CN' ? '简体中文' : 'English'),
        },
      ]
    : []),
  {
    title: t('catalog.status'),
    key: 'status',
    width: 120,
    render: (r) =>
      h(
        NTag,
        {
          size: 'small',
          bordered: false,
          type:
            r.status === 'FAILED'
              ? 'error'
              : r.status === 'INVALID' ||
                  r.status === 'PARTIAL_SUCCESS' ||
                  r.status === 'SUCCESS_WITH_WARNINGS'
                ? 'warning'
                : 'info',
        },
        { default: () => t('export.status.' + r.status) },
      ),
  },
  { title: t('export.objects'), key: 'objectCount', width: 90 },
  { title: t('catalog.startedAt'), key: 'startedAt', width: 176 },
  { title: t('export.expires'), key: 'expiresAt', width: 176 },
  {
    title: t('catalog.details'),
    key: 'errorCode',
    minWidth: 180,
    render: (r) =>
      r.ddl
        ? h(
            NButton,
            {
              text: true,
              type: 'primary',
              onClick: () => {
                reportDialog.value = r.ddl || null
              },
            },
            {
              default: () =>
                t('export.ddlCountsShort', {
                  generated: r.ddl?.exportedCount,
                  total: r.ddl?.objectCount,
                }),
            },
          )
        : props.portal
          ? h(OverflowText, { text: r.errorCode ? t('error.' + r.errorCode) : '' })
          : r.errorCode
            ? t('error.' + r.errorCode)
            : '—',
  },
  {
    title: t('actions'),
    key: 'actions',
    width: 190,
    fixed: 'right',
    render: (r) =>
      h(
        NSpace,
        { size: 8 },
        {
          default: () => [
            h(
              NButton,
              {
                size: 'small',
                text: true,
                type: 'primary',
                disabled: !['SUCCESS', 'SUCCESS_WITH_WARNINGS', 'PARTIAL_SUCCESS'].includes(
                  r.status,
                ),
                onClick: () => download(r),
              },
              {
                default: () =>
                  ['PDF', 'DOCX', 'XLSX', 'DDL'].includes(r.format) &&
                  ['SUCCESS', 'SUCCESS_WITH_WARNINGS', 'PARTIAL_SUCCESS'].includes(r.status) &&
                  exportFileSize(r.fileSizeBytes)
                    ? t('export.downloadSize', { size: exportFileSize(r.fileSizeBytes) })
                    : t('export.download'),
              },
            ),
            ...(['FAILED', 'INVALID', 'PARTIAL_SUCCESS'].includes(r.status)
              ? [
                  h(
                    NButton,
                    { text: true, type: 'primary', size: 'small', onClick: () => selectAgain(r) },
                    { default: () => t('ui.exportAgain') },
                  ),
                ]
              : []),
          ],
        },
      ),
  },
])
async function selectAgain(job: ExportJob) {
  if (busy.value || !(await guard())) return
  draft.format = formats.value.some((f) => f.value === job.format)
    ? job.format
    : formats.value[0]?.value || 'XLSX'
  draft.locale = job.locale
  exportTab.value = 'create'
  draft.scope = 'source'
  selected.value = []
  initial.value = signature()
  form.value?.scrollIntoView({ behavior: 'smooth', block: 'start' })
  message.info(() => t('ui.exportAgainHint'))
}
function revoked() {
  selected.value = []
  void sources.refetch()
  if (validScope.value) void preview.refetch()
  if (selectedSource.value && draft.scope === 'selected') void picking.refetch()
  error.value = null
  void jobs.refetch()
}
window.addEventListener('idict:permissions-changed', revoked)
onBeforeUnmount(() => window.removeEventListener('idict:permissions-changed', revoked))
</script>
<template>
  <section
    ref="workspace"
    class="export-workspace"
    :class="{
      'export-compact': compact,
      'export-short': short,
      'export-picking': draft.scope === 'selected',
      'portal-export': portal,
    }"
  >
    <ErrorNotice :error="error || jobs.error.value" />
    <NTabs v-model:value="exportTab" class="export-tabs" type="line"
      ><template #suffix
        ><HelpTip
          v-if="!portal"
          :text="
            t('export.intro') +
            '\n' +
            (['PDF', 'DOCX', 'XLSX'].includes(draft.format)
              ? t(
                  draft.format === 'PDF'
                    ? 'export.pdfHelp'
                    : draft.format === 'DOCX'
                      ? 'export.wordHelp'
                      : 'export.excelHelp',
                )
              : t('export.ddlHelp'))
          "
      /></template>
      <NTabPane
        name="create"
        class="export-create-pane"
        :tab-props="tabProps(exportTab === 'create')"
        :tab="t('compact.newExport')"
        display-directive="show"
      >
        <div ref="form" class="export-create">
          <NForm class="export-form" label-placement="top" size="small" :disabled="busy">
            <div v-if="naturalTable && draft.scope === 'selected'" class="export-setting-toggle">
              <span>{{
                t('formUi.exportSummary', {
                  format: t('export.' + draft.format),
                  language: draft.locale === 'en' ? 'English' : '简体中文',
                })
              }}</span>
              <NButton
                text
                type="primary"
                :aria-expanded="settingsOpen"
                @click="settingsOpen = !settingsOpen"
                >{{ t(settingsOpen ? 'formUi.hideSettings' : 'formUi.editSettings') }}</NButton
              >
            </div>
            <div class="export-body">
              <aside
                v-show="!naturalTable || draft.scope !== 'selected' || settingsOpen"
                class="export-settings"
                :aria-label="t('formUi.exportSettings')"
              >
                <div class="export-setting-fields">
                  <NFormItem :label="t('export.sourceLabel')" class="export-source-field">
                    <NSelect
                      v-model:value="selectedSource"
                      data-testid="export-source"
                      :aria-label="t('export.sourceLabel')"
                      :placeholder="t('export.chooseSource')"
                      filterable
                      :options="sourceOptions"
                    />
                  </NFormItem>
                  <NFormItem :label="t('export.scope')" class="export-scope-field"
                    ><NSelect
                      v-model:value="draft.scope"
                      data-testid="export-scope"
                      :options="scopes"
                      :aria-label="t('export.scope')"
                  /></NFormItem>
                  <div
                    v-if="draft.scope === 'current' && currentObject"
                    class="portal-export-current"
                  >
                    {{
                      [currentObject.sourceName, currentObject.name, currentObject.label]
                        .filter(Boolean)
                        .join(' · ')
                    }}
                  </div>
                  <NFormItem :label="t('export.format')"
                    ><NSelect
                      v-model:value="draft.format"
                      :options="formats"
                      :aria-label="t('export.format')"
                  /></NFormItem>
                  <NFormItem :label="t('export.language')"
                    ><NSelect
                      v-model:value="draft.locale"
                      :options="[
                        { value: 'zh-CN', label: '简体中文' },
                        { value: 'en', label: 'English' },
                      ]"
                      :aria-label="t('export.language')"
                  /></NFormItem>
                </div>
                <template v-if="draft.format === 'DDL'">
                  <div class="export-setting-fields">
                    <NFormItem class="export-ddl-mode">
                      <template #label
                        ><span class="label-with-help"
                          >{{ t('export.mode') }}<HelpTip :text="ddlHint" /></span
                      ></template>
                      <NSelect
                        v-model:value="draft.ddlMode"
                        :options="ddlOptions"
                        :aria-label="t('export.mode')"
                    /></NFormItem>
                    <NFormItem v-if="draft.ddlMode === 'CONVERT'" :label="t('export.target')"
                      ><NSelect
                        v-model:value="draft.targetType"
                        :options="
                          ['MYSQL', 'POSTGRESQL', 'ORACLE', 'SQLSERVER'].map((value) => ({
                            value,
                            label: value,
                          }))
                        "
                        :aria-label="t('export.target')"
                    /></NFormItem>
                    <NFormItem :label="t('export.schema')"
                      ><NInput
                        v-model:value="draft.targetSchema"
                        :placeholder="t('export.schemaHint')"
                        :input-props="{ 'aria-label': t('export.schema') }"
                        maxlength="128"
                    /></NFormItem>
                  </div>
                  <details
                    v-if="draft.ddlMode === 'CONVERT' && draft.targetType === 'ORACLE'"
                    class="export-oracle-options"
                  >
                    <summary>{{ t('export.oracleOptions') }}</summary>
                    <NFormItem :label="t('export.oracleCharacters')">
                      <NSelect
                        v-model:value="draft.oracleCharacterMode"
                        :aria-label="t('export.oracleCharacters')"
                        :options="[
                          { value: 'STANDARD', label: t('export.oracleStandard') },
                          { value: 'UNICODE', label: t('export.oracleUnicode') },
                        ]"
                      />
                    </NFormItem>
                    <p>
                      {{
                        t(
                          draft.oracleCharacterMode === 'UNICODE'
                            ? 'export.oracleUnicodeHint'
                            : 'export.oracleStandardHint',
                        )
                      }}
                    </p>
                  </details>
                </template>
                <div class="export-flags">
                  <NCheckbox
                    v-if="!portal && auth.user?.systemAdmin"
                    v-model:checked="draft.includeHidden"
                    >{{ t('readAccount.exportHidden') }}</NCheckbox
                  >
                </div>
                <DdlReportView
                  v-if="
                    draft.format === 'DDL' && preview.data.value?.ddl && !preview.isFetching.value
                  "
                  :report="preview.data.value.ddl"
                />
              </aside>
              <section
                v-if="draft.scope === 'selected'"
                class="export-picker"
                data-testid="export-picker"
              >
                <div class="export-picker-toolbar">
                  <NSelect
                    v-if="!portal"
                    v-model:value="pickerKind"
                    clearable
                    :placeholder="t('catalog.all')"
                    :options="
                      ['TABLE', 'VIEW'].map((value) => ({ value, label: t('objectType.' + value) }))
                    "
                    :aria-label="t('catalog.type')"
                  />
                  <NInput
                    v-model:value="pickerSearch"
                    clearable
                    :maxlength="128"
                    :placeholder="t('search')"
                    :input-props="{ 'aria-label': t('search') }"
                  />
                </div>
                <ErrorNotice :error="picking.error.value" />
                <ViewportTable
                  :natural="naturalTable"
                  :columns="pickColumns"
                  :data="selectedSource ? picking.data.value?.list || [] : []"
                  :row-key="(r: PickObject) => r.id"
                  :checked-row-keys="selected"
                  :loading="picking.isFetching.value"
                  :bordered="false"
                  :scroll-x="portal ? 480 : 760"
                  :scrollbar-props="portal ? { trigger: 'none' } : undefined"
                  @update:checked-row-keys="updateSelection"
                />
                <div class="export-selection-footer">
                  <ListPagination
                    v-model:page="pickerPage"
                    :total="picking.data.value?.total || 0"
                  />
                </div>
              </section>
            </div>
            <Teleport to="#portal-export-footer" :disabled="!portal" defer>
              <div
                v-if="!portal || exportTab === 'create'"
                class="export-submit"
                :class="{ 'portal-export-submit': portal }"
              >
                <div>
                  <ErrorNotice :error="preview.error.value" />
                  <div
                    v-if="
                      validScope &&
                      preview.data.value &&
                      !preview.isFetching.value &&
                      !preview.error.value
                    "
                    class="export-preview"
                  >
                    <strong data-testid="export-source-summary">{{
                      t('export.sourceSummary', {
                        source: preview.data.value.sources[0]?.name || '',
                        count: preview.data.value.objectCount,
                      })
                    }}</strong>
                  </div>
                  <span
                    v-if="
                      draft.scope === 'selected' &&
                      (!validScope || !preview.data.value || preview.error.value)
                    "
                    >{{ t('refine.selectedCount', { count: selected.length }) }}</span
                  >
                </div>
                <div class="panel-actions">
                  <NButton v-if="portal" :disabled="busy" @click="emit('close')">{{
                    t('compact.close')
                  }}</NButton>
                  <NButton
                    v-if="draft.scope === 'selected'"
                    text
                    type="primary"
                    :disabled="!selected.length"
                    @click="selected = []"
                    >{{ t('refine.clearSelection') }}</NButton
                  >
                  <NButton
                    type="primary"
                    :loading="busy"
                    :disabled="
                      !validScope ||
                      !preview.data.value ||
                      (draft.format === 'DDL' && !preview.data.value.ddl?.exportedCount) ||
                      preview.isFetching.value ||
                      !!preview.error.value
                    "
                    @click="create"
                    >{{ t('export.create') }}</NButton
                  >
                </div>
              </div></Teleport
            ></NForm
          >
        </div>
      </NTabPane>
      <NTabPane
        name="history"
        class="export-history-pane"
        :tab-props="tabProps(exportTab === 'history')"
        :tab="t('compact.exportHistory')"
        display-directive="show:lazy"
      >
        <ViewportTable
          :natural="portal ? false : naturalTable"
          :columns="columns"
          :data="
            (jobs.data.value || []).slice(
              (historyPage - 1) * historySize,
              historyPage * historySize,
            )
          "
          :loading="jobs.isPending.value"
          :scroll-x="1100"
          :scrollbar-props="portal ? { trigger: 'none' } : undefined"
          :bordered="false"
        /><ListPagination
          v-model:page="historyPage"
          v-model:page-size="historySize"
          :total="jobs.data.value?.length || 0"
          size-picker
        />
        <Teleport to="#portal-export-footer" :disabled="!portal" defer>
          <div
            v-if="portal && exportTab === 'history'"
            class="export-submit portal-export-submit export-history-footer"
          >
            <NButton @click="emit('close')">{{ t('compact.close') }}</NButton>
          </div>
        </Teleport>
      </NTabPane>
    </NTabs>
  </section>
  <NModal
    :show="!!reportDialog"
    preset="card"
    :title="t('export.ddlDetails')"
    :style="{ width: 'min(680px, calc(100vw - 32px))' }"
    @update:show="
      (show: boolean) => {
        if (!show) reportDialog = null
      }
    "
  >
    <DdlReportView v-if="reportDialog" :report="reportDialog" expanded />
  </NModal>
</template>
