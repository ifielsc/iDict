<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import { computed, ref, reactive, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { useQuery } from '@tanstack/vue-query'
import {
  NButton,
  NForm,
  NFormItem,
  NInput,
  NInputNumber,
  NSelect,
  NTabs,
  NTab,
  useDialog,
  useMessage,
} from 'naive-ui'
import { api } from '../../../shared/api/http'
import FormSwitch from '../../../shared/ui/FormSwitch.vue'
import { tabProps } from '../../../shared/ui/tabs'
import { useDraftGuard } from '../../../shared/forms/use-draft-guard'
import ErrorNotice from '../../../shared/ui/ErrorNotice.vue'
import type { Schedule } from '../model/samples'
const props = defineProps<{ sourceId: string }>()
const { t } = useI18n(),
  dialog = useDialog(),
  message = useMessage()
const types = ['METADATA_SYNC', 'SAMPLE_SYNC']
const type = ref('METADATA_SYNC'),
  editing = ref<Schedule | null>(null)
const error = ref<unknown>(null),
  busy = ref(false),
  previewing = ref(false),
  initial = ref(''),
  preview = ref<string[]>([])
const draft = reactive({ cron: '0 0 2 * * *', enabled: false })
const frequency = ref('daily'),
  time = ref('02:00'),
  minute = ref(0),
  weekday = ref(1)
const weekdays = ['sun', 'mon', 'tue', 'wed', 'thu', 'fri', 'sat']
const dirty = computed(() => !!initial.value && initial.value !== JSON.stringify(draft))
const guard = useDraftGuard(() => dirty.value)
async function confirmClose() {
  return !busy.value && !previewing.value && (await guard())
}
defineExpose({ confirmClose })
const schedules = useQuery({
  queryKey: computed(() => ['schedules', props.sourceId]),
  queryFn: () => api<Schedule[]>('/datasources/' + props.sourceId + '/schedules'),
})
const disabled = computed(
  () => busy.value || previewing.value || schedules.isPending.value || !!schedules.error.value,
)
function load() {
  editing.value = schedules.data.value?.find((r) => r.taskType === type.value) || null
  Object.assign(draft, {
    cron: editing.value?.cron || '0 0 2 * * *',
    enabled: editing.value?.enabled ?? false,
  })
  initial.value = JSON.stringify(draft)
  preview.value = []
  error.value = null
  const parts = draft.cron.trim().split(/\s+/)
  frequency.value = 'customCron'
  if (parts[0] === '0' && /^\d+$/.test(parts[1] || '') && parts[3] === '*' && parts[4] === '*') {
    minute.value = Number(parts[1])
    if (parts[2] === '*' && parts[5] === '*') frequency.value = 'hourly'
    else if (/^\d+$/.test(parts[2] || '')) {
      time.value = parts[2]!.padStart(2, '0') + ':' + parts[1]!.padStart(2, '0')
      if (parts[5] === '*') frequency.value = 'daily'
      else if (/^[0-6]$/.test(parts[5] || '')) {
        frequency.value = 'weekly'
        weekday.value = Number(parts[5])
      }
    }
  }
}
watch(
  schedules.data,
  () => {
    if (!schedules.data.value) return
    if (!initial.value && schedules.data.value?.length)
      type.value = schedules.data.value[0]!.taskType
    if (!dirty.value) load()
  },
  { immediate: true },
)
watch(
  () => props.sourceId,
  () => {
    initial.value = ''
    preview.value = []
    editing.value = null
  },
)
watch(
  () => draft.cron,
  () => {
    preview.value = []
  },
)
async function choose(value: string) {
  if (value === type.value || disabled.value || !(await confirmClose())) return
  type.value = value
  load()
}
function generate() {
  const [hour, min] = time.value.split(':').map(Number)
  if (frequency.value === 'hourly') draft.cron = `0 ${minute.value ?? 0} * * * *`
  else if (frequency.value !== 'customCron' && Number.isFinite(hour) && Number.isFinite(min))
    draft.cron = `0 ${min} ${hour} * * ${frequency.value === 'weekly' ? weekday.value : '*'}`
}
function changeFrequency(value: string) {
  frequency.value = value
  generate()
}
async function save() {
  if (disabled.value) return
  busy.value = true
  error.value = null
  try {
    await api(
      '/datasources/' +
        props.sourceId +
        '/schedules' +
        (editing.value ? '/' + editing.value.id : ''),
      editing.value ? 'PUT' : 'POST',
      { ...draft, taskType: type.value, revision: editing.value?.revision ?? null },
    )
    initial.value = JSON.stringify(draft)
    await schedules.refetch()
    load()
    message.success(() => t('saved'))
  } catch (e) {
    error.value = e
  } finally {
    busy.value = false
  }
}
async function showPreview() {
  if (disabled.value) return
  previewing.value = true
  error.value = null
  preview.value = []
  try {
    preview.value = await api<string[]>(
      '/datasources/' + props.sourceId + '/schedules/preview',
      'POST',
      { cron: draft.cron },
    )
  } catch (e) {
    error.value = e
  } finally {
    previewing.value = false
  }
}
async function reset() {
  if (await confirmClose()) load()
}
function remove() {
  const row = editing.value
  if (!row || disabled.value) return
  dialog.warning({
    title: t('formUi.deletePlan'),
    content: t('sample.deleteSchedule'),
    positiveText: t('delete'),
    negativeText: t('cancel'),
    onPositiveClick: async () => {
      busy.value = true
      error.value = null
      try {
        await api(
          '/datasources/' + props.sourceId + '/schedules/' + row.id + '?revision=' + row.revision,
          'DELETE',
        )
        initial.value = JSON.stringify(draft)
        await schedules.refetch()
        load()
      } catch (e) {
        error.value = e
      } finally {
        busy.value = false
      }
    },
  })
}
function day(value: string) {
  const [year, month, date] = value.slice(0, 10).split('-').map(Number)
  return weekdays[new Date(year!, month! - 1, date!).getDay()]!
}
</script>
<template>
  <section class="schedule-workspace">
    <NTabs class="schedule-types" type="line" :value="type" @update:value="choose">
      <NTab
        v-for="value in types"
        :key="value"
        v-bind="tabProps(type === value)"
        :name="value"
        :disabled="disabled"
        >{{ t('taskType.' + value) }}</NTab
      >
    </NTabs>
    <div class="schedule-content">
      <ErrorNotice :error="error || schedules.error.value" />
      <NForm
        class="compact-form schedule-form"
        label-placement="top"
        :disabled="disabled"
        @submit.prevent="save"
      >
        <div class="schedule-plan-heading">
          <h3>{{ t('formUi.' + (type === 'METADATA_SYNC' ? 'metadataPlan' : 'samplePlan')) }}</h3>
          <FormSwitch
            v-model:value="draft.enabled"
            :label="t('formUi.enablePlan')"
            :disabled="disabled"
          />
        </div>
        <div class="form-grid">
          <NFormItem :label="t('formUi.frequency')"
            ><NSelect
              :value="frequency"
              :options="
                ['daily', 'weekly', 'hourly', 'customCron'].map((value) => ({
                  value,
                  label: t('formUi.' + value),
                }))
              "
              :aria-label="t('formUi.frequency')"
              @update:value="changeFrequency"
          /></NFormItem>
          <NFormItem
            v-if="frequency === 'daily' || frequency === 'weekly'"
            :label="t('formUi.executionTime')"
            ><input
              v-model="time"
              class="schedule-time-input"
              type="time"
              :disabled="disabled"
              :aria-label="t('formUi.executionTime')"
              @change="generate"
          /></NFormItem>
          <NFormItem v-if="frequency === 'hourly'" :label="t('formUi.minute')"
            ><NInputNumber
              v-model:value="minute"
              :min="0"
              :max="59"
              :precision="0"
              @update:value="generate"
          /></NFormItem>
          <NFormItem v-if="frequency === 'weekly'" :label="t('formUi.weekday')"
            ><NSelect
              v-model:value="weekday"
              :options="weekdays.map((name, value) => ({ value, label: t('formUi.' + name) }))"
              @update:value="generate"
          /></NFormItem>
        </div>
        <details class="advanced-settings" :open="frequency === 'customCron'">
          <summary>{{ t('formUi.advanced') }} · Cron</summary>
          <NFormItem label="Cron"
            ><NInput
              v-model:value="draft.cron"
              :readonly="frequency !== 'customCron'"
              :maxlength="128"
              :input-props="{ 'aria-label': 'Cron' }"
          /></NFormItem>
        </details>
      </NForm>
      <section class="schedule-preview" :aria-label="t('formUi.nextFive')">
        <div class="panel-toolbar">
          <h3>{{ t('formUi.nextFive') }}</h3>
          <NButton
            text
            type="primary"
            size="small"
            :disabled="disabled"
            :loading="previewing"
            @click="showPreview"
            >{{ t('sample.previewTimes') }}</NButton
          >
        </div>
        <p class="form-hint">{{ t('formUi.serverTime') }}</p>
        <ol v-if="preview.length" class="execution-times">
          <li v-for="(value, index) in preview" :key="value">
            <span class="execution-number">{{ index + 1 }}</span>
            <span>{{ value.slice(0, 10) }}</span
            ><span class="muted">{{ t('formUi.' + day(value)) }}</span>
            <time>{{ value.slice(11) }}</time
            ><small>{{ index === 0 ? t('formUi.next') : '' }}</small>
          </li>
        </ol>
        <p v-else class="form-hint">{{ t('formUi.previewStale') }}</p>
      </section>
    </div>
    <div class="schedule-footer">
      <NButton v-if="editing" text type="error" :disabled="disabled" @click="remove">{{
        t('formUi.deletePlan')
      }}</NButton>
      <div class="panel-actions">
        <NButton :disabled="disabled || !dirty" @click="reset">{{ t('ui.reset') }}</NButton
        ><NButton type="primary" :loading="busy" :disabled="disabled" @click="save">{{
          t('formUi.savePlan')
        }}</NButton>
      </div>
    </div>
  </section>
</template>
