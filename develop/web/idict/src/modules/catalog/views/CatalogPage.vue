<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import { computed, h, nextTick, onBeforeUnmount, ref, watch } from 'vue'
import { storeToRefs } from 'pinia'
import { useQuery, useQueryClient } from '@tanstack/vue-query'
import { useI18n } from 'vue-i18n'
import {
  NButton,
  NDropdown,
  NEmpty,
  NInput,
  NModal,
  NSelect,
  NSpin,
  NTabs,
  NTabPane,
  type DataTableColumns,
} from 'naive-ui'
import { api, type Page } from '../../../shared/api/http'
import { useAuth } from '../../auth/public/session'
import AppIcon from '../../../shared/ui/AppIcon.vue'
import BackLink from '../../../shared/ui/BackLink.vue'
import CompactDrawer from '../../../shared/ui/CompactDrawer.vue'
import ErrorNotice from '../../../shared/ui/ErrorNotice.vue'
import ListPagination from '../../../shared/ui/ListPagination.vue'
import ViewportTable from '../../../shared/ui/ViewportTable.vue'
import OverflowText from '../../../shared/ui/OverflowText.vue'
import HighlightedText from '../../../shared/ui/HighlightedText.vue'
import FieldRemark from './FieldRemark.vue'
import { tabProps } from '../../../shared/ui/tabs'
import type { Attachment, CatalogSource, Category, Column, ObjectDetail } from '../model/contracts'
import {
  categoryAncestors,
  descriptionPreview,
  fieldType,
  matchesField,
  portalParams,
  selectTemplate,
  uniqueIndexFields,
  type PortalObject,
} from '../model/portal'
import { usePortalState } from '../model/portal-state'
import PortalDirectory from './PortalDirectory.vue'
import DescriptionView from './DescriptionView.vue'
import AttachmentGallery from './AttachmentGallery.vue'
import SamplePanel from './SamplePanel.vue'
import QueryPanel from './QueryPanel.vue'
import ExportPanel from './ExportPanel.vue'

const { t, locale } = useI18n(),
  auth = useAuth(),
  queryClient = useQueryClient()
const state = usePortalState()
const { sourceId, selectedId, categoryId, search, keywords, scope, target, page, pageSize, tab } =
  storeToRefs(state)
watch(
  () => auth.user?.id,
  (id) => {
    if (state.account !== (id || '')) {
      state.$reset()
      state.account = id || ''
    }
  },
  { immediate: true },
)
const sources = useQuery({
  queryKey: ['portal', 'sources'],
  queryFn: () => api<CatalogSource[]>('/catalog/portal/sources'),
  enabled: computed(() => !!auth.user),
})
watch(
  () => sources.data.value,
  (values) => {
    if (values && !values.some((s) => s.id === sourceId.value)) {
      sourceId.value = values[0]?.id || ''
      selectedId.value = null
      categoryId.value = null
      page.value = 1
    }
  },
  { immediate: true },
)
const source = computed(() => sources.data.value?.find((s) => s.id === sourceId.value))
const sourceOptions = computed(() =>
  (sources.data.value || []).map((s) => ({ value: s.id, label: s.name })),
)
const categories = useQuery({
  queryKey: computed(() => ['portal', 'categories', sourceId.value]),
  queryFn: () => api<Category[]>('/catalog/portal/sources/' + sourceId.value + '/categories'),
  enabled: computed(() => !!sourceId.value && !!auth.user),
})
const resultSource = computed(() => (keywords.value && scope.value === 'all' ? '' : sourceId.value))
const objects = useQuery({
  queryKey: computed(() => [
    'portal',
    'objects',
    resultSource.value,
    keywords.value,
    target.value,
    categoryId.value,
    page.value,
    pageSize.value,
  ]),
  queryFn: () =>
    api<Page<PortalObject>>(
      '/catalog/portal/search?' +
        portalParams({
          sourceId: resultSource.value,
          keywords: keywords.value,
          target: target.value,
          categoryId: keywords.value ? null : categoryId.value,
          includeDescendants: true,
          page: page.value,
          pageSize: pageSize.value,
        }),
    ),
  enabled: computed(
    () =>
      !!auth.user &&
      (!!sourceId.value || (!!keywords.value && scope.value === 'all')) &&
      !selectedId.value,
  ),
})
const detail = useQuery({
  queryKey: computed(() => ['portal', 'object', selectedId.value]),
  queryFn: () => api<ObjectDetail>('/catalog/portal/objects/' + selectedId.value),
  enabled: computed(() => !!selectedId.value && !!auth.user),
})
const object = computed(() => (!detail.error.value ? detail.data.value : undefined))
const detailSource = computed(() =>
  sources.data.value?.find((s) => s.id === object.value?.summary.sourceId),
)
const selectedCategory = computed(() => object.value?.category.categoryId || null)
const selectedEntry = computed<PortalObject | undefined>(() =>
  object.value
    ? {
        summary: object.value.summary,
        sourceName: detailSource.value?.name || '',
        categoryId: selectedCategory.value,
        categoryPath: [],
        description: object.value.note.description,
      }
    : undefined,
)
const categoryPath = computed(() =>
  categoryAncestors(categories.data.value || [], selectedCategory.value)
    .map((id) => categories.data.value?.find((c) => c.id === id)?.name)
    .filter(Boolean)
    .join(' / '),
)
const categoryLabel = computed(() =>
  categoryId.value === 'other'
    ? ''
    : categories.data.value?.find((c) => c.id === categoryId.value)?.name || t('portal.allObjects'),
)
const sampleAllowed = computed(
  () =>
    !!object.value?.actions.includes('SAMPLE_READ') &&
    ['TABLE', 'VIEW'].includes(object.value.summary.objectType),
)
const queryAllowed = computed(
  () =>
    !!object.value?.actions.includes('QUERY_EXECUTE') &&
    ['TABLE', 'VIEW'].includes(object.value.summary.objectType),
)
const exportAllowed = computed(
  () =>
    object.value &&
    ['TABLE', 'VIEW'].includes(object.value.summary.objectType) &&
    object.value.actions.some((a) => ['DOCUMENT_EXPORT', 'DDL_EXPORT'].includes(a)),
)
const allExportActions = computed(() => [
  ...new Set((sources.data.value || []).flatMap((s) => s.actions)),
])
const canExportDictionary = computed(() =>
  allExportActions.value.some((a) => ['DOCUMENT_EXPORT', 'DDL_EXPORT'].includes(a)),
)
const exportOptions = computed(() => [
  ...(object.value?.actions.includes('DOCUMENT_EXPORT')
    ? [
        {
          key: 'XLSX',
          label: t('export.XLSX') + ' / ' + t('export.DOCX') + ' / ' + t('export.PDF'),
        },
      ]
    : []),
  ...(object.value?.actions.includes('DDL_EXPORT') ? [{ key: 'DDL', label: t('export.DDL') }] : []),
])
const labels = computed(() =>
  Object.fromEntries(
    Object.entries(object.value?.columnNotes || {}).map(([name, note]) => [
      name,
      note.fieldLabel || '',
    ]),
  ),
)
const primaryKey = computed(() =>
  (object.value?.structure.constraints || [])
    .filter((c) => c.kind === 'PRIMARY_KEY')
    .flatMap((c) => [...c.columns].sort((a, b) => a.ordinal - b.ordinal).map((c) => c.columnName))
    .join(', '),
)
const uniqueIndexes = computed(() =>
  object.value ? uniqueIndexFields(object.value.structure) : '',
)

const samplePanel = ref<InstanceType<typeof SamplePanel> | null>(null)
const queryPanel = ref<InstanceType<typeof QueryPanel> | null>(null)
const exportPanel = ref<InstanceType<typeof ExportPanel> | null>(null)
const drawer = ref<'query' | 'export' | null>(null),
  exportWidth = ref(520),
  exportFormat = ref<string | undefined>()
const exportObject = ref<
  | {
      id: string
      name: string
      label: string
      sourceName: string
      databaseType?: string
      actions: string[]
    }
  | undefined
>()
const queryContext = ref<{
  sourceId: string
  title: string
  sql: string
} | null>(null)
const exportSource = ref('')
async function closeAction() {
  if (drawer.value === 'query' && queryPanel.value && !(await queryPanel.value.confirmClose()))
    return false
  if (drawer.value === 'export' && exportPanel.value && !(await exportPanel.value.confirmClose()))
    return false
  drawer.value = null
  await nextTick()
  return true
}
async function openQuery() {
  if (!queryAllowed.value || !object.value || !detailSource.value || !(await closeAction())) return
  queryContext.value = {
    sourceId: object.value.summary.sourceId,
    title: [object.value.summary.objectName, object.value.summary.effectiveComment]
      .filter(Boolean)
      .join(' · '),
    sql: selectTemplate(object.value.summary, detailSource.value.databaseType),
  }
  drawer.value = 'query'
}
async function openExport(format?: string, current = true) {
  if (!(await closeAction())) return
  exportFormat.value = format
  exportObject.value =
    current && object.value
      ? {
          id: object.value.summary.id,
          name: object.value.summary.objectName,
          label: object.value.summary.effectiveComment || '',
          sourceName: detailSource.value?.name || '',
          databaseType: detailSource.value?.databaseType,
          actions: object.value.actions,
        }
      : undefined
  exportSource.value = current ? object.value?.summary.sourceId || sourceId.value : sourceId.value
  exportWidth.value = 520
  drawer.value = 'export'
}
const read = ref<{ title: string; plain: string; rich: string; attachments: Attachment[] } | null>(
  null,
)
function fullText(title: string, plain = '', rich = '', attachments: Attachment[] = []) {
  read.value = { title, plain, rich, attachments }
}
const narrowMedia = window.matchMedia('(max-width: 900px)')
const narrow = ref(narrowMedia.matches),
  directoryOpen = ref(!narrowMedia.matches),
  directoryWidth = ref(264)
const directoryChanged = () => {
  narrow.value = narrowMedia.matches
  directoryOpen.value = !narrow.value
}
narrowMedia.addEventListener('change', directoryChanged)
const directoryButton = ref<InstanceType<typeof NButton> | null>(null)
function closeDirectory() {
  directoryOpen.value = false
}
let resizeOrigin: { x: number; width: number } | null = null
function startResize(event: PointerEvent) {
  resizeOrigin = { x: event.clientX, width: directoryWidth.value }
  ;(event.currentTarget as HTMLElement).setPointerCapture(event.pointerId)
}
function resize(event: PointerEvent) {
  if (resizeOrigin)
    directoryWidth.value = Math.max(
      220,
      Math.min(360, resizeOrigin.width + event.clientX - resizeOrigin.x),
    )
}
function resizeKey(event: KeyboardEvent) {
  if (!['ArrowLeft', 'ArrowRight', 'Home', 'End'].includes(event.key)) return
  event.preventDefault()
  directoryWidth.value =
    event.key === 'Home'
      ? 220
      : event.key === 'End'
        ? 360
        : Math.max(
            220,
            Math.min(360, directoryWidth.value + (event.key === 'ArrowLeft' ? -10 : 10)),
          )
}
const listElement = ref<HTMLElement | null>(null),
  fieldsElement = ref<HTMLElement | null>(null)
let backState: { source: string; category: string | null; scroll: number } | null = null
async function chooseObject(entry: PortalObject) {
  if (!(await closeAction())) return
  if (!selectedId.value)
    backState = {
      source: sourceId.value,
      category: categoryId.value,
      scroll: listElement.value?.querySelector('.n-scrollbar-container')?.scrollTop || 0,
    }
  sourceId.value = entry.summary.sourceId
  selectedId.value = entry.summary.id
  tab.value = 'basic'
  read.value = null
  if (narrow.value) directoryOpen.value = false
}
async function backToList() {
  if (!(await closeAction())) return
  selectedId.value = null
  read.value = null
  if (backState) {
    sourceId.value = backState.source
    categoryId.value = backState.category
  }
  await nextTick()
  const scroller = listElement.value?.querySelector('.n-scrollbar-container')
  if (scroller) scroller.scrollTop = backState?.scroll || 0
}
async function chooseSource(id: string) {
  if (!(await closeAction())) return
  sourceId.value = id
  selectedId.value = null
  categoryId.value = null
  page.value = 1
  keywords.value = ''
  search.value = ''
  read.value = null
  backState = null
}
async function chooseCategory(id: string | null) {
  if (!(await closeAction())) return
  categoryId.value = id
  selectedId.value = null
  keywords.value = ''
  search.value = ''
  page.value = 1
  if (narrow.value) directoryOpen.value = false
}
async function submitSearch() {
  if (!(await closeAction())) return
  keywords.value = search.value.trim()
  page.value = 1
  selectedId.value = null
  categoryId.value = null
  read.value = null
  if (narrow.value) directoryOpen.value = false
}
async function clearSearch() {
  search.value = ''
  await submitSearch()
}
const columns = computed<DataTableColumns<PortalObject>>(() => [
  {
    title: t('portal.ordinal'),
    key: 'ordinal',
    width: 54,
    render: (_r, i) => (page.value - 1) * pageSize.value + i + 1,
  },
  {
    title: t('portal.source'),
    key: 'sourceName',
    width: '16%',
    render: (r) => h(OverflowText, { text: r.sourceName }),
  },
  {
    title: t('portal.category'),
    key: 'categoryPath',
    width: '18%',
    render: (r) => h(OverflowText, { text: r.categoryPath.join(' / ') }),
  },
  {
    title: t('portal.objectName'),
    key: 'objectName',
    width: '22%',
    render: (r) =>
      h(
        NButton,
        {
          text: true,
          type: 'primary',
          onClick: () => chooseObject(r),
          class: 'portal-object-link',
        },
        { default: () => h(OverflowText, { text: r.summary.objectName }) },
      ),
  },
  {
    title: t('portal.objectLabel'),
    key: 'effectiveComment',
    width: '18%',
    render: (r) => h(OverflowText, { text: r.summary.effectiveComment || '' }),
  },
  {
    title: t('portal.tableDescription'),
    key: 'description',
    minWidth: 140,
    render: (r) => h(OverflowText, { text: descriptionPreview(r.description) }),
  },
])
const fieldHighlight = computed(() => (target.value === 'OBJECT' ? '' : keywords.value))
watch(search, (value) => {
  if (!value.trim() && keywords.value) {
    keywords.value = ''
    page.value = 1
  }
})
const fieldColumns = computed<DataTableColumns<Column>>(() => [
  { title: t('portal.ordinal'), key: 'ordinal', width: 54 },
  {
    title: t('portal.fieldName'),
    key: 'name',
    width: 195,
    fixed: 'left',
    render: (c) =>
      h('span', { class: 'portal-field-name' }, [
        h(HighlightedText, { text: c.name, term: fieldHighlight.value }),
      ]),
  },
  {
    title: t('portal.objectLabel'),
    key: 'label',
    width: 150,
    render: (c) =>
      h(OverflowText, {
        text: object.value?.columnNotes[c.name]?.fieldLabel || '',
        highlight: fieldHighlight.value,
      }),
  },
  {
    title: t('portal.dataType'),
    key: 'rawType',
    width: 180,
    render: (c) => h(OverflowText, { text: fieldType(c) }),
  },
  {
    title: t('portal.nullable'),
    key: 'nullable',
    width: 70,
    render: (c) => (c.nullable == null ? '' : t(c.nullable ? 'catalog.yes' : 'catalog.no')),
  },
  {
    title: t('portal.fieldRemark'),
    key: 'remark',
    minWidth: 260,
    render: (c) =>
      h(FieldRemark, {
        text: object.value?.columnNotes[c.name]?.fieldRemark || '',
        highlight: fieldHighlight.value,
        fieldName: c.name,
        onOpen: () =>
          fullText(
            t('categoryUi.remarkTitle', {
              field: c.name,
              label: object.value?.columnNotes[c.name]?.fieldLabel || '',
            }),
            object.value?.columnNotes[c.name]?.fieldRemark || '',
          ),
      }),
  },
])
const fieldMatch = (column: Column) =>
  target.value !== 'OBJECT' &&
  matchesField(column.name, object.value?.columnNotes[column.name], keywords.value)
watch([() => object.value, tab], async () => {
  if (tab.value === 'sample' && !sampleAllowed.value) tab.value = 'basic'
  if (!object.value || tab.value !== 'basic' || target.value === 'OBJECT' || !keywords.value) return
  await nextTick()
  fieldsElement.value?.querySelector('.portal-field-match')?.scrollIntoView({ block: 'nearest' })
})
function revoke() {
  selectedId.value = null
  read.value = null
  drawer.value = null
  queryContext.value = null
  exportObject.value = undefined
  queryClient.removeQueries({ queryKey: ['portal'] })
  void sources.refetch()
}
window.addEventListener('idict:permissions-changed', revoke)
onBeforeUnmount(() => {
  narrowMedia.removeEventListener('change', directoryChanged)
  window.removeEventListener('idict:permissions-changed', revoke)
})
</script>
<template>
  <Teleport to="#portal-search-slot" defer>
    <form class="portal-search" :lang="locale" role="search" @submit.prevent="submitSearch">
      <NSelect
        v-model:value="scope"
        class="portal-search-scope"
        size="small"
        :aria-label="t('portal.scope')"
        :options="[
          { value: 'current', label: t('portal.currentSource') },
          { value: 'all', label: t('portal.allSources') },
        ]"
      />
      <NSelect
        v-model:value="target"
        class="portal-search-target"
        size="small"
        :aria-label="t('portal.target')"
        :options="[
          { value: 'ALL', label: t('portal.all') },
          { value: 'OBJECT', label: t('portal.objects') },
          { value: 'FIELD', label: t('portal.fields') },
        ]"
      />
      <NInput
        v-model:value="search"
        size="small"
        clearable
        :maxlength="128"
        :placeholder="t('portal.search')"
        :input-props="{ 'aria-label': t('portal.search') }"
      />
      <NButton type="primary" attr-type="submit" :aria-label="t('search')"
        ><AppIcon name="search"
      /></NButton>
    </form>
  </Teleport>
  <section
    class="portal-reader"
    :style="{ '--portal-directory-width': directoryWidth + 'px' }"
    :class="{ 'directory-closed': !directoryOpen, 'directory-mobile': narrow }"
  >
    <aside v-if="!narrow" v-show="directoryOpen" class="portal-directory">
      <div class="portal-source-picker">
        <div class="portal-source-heading">
          <label>{{ t('portal.source') }}</label>
          <NButton
            quaternary
            size="tiny"
            :aria-label="t('portal.collapseDirectory')"
            @click="directoryOpen = false"
            ><AppIcon name="collapse"
          /></NButton>
        </div>
        <NSelect
          :value="sourceId || null"
          size="small"
          :options="sourceOptions"
          filterable
          :loading="sources.isFetching.value"
          :aria-label="t('portal.source')"
          @update:value="chooseSource"
        />
      </div>
      <ErrorNotice :error="categories.error.value" />
      <PortalDirectory
        v-if="sourceId"
        :source-id="sourceId"
        :categories="categories.data.value || []"
        :selected-id="selectedId"
        :category-id="categoryId"
        :selected-category="selectedCategory"
        :selected-object="selectedEntry"
        @choose="chooseObject"
        @category="chooseCategory"
      />
    </aside>
    <div
      v-if="!narrow && directoryOpen"
      class="portal-divider"
      role="separator"
      aria-orientation="vertical"
      tabindex="0"
      :aria-label="t('portal.directoryWidth')"
      :aria-valuenow="directoryWidth"
      :aria-valuemin="220"
      :aria-valuemax="360"
      @pointerdown="startResize"
      @pointermove="resize"
      @pointerup="resizeOrigin = null"
      @lostpointercapture="resizeOrigin = null"
      @keydown="resizeKey"
    />
    <main class="portal-content">
      <NButton
        v-if="(narrow || !directoryOpen) && selectedId && !object"
        ref="directoryButton"
        class="portal-directory-toggle"
        quaternary
        size="small"
        :aria-label="t('portal.expandDirectory')"
        @click="directoryOpen = true"
        ><AppIcon name="menu"
      /></NButton>
      <ErrorNotice :error="sources.error.value" />
      <NButton v-if="sources.error.value" text type="primary" @click="sources.refetch()">{{
        t('portal.retry')
      }}</NButton>
      <NEmpty
        v-if="!sources.isPending.value && !sources.error.value && !sources.data.value?.length"
        class="portal-empty"
        :description="t('portal.noSources')"
      />
      <template v-else-if="!selectedId">
        <div class="portal-results-heading">
          <NButton
            v-if="narrow || !directoryOpen"
            ref="directoryButton"
            class="portal-directory-toggle"
            quaternary
            size="small"
            :aria-label="t('portal.expandDirectory')"
            @click="directoryOpen = true"
            ><AppIcon name="menu"
          /></NButton>
          <strong v-if="keywords"
            >{{ t('portal.results') }}：{{ keywords }} ·
            {{ t(scope === 'all' ? 'portal.allSources' : 'portal.currentSource') }} ·
            {{
              t(
                target === 'OBJECT'
                  ? 'portal.objects'
                  : target === 'FIELD'
                    ? 'portal.fields'
                    : 'portal.all',
              )
            }}</strong
          >
          <strong v-else
            >{{ source?.name }}<template v-if="categoryLabel"> / {{ categoryLabel }}</template
            ><small>{{ t('portal.choose') }}</small></strong
          >
          <div class="portal-inline-actions">
            <NButton v-if="keywords" text size="small" @click="clearSearch">{{
              t('portal.clearSearch')
            }}</NButton
            ><NButton
              v-if="canExportDictionary"
              text
              size="small"
              type="primary"
              @click="openExport(undefined, false)"
              ><AppIcon name="download" />{{ t('portal.exportDictionary') }}</NButton
            >
          </div>
        </div>
        <ErrorNotice :error="objects.error.value" />
        <NButton v-if="objects.error.value" text type="primary" @click="objects.refetch()">{{
          t('portal.retry')
        }}</NButton>
        <div ref="listElement" class="portal-result-table">
          <ViewportTable
            :columns="columns"
            :data="objects.error.value ? [] : objects.data.value?.list || []"
            :row-key="(r: PortalObject) => r.summary.id"
            :loading="objects.isFetching.value"
            :scroll-x="800"
            table-layout="fixed"
          >
            <template #empty
              ><NEmpty :description="t(keywords ? 'portal.noResults' : 'ui.noObjects')"
            /></template>
          </ViewportTable>
        </div>
        <ListPagination
          v-model:page="page"
          v-model:page-size="pageSize"
          :total="objects.data.value?.total || 0"
          size-picker
        />
      </template>
      <template v-else>
        <ErrorNotice :error="detail.error.value" />
        <div v-if="detail.error.value" class="portal-error-actions">
          <NButton @click="detail.refetch()">{{ t('portal.retry') }}</NButton
          ><BackLink @click="backToList">{{ t('portal.back') }}</BackLink>
        </div>
        <NSpin v-if="detail.isPending.value" class="portal-empty" show />
        <template v-if="object">
          <nav class="portal-object-path">
            <NButton
              v-if="narrow || !directoryOpen"
              ref="directoryButton"
              class="portal-directory-toggle"
              quaternary
              size="small"
              :aria-label="t('portal.expandDirectory')"
              @click="directoryOpen = true"
              ><AppIcon name="menu"
            /></NButton>
            <span>{{ detailSource?.name }}</span
            ><template v-if="categoryPath"
              ><span>/</span><span>{{ categoryPath }}</span></template
            ><BackLink size="small" @click="backToList">{{ t('portal.back') }}</BackLink>
          </nav>
          <div class="portal-object-heading">
            <h1 :title="object.summary.objectName">{{ object.summary.objectName }}</h1>
            <button
              v-if="object.summary.effectiveComment"
              class="portal-object-label"
              :title="object.summary.effectiveComment || ''"
              @click="fullText(object.summary.objectName, object.summary.effectiveComment || '')"
            >
              {{ object.summary.effectiveComment }}
            </button>
            <div class="portal-inline-actions">
              <NButton v-if="queryAllowed" size="small" @click="openQuery">{{
                t('portal.query')
              }}</NButton
              ><NDropdown
                v-if="exportAllowed"
                :options="exportOptions"
                trigger="click"
                @select="(key: string) => openExport(key)"
                ><NButton type="primary" size="small"
                  ><AppIcon name="download" />{{ t('export.title')
                  }}<AppIcon name="chevron-down" /></NButton
              ></NDropdown>
            </div>
          </div>
          <NTabs v-model:value="tab" type="line" class="portal-detail-tabs">
            <template #suffix
              ><NButton
                v-if="tab === 'sample' && sampleAllowed"
                quaternary
                size="small"
                :loading="samplePanel?.busy"
                :title="t('portal.sampleRefresh')"
                :aria-label="t('portal.sampleRefresh')"
                @click="samplePanel?.refresh()"
                ><AppIcon name="refresh-cw" /></NButton
            ></template>
            <NTabPane
              name="basic"
              :tab="t('portal.basic')"
              :tab-props="tabProps(tab === 'basic')"
              display-directive="show"
            >
              <div class="portal-object-summary">
                <div class="portal-summary-pair">
                  <div>
                    <span>{{ t('portal.primaryKey') }}</span
                    ><OverflowText :text="primaryKey" />
                  </div>
                  <div v-if="object.actions.includes('DDL_EXPORT')">
                    <span>{{ t('portal.uniqueIndexes') }}</span
                    ><OverflowText :text="uniqueIndexes" />
                  </div>
                </div>
                <div class="portal-summary-pair">
                  <div>
                    <span>{{ t('portal.businessUpdated') }}</span
                    ><strong>{{ object.note.businessUpdatedAt || '' }}</strong>
                  </div>
                  <div>
                    <span>{{ t('portal.frequency') }}</span
                    ><OverflowText :text="object.note.updateFrequency || ''" />
                  </div>
                </div>
                <div class="portal-summary-description">
                  <span>{{ t('portal.description') }}</span>
                  <p>
                    {{ descriptionPreview(object.note.description) }}
                  </p>
                  <NButton
                    v-if="object.note.description || object.attachments.length"
                    text
                    type="primary"
                    size="small"
                    @click="
                      fullText(
                        object.summary.objectName + ' · ' + t('portal.description'),
                        '',
                        object.note.description,
                        object.attachments,
                      )
                    "
                    >{{ t('portal.fullText') }}</NButton
                  >
                </div>
              </div>
              <div ref="fieldsElement" class="portal-field-table">
                <ViewportTable
                  :columns="fieldColumns"
                  :data="object.structure.columns"
                  :row-key="(c: Column) => c.name"
                  :row-props="
                    (c: Column) => ({
                      class: fieldMatch(c) ? 'portal-field-match' : '',
                      'data-field-name': c.name,
                    })
                  "
                  :scroll-x="909"
                />
              </div>
            </NTabPane>
            <NTabPane
              v-if="sampleAllowed"
              name="sample"
              :tab="t('portal.samples')"
              :tab-props="tabProps(tab === 'sample')"
              display-directive="show:lazy"
              ><SamplePanel
                ref="samplePanel"
                :object-id="object.summary.id"
                :labels="labels"
                compact
            /></NTabPane>
          </NTabs>
        </template>
      </template>
    </main>
  </section>
  <CompactDrawer
    v-if="narrow"
    :show="narrow && directoryOpen"
    :title="t('portal.directory')"
    :width="360"
    keep-mounted
    @close="closeDirectory"
  >
    <div class="portal-directory portal-directory-drawer">
      <div class="portal-source-picker">
        <label>{{ t('portal.source') }}</label
        ><NSelect
          :value="sourceId || null"
          :options="sourceOptions"
          filterable
          :aria-label="t('portal.source')"
          @update:value="chooseSource"
        />
      </div>
      <ErrorNotice :error="categories.error.value" /><PortalDirectory
        v-if="sourceId"
        :source-id="sourceId"
        :categories="categories.data.value || []"
        :selected-id="selectedId"
        :category-id="categoryId"
        :selected-category="selectedCategory"
        :selected-object="selectedEntry"
        @choose="chooseObject"
        @category="chooseCategory"
      />
    </div>
  </CompactDrawer>
  <CompactDrawer
    :show="drawer === 'query'"
    :title="t('portal.queryTitle', { name: queryContext?.title || '' })"
    :width="1000"
    @close="closeAction"
  >
    <div v-if="drawer === 'query' && queryContext" class="portal-action-body portal-query">
      <QueryPanel
        ref="queryPanel"
        :source-id="queryContext.sourceId"
        :initial-sql="queryContext.sql"
        portal
      />
    </div>
  </CompactDrawer>
  <CompactDrawer
    :show="drawer === 'export'"
    :title="t('portal.exportTitle')"
    :width="exportWidth"
    compact-top
    :busy="exportPanel?.busy"
    @close="closeAction"
  >
    <div v-if="drawer === 'export'" class="portal-action-body">
      <ExportPanel
        ref="exportPanel"
        :source-id="exportSource"
        :actions="allExportActions"
        :current-object="exportObject"
        :initial-format="exportFormat"
        portal
        @drawer-width="exportWidth = $event"
        @close="closeAction"
      />
    </div>
    <template #footer><div v-if="drawer === 'export'" id="portal-export-footer" /></template>
  </CompactDrawer>
  <NModal
    :show="!!read"
    preset="card"
    :title="read?.title"
    class="portal-reading-modal"
    :style="{ width: 'min(720px, calc(100vw - 32px))' }"
    :auto-focus="true"
    @update:show="
      (show: boolean) => {
        if (!show) read = null
      }
    "
  >
    <div v-if="read" class="portal-reading-content">
      <p v-if="read.plain" class="portal-full-text">{{ read.plain }}</p>
      <DescriptionView v-if="read.rich" :text="read.rich" /><AttachmentGallery
        v-if="read.attachments.length"
        :images="read.attachments"
      />
    </div>
  </NModal>
</template>
