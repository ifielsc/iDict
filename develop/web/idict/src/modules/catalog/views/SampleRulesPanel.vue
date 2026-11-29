<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import { computed, h, reactive, ref, watch, nextTick } from 'vue'
import { useI18n } from 'vue-i18n'
import { useQuery } from '@tanstack/vue-query'
import {
  NButton,
  NForm,
  NFormItem,
  NInput,
  NInputNumber,
  NSelect,
  NSpace,
  useDialog,
  type DataTableColumns,
  type FormRules,
  type FormItemInst,
} from 'naive-ui'
import { api, ApiError } from '../../../shared/api/http'
import { useDraftGuard } from '../../../shared/forms/use-draft-guard'
import { useFormValidation } from '../../../shared/forms/use-form-validation'
import CompactDrawer from '../../../shared/ui/CompactDrawer.vue'
import CompactModal from '../../../shared/ui/CompactModal.vue'
import ViewportTable from '../../../shared/ui/ViewportTable.vue'
import HelpTip from '../../../shared/ui/HelpTip.vue'
import FormSwitch from '../../../shared/ui/FormSwitch.vue'
import SampleActionEditor from './SampleActionEditor.vue'
import ConfigurationHelp from './ConfigurationHelp.vue'
import ErrorNotice from '../../../shared/ui/ErrorNotice.vue'
import RuleConditionEditor from './RuleConditionEditor.vue'
import { conditionSummary, validCondition } from '../model/category-condition'
import type { SampleRule, SamplePreview } from '../model/samples'
const props = defineProps<{ sourceId: string }>()
const { t } = useI18n(),
  dialog = useDialog()
const previewOpen = ref(false)
const error = ref<unknown>(null),
  busy = ref(false),
  open = ref(false),
  editing = ref<SampleRule | null>(null),
  initial = ref(''),
  preview = ref<SamplePreview | null>(null)
const draft = reactive({
  name: '',
  priority: 10,
  enabled: true,
  condition: 'null',
  method: 'FIRST',
  rowLimit: 20,
  columns: '[]',
  filters: '[]',
  orderBy: '[]',
  masks: '{}',
  customSql: '',
  parameters: '[]',
})
const guard = useDraftGuard(() => open.value && JSON.stringify(draft) !== initial.value)
const { form, validate, resetValidation } = useFormValidation()
const conditionItem = ref<FormItemInst | null>(null),
  validationAttempted = ref(false)
const formRules = computed<FormRules>(() => ({
  name: {
    required: true,
    trigger: ['input', 'blur'],
    validator: (_rule, value: string) => !!value?.trim() || new Error(t('categoryUi.nameRequired')),
  },
  condition: {
    required: true,
    trigger: 'change',
    validator: () => {
      try {
        const condition = JSON.parse(draft.condition)
        return (
          condition === null ||
          validCondition(condition) ||
          new Error(t('categoryUi.conditionRequired'))
        )
      } catch {
        return new Error(t('categoryUi.jsonSyntax'))
      }
    },
  },
}))
watch(
  () => draft.condition,
  async () => {
    if (!validationAttempted.value) return
    await nextTick()
    await conditionItem.value?.validate().catch(() => {})
  },
)
defineExpose({ confirmClose: guard })
const rules = useQuery({
  queryKey: computed(() => ['sample-rules', props.sourceId]),
  queryFn: () => api<SampleRule[]>('/datasources/' + props.sourceId + '/sample-rules'),
})
const columns = computed<DataTableColumns<SampleRule>>(() => [
  { title: t('sample.ruleName'), key: 'name', ellipsis: { tooltip: true } },
  { title: t('sample.priority'), key: 'priority', width: 70 },
  {
    title: t('enabled'),
    key: 'enabled',
    width: 60,
    render: (r) =>
      h(
        'span',
        { class: r.enabled ? 'status-enabled' : 'muted' },
        t(r.enabled ? 'enabled' : 'disabled'),
      ),
  },
  {
    title: t('sample.condition'),
    key: 'condition',
    render: (r) => {
      if (!r.condition) return t('sample.defaultRule')
      return conditionSummary(r.condition, t)
    },
    ellipsis: { tooltip: true },
  },
  {
    title: t('actions'),
    key: 'actions',
    fixed: 'right',
    width: 120,
    render: (r) =>
      h(
        NSpace,
        { wrap: false, size: 8 },
        {
          default: () => [
            h(
              NButton,
              { text: true, type: 'primary', size: 'small', onClick: () => edit(r) },
              { default: () => t('edit') },
            ),
            h(
              NButton,
              { text: true, type: 'error', size: 'small', onClick: () => remove(r) },
              { default: () => t('delete') },
            ),
          ],
        },
      ),
  },
])
const previewColumns = computed<DataTableColumns<SamplePreview['matches'][number]>>(() => [
  { title: t('catalog.objectName'), key: 'objectName' },
  { title: t('sample.ruleName'), key: 'ruleName', render: (r) => r.ruleName ?? '—' },
  {
    title: t('status'),
    key: 'state',
    render: (r) =>
      t((['CONFIGURED', 'NOT_CONFIGURED'].includes(r.state) ? 'sampleState.' : 'error.') + r.state),
  },
])
async function edit(row: SampleRule | null) {
  if (!(await guard())) return
  editing.value = row
  open.value = true
  error.value = null
  Object.assign(draft, {
    name: row?.name ?? '',
    priority: row?.priority ?? 10,
    enabled: row?.enabled ?? true,
    condition: JSON.stringify(row?.condition ?? null, null, 2),
    method: row?.action.method ?? 'FIRST',
    rowLimit: row?.action.rowLimit ?? 20,
    customSql: row?.action.customSql ?? '',
    columns: JSON.stringify(row?.action.columns ?? []),
    filters: JSON.stringify(row?.action.filters ?? [], null, 2),
    orderBy: JSON.stringify(row?.action.orderBy ?? [], null, 2),
    masks: JSON.stringify(row?.action.masks ?? {}, null, 2),
    parameters: JSON.stringify(row?.action.parameters ?? [], null, 2),
  })
  initial.value = JSON.stringify(draft)
  validationAttempted.value = false
  resetValidation()
}
async function save() {
  if (busy.value) return
  validationAttempted.value = true
  if (!(await validate())) return
  busy.value = true
  error.value = null
  try {
    let condition, action
    try {
      condition = JSON.parse(draft.condition)
      action = {
        rowLimit: draft.rowLimit,
        method: draft.method,
        masks: JSON.parse(draft.masks),
        columns: draft.method === 'SQL' ? [] : JSON.parse(draft.columns),
        filters: draft.method === 'SQL' ? [] : JSON.parse(draft.filters),
        orderBy: draft.method === 'ORDERED' ? JSON.parse(draft.orderBy) : [],
        customSql: draft.method === 'SQL' ? draft.customSql : null,
        parameters: draft.method === 'SQL' ? JSON.parse(draft.parameters) : [],
      }
    } catch {
      throw new ApiError({ code: 'RULE_INVALID' }, 400)
    }
    await api(
      '/datasources/' +
        props.sourceId +
        '/sample-rules' +
        (editing.value ? '/' + editing.value.id : ''),
      editing.value ? 'PUT' : 'POST',
      {
        name: draft.name,
        priority: draft.priority,
        enabled: draft.enabled,
        condition,
        action,
        revision: editing.value?.revision ?? null,
      },
    )
    open.value = false
    preview.value = null
    await rules.refetch()
  } catch (e) {
    error.value = e
  } finally {
    busy.value = false
  }
}
async function close() {
  if (busy.value) return
  if (await guard()) open.value = false
}
async function showPreview() {
  error.value = null
  try {
    preview.value = await api<SamplePreview>(
      '/datasources/' + props.sourceId + '/sample-rules/preview',
      'POST',
      {},
    )
    previewOpen.value = true
  } catch (e) {
    error.value = e
  }
}
function remove(row: SampleRule) {
  dialog.warning({
    title: t('delete'),
    content: t('sample.deleteRule') + '\n' + t('formUi.cacheImpact'),
    positiveText: t('delete'),
    negativeText: t('cancel'),
    onPositiveClick: async () => {
      try {
        await api(
          '/datasources/' +
            props.sourceId +
            '/sample-rules/' +
            row.id +
            '?revision=' +
            row.revision,
          'DELETE',
        )
        if (editing.value?.id === row.id) open.value = false
        preview.value = null
        await rules.refetch()
      } catch (e) {
        error.value = e
      }
    },
  })
}
</script>
<template>
  <section class="sample-rule-list">
    <div class="panel-toolbar">
      <h3 class="label-with-help">{{ t('sample.rules') }}<ConfigurationHelp topic="samples" /></h3>
      <div class="panel-actions">
        <NButton
          size="small"
          :theme-overrides="{ heightSmall: '28px' }"
          :disabled="busy || open"
          @click="showPreview"
          >{{ t('sample.previewRules') }}</NButton
        ><NButton
          size="small"
          :theme-overrides="{ heightSmall: '28px' }"
          type="primary"
          @click="edit(null)"
          >{{ t('sample.addRule') }}</NButton
        >
      </div>
    </div>
    <ErrorNotice :error="error || rules.error.value" /><ViewportTable
      :columns="columns"
      :data="rules.data.value || []"
      :scroll-x="760"
    />
  </section>
  <CompactDrawer
    :show="open"
    :title="t('sample.rule')"
    :busy="busy"
    :width="draft.method === 'SQL' ? 680 : 600"
    @close="close"
  >
    <ConfigurationHelp topic="samples" />
    <ErrorNotice :error="error" /><NForm
      ref="form"
      :model="draft"
      :rules="formRules"
      label-placement="top"
      :disabled="busy"
      size="small"
      class="sample-rule-editor compact-form rule-form"
      @submit.prevent="save"
    >
      <h3 class="form-section-title">{{ t('formUi.basics') }}</h3>
      <NFormItem path="name" :label="t('sample.ruleName')"
        ><NInput
          v-model:value="draft.name"
          :maxlength="128"
          :input-props="{ 'aria-label': t('sample.ruleName') }"
      /></NFormItem>
      <FormSwitch v-model:value="draft.enabled" :label="t('enabled')" :disabled="busy" />
      <h3 class="form-section-title">{{ t('formUi.matching') }}</h3>
      <NFormItem ref="conditionItem" path="condition"
        ><template #label
          ><span class="label-with-help"
            >{{ t('sample.condition')
            }}<HelpTip
              :text="t('sample.conditionHint')"
              :label="t('formUi.helpFor', { field: t('sample.condition') })" /></span></template
        ><RuleConditionEditor
          :key="editing?.id || 'new'"
          v-model="draft.condition"
          nullable
          :disabled="busy"
      /></NFormItem>

      <h3 class="form-section-title">{{ t('formUi.collection') }}</h3>
      <div class="form-grid">
        <NFormItem :label="t('sample.method')"
          ><NSelect
            v-model:value="draft.method"
            style="width: 100%"
            :options="
              ['FIRST', 'ORDERED', 'SQL'].map((value) => ({ value, label: t('sample.' + value) }))
            " /></NFormItem
        ><NFormItem :label="t('sample.rowLimit')"
          ><NInputNumber v-model:value="draft.rowLimit" :min="1" :max="1000"
        /></NFormItem>
      </div>
      <p v-if="draft.method === 'FIRST'" class="form-hint">{{ t('formUi.firstHint') }}</p>
      <template v-if="draft.method === 'SQL'"
        ><NFormItem :label="t('sample.sql')"
          ><NInput
            v-model:value="draft.customSql"
            type="textarea"
            :autosize="{ minRows: 4 }"
            :maxlength="16384" /></NFormItem
      ></template>
      <SampleActionEditor
        v-model:columns="draft.columns"
        v-model:filters="draft.filters"
        v-model:order-by="draft.orderBy"
        v-model:masks="draft.masks"
        v-model:parameters="draft.parameters"
        :source-id="sourceId"
        :method="draft.method"
        :disabled="busy"
      />
      <details class="advanced-settings" :open="draft.priority !== 10">
        <summary>
          {{ t('formUi.advanced') }} · {{ t('sample.priority') }} {{ draft.priority }}
        </summary>
        <NFormItem :label="t('sample.priority')"
          ><NInputNumber v-model:value="draft.priority" :min="0" :max="1000000"
        /></NFormItem>
        <p class="form-hint">{{ t('formUi.priorityHint') }}</p>
      </details>
      <p class="form-hint cache-impact">{{ t('formUi.cacheImpact') }}</p>
    </NForm>
    <template #footer
      ><NSpace
        ><NButton :disabled="busy" @click="close">{{ t('cancel') }}</NButton
        ><NButton type="primary" :loading="busy" @click="save">{{ t('save') }}</NButton></NSpace
      ></template
    >
  </CompactDrawer>
  <CompactModal
    :show="previewOpen"
    :title="t('sample.previewRules')"
    :width="900"
    class="preview-modal"
    @close="previewOpen = false"
  >
    <ViewportTable :columns="previewColumns" :data="preview?.matches || []" :scroll-x="640" />
    <template #footer
      ><NButton @click="previewOpen = false">{{ t('compact.close') }}</NButton></template
    >
  </CompactModal>
</template>
