<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import { computed, h, ref } from 'vue'
import { useQuery } from '@tanstack/vue-query'
import { useI18n } from 'vue-i18n'
import { useRouter } from 'vue-router'
import { NButton, NCard, NSelect, NSkeleton, type DataTableColumns } from 'naive-ui'
import { api } from '../../../shared/api/http'
import AppIcon from '../../../shared/ui/AppIcon.vue'
import HelpTip from '../../../shared/ui/HelpTip.vue'
import ErrorNotice from '../../../shared/ui/ErrorNotice.vue'
import CompactDrawer from '../../../shared/ui/CompactDrawer.vue'
import ViewportTable from '../../../shared/ui/ViewportTable.vue'
import type { Overview, OverviewTask } from '../model/overview'
const { t, locale } = useI18n(),
  router = useRouter()
const summary = useQuery({
  queryKey: ['admin-overview'],
  queryFn: () => api<Overview>('/admin/overview'),
  staleTime: 0,
})
const data = computed(() => summary.data.value)
const format = (value: number | undefined) =>
  value === undefined ? '—' : new Intl.NumberFormat(locale.value).format(value)
const metrics = computed(() => [
  {
    key: 'sources',
    icon: 'database' as const,
    value: data.value?.sourceCount,
    note: t('overviewUi.connected'),
  },
  {
    key: 'objects',
    icon: 'table' as const,
    value: data.value ? data.value.tableCount + data.value.viewCount : undefined,
    note: data.value
      ? t('overviewUi.objectBreakdown', {
          tables: format(data.value.tableCount),
          views: format(data.value.viewCount),
        })
      : '—',
    help: 'objectHint',
  },
  {
    key: 'fields',
    icon: 'panel' as const,
    value: data.value?.fieldCount,
    note: t('overviewUi.collectedFields'),
  },
  {
    key: 'samples',
    icon: 'book' as const,
    value: data.value?.sampledObjectCount,
    help: 'sampleHint',
    note: data.value
      ? t('overviewUi.coverage', {
          percent: data.value.sampleEligibleCount
            ? Math.round((data.value.sampledObjectCount / data.value.sampleEligibleCount) * 100)
            : 0,
          total: format(data.value.sampleEligibleCount),
        })
      : '—',
  },
])
type Destination = 'collect' | 'rules' | 'uncategorized' | 'tasks' | 'failed' | 'running'
const destination = ref<Destination | null>(null),
  selectedSource = ref<string | null>(null),
  accessOpen = ref(false)
const failures = computed(
  () =>
    new Set(
      data.value?.attentionTasks.filter((x) => x.status !== 'RUNNING').map((x) => x.sourceId),
    ),
)
const running = computed(
  () =>
    new Set(
      data.value?.attentionTasks.filter((x) => x.status === 'RUNNING').map((x) => x.sourceId),
    ),
)
const sourceOptions = computed(() =>
  (data.value?.sources || [])
    .filter((s) =>
      destination.value === 'uncategorized'
        ? s.uncategorizedCount > 0
        : destination.value === 'failed'
          ? failures.value.has(s.id)
          : destination.value === 'running'
            ? running.value.has(s.id)
            : true,
    )
    .map((s) => ({ label: s.name, value: s.id })),
)
function go(source: string, target: Destination) {
  destination.value = null
  void router.push({
    path: '/admin/catalog/' + source,
    query: { tab: target === 'rules' || target === 'uncategorized' ? 'rules' : 'tasks' },
  })
}
function choose(target: Destination) {
  destination.value = target
  selectedSource.value = null
  if (sourceOptions.value.length === 1) go(sourceOptions.value[0]!.value, target)
}
const steps = computed(() => [
  { key: 'connect', action: 'manageSources', run: () => router.push('/admin/datasources') },
  { key: 'collect', action: 'chooseSource', run: () => choose('collect') },
  { key: 'curate', action: 'configure', run: () => choose('rules') },
  {
    key: 'share',
    action: 'access',
    run: () => {
      accessOpen.value = true
    },
  },
])
const columns = computed<DataTableColumns<OverviewTask>>(() => [
  {
    title: t('overviewUi.source'),
    key: 'sourceName',
    minWidth: 130,
    ellipsis: { tooltip: true },
    render: (row) =>
      h(
        NButton,
        {
          text: true,
          class: 'overview-source-link',
          title: row.sourceName,
          onClick: () => go(row.sourceId, 'tasks'),
        },
        { default: () => row.sourceName },
      ),
  },
  {
    title: t('overviewUi.task'),
    key: 'taskType',
    width: locale.value === 'en' ? 122 : 96,
    ellipsis: { tooltip: true },
    render: (row) => t('taskType.' + row.taskType),
  },
  {
    title: t('overviewUi.status'),
    key: 'status',
    width: locale.value === 'en' ? 115 : 88,
    ellipsis: { tooltip: true },
    render: (row) =>
      h(
        'span',
        {
          class: [
            'overview-status',
            row.status === 'SUCCESS'
              ? 'is-success'
              : row.status === 'PARTIAL_SUCCESS'
                ? 'is-partial'
                : 'is-failed',
          ],
          title: t('task.' + row.status),
        },
        [h('i', { 'aria-hidden': 'true' }), t('task.' + row.status)],
      ),
  },
  {
    title: t('overviewUi.finished'),
    key: 'finishedAt',
    width: 110,
    render: (row) =>
      h(
        'time',
        { title: row.finishedAt || '', dateTime: row.finishedAt || '', class: 'overview-time' },
        row.finishedAt?.slice(5, 16).replace('T', ' ') || '—',
      ),
  },
])
function addSource() {
  destination.value = null
  void router.push({ path: '/admin/datasources', query: { create: '1' } })
}
</script>
<template>
  <div class="overview-page">
    <section class="overview-heading">
      <div>
        <h1>{{ t('overview') }}</h1>
        <p class="muted">{{ t('overviewUi.intro') }}</p>
      </div>
      <div class="overview-actions">
        <NButton size="small" @click="router.push('/portal')">{{ t('openCatalog') }}</NButton
        ><NButton size="small" type="primary" @click="addSource">{{ t('source.create') }}</NButton>
      </div>
    </section>
    <div v-if="summary.error.value" class="overview-error">
      <ErrorNotice :error="summary.error.value" /><NButton
        size="small"
        @click="summary.refetch()"
        >{{ t('overviewUi.retry') }}</NButton
      >
    </div>
    <div class="overview-metrics" :aria-busy="summary.isPending.value">
      <NCard v-for="metric in metrics" :key="metric.key" class="overview-metric">
        <div class="overview-metric-label">
          <span>{{ t('overviewUi.' + metric.key) }}</span
          ><HelpTip v-if="metric.help" :text="t('overviewUi.' + metric.help)" />
        </div>
        <AppIcon :name="metric.icon" class="overview-metric-icon" />
        <div class="overview-value">
          <NSkeleton v-if="summary.isPending.value" width="64px" height="32px" /><template v-else>{{
            format(metric.value)
          }}</template>
        </div>
        <div class="overview-note">{{ metric.note }}</div>
      </NCard>
    </div>
    <NCard class="overview-guide">
      <div class="overview-section-heading">
        <h2>{{ t('overviewUi.guide') }}</h2>
        <span class="overview-note">{{ t('overviewUi.guideNote') }}</span>
      </div>
      <p v-if="data?.sourceCount === 0" class="overview-empty-hint">
        {{ t('overviewUi.emptyHint') }}
      </p>
      <div class="overview-steps">
        <div v-for="(step, index) in steps" :key="step.key" class="overview-step">
          <div class="overview-step-title">
            <span class="overview-step-number">0{{ index + 1 }}</span
            ><strong>{{ t('overviewUi.' + step.key) }}</strong>
          </div>
          <p class="muted">{{ t('overviewUi.' + step.key + 'Hint') }}</p>
          <NButton
            text
            type="primary"
            size="small"
            :disabled="!data && (step.key === 'collect' || step.key === 'curate')"
            @click="step.run"
            >{{ t('overviewUi.' + step.action) }} →</NButton
          >
        </div>
      </div>
    </NCard>
    <div class="overview-lower">
      <NCard class="overview-recent"
        ><div class="overview-section-heading">
          <h2>{{ t('overviewUi.recent') }}</h2>
          <div class="overview-record-actions">
            <NButton
              quaternary
              circle
              size="tiny"
              :title="t('overviewUi.refresh')"
              :aria-label="t('overviewUi.refresh')"
              :loading="summary.isFetching.value"
              @click="summary.refetch()"
              ><AppIcon name="refresh-cw" /></NButton
            ><NButton
              text
              type="primary"
              size="small"
              :disabled="!data?.sourceCount"
              @click="choose('tasks')"
              >{{ t('overviewUi.records') }} →</NButton
            >
          </div>
        </div>
        <ViewportTable
          natural
          :columns="columns"
          :data="data?.recentTasks || []"
          :loading="summary.isPending.value"
          :row-key="(row: OverviewTask) => row.id"
          :single-line="true"
          :bordered="false"
          ><template #empty
            ><span class="overview-empty">{{
              summary.error.value ? '—' : t('overviewUi.noTasks')
            }}</span></template
          ></ViewportTable
        >
      </NCard>
      <NCard class="overview-attention"
        ><div class="overview-section-heading">
          <h2>{{ t('overviewUi.attention') }}</h2>
        </div>
        <NSkeleton v-if="summary.isPending.value" :repeat="2" text />
        <div v-else-if="data" class="overview-attention-list">
          <div v-if="data.uncategorizedCount" class="overview-attention-row">
            <AppIcon name="book" class="overview-attention-icon" />
            <div>
              <strong>{{
                t('overviewUi.uncategorized', { count: format(data.uncategorizedCount) })
              }}</strong>
              <p>{{ t('overviewUi.categorizeHint') }}</p>
            </div>
            <NButton text type="primary" size="small" @click="choose('uncategorized')"
              >{{ t('overviewUi.categorize') }} →</NButton
            >
          </div>
          <div v-if="failures.size" class="overview-attention-row">
            <AppIcon name="help" class="overview-attention-icon is-failed" />
            <div>
              <strong>{{ t('overviewUi.failed', { count: format(failures.size) }) }}</strong>
              <p>{{ t('overviewUi.failedHint') }}</p>
            </div>
            <NButton text type="primary" size="small" @click="choose('failed')"
              >{{ t('overviewUi.view') }} →</NButton
            >
          </div>
          <div v-if="running.size" class="overview-attention-row">
            <AppIcon name="refresh" class="overview-attention-icon" />
            <div>
              <strong>{{ t('overviewUi.running', { count: format(running.size) }) }}</strong>
              <p>{{ t('overviewUi.runningHint') }}</p>
            </div>
            <NButton text type="primary" size="small" @click="choose('running')"
              >{{ t('overviewUi.view') }} →</NButton
            >
          </div>
          <p
            v-if="!data.uncategorizedCount && !failures.size && !running.size"
            class="overview-empty"
          >
            {{ t('overviewUi.clear') }}
          </p>
        </div>
        <p v-else class="overview-empty">—</p>
      </NCard>
    </div>
    <CompactDrawer
      :show="destination !== null"
      :title="t('overviewUi.chooseSource')"
      :width="480"
      compact-top
      @close="destination = null"
    >
      <template v-if="sourceOptions.length"
        ><p class="muted">{{ t('overviewUi.chooseHint') }}</p>
        <NSelect
          v-model:value="selectedSource"
          filterable
          :options="sourceOptions"
          :placeholder="t('overviewUi.chooseSource')"
          :aria-label="t('overviewUi.chooseSource')"
      /></template>
      <p v-else class="muted">{{ t('overviewUi.sourceRequired') }}</p>
      <template #footer
        ><NButton
          v-if="sourceOptions.length"
          type="primary"
          :disabled="!selectedSource"
          @click="selectedSource && destination && go(selectedSource, destination)"
          >{{ t('overviewUi.continue') }}</NButton
        ><NButton v-else type="primary" @click="addSource">{{
          t('source.create')
        }}</NButton></template
      >
    </CompactDrawer>
    <CompactDrawer
      :show="accessOpen"
      :title="t('overviewUi.access')"
      :width="480"
      compact-top
      @close="accessOpen = false"
      ><p class="muted">{{ t('overviewUi.accessHint') }}</p>
      <div class="overview-actions">
        <NButton @click="router.push('/admin/roles')">{{ t('manageRoles') }}</NButton
        ><NButton @click="router.push('/admin/users')">{{ t('manageUsers') }}</NButton>
      </div></CompactDrawer
    >
  </div>
</template>
<style scoped src="./overview.css"></style>
