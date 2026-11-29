<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import { computed, h, reactive, ref, onBeforeUnmount, watch, nextTick } from 'vue'
import { useI18n } from 'vue-i18n'
import { useQuery, useQueryClient } from '@tanstack/vue-query'
import {
  NButton,
  NForm,
  NFormItem,
  NInput,
  NInputNumber,
  NSelect,
  NSpace,
  useDialog,
  useMessage,
  type DataTableColumns,
  type FormRules,
  type FormItemInst,
} from 'naive-ui'
import { api, ApiError } from '../../../shared/api/http'
import { useDraftGuard } from '../../../shared/forms/use-draft-guard'
import { useFormValidation } from '../../../shared/forms/use-form-validation'
import CompactModal from '../../../shared/ui/CompactModal.vue'
import ViewportTable from '../../../shared/ui/ViewportTable.vue'
import CompactDrawer from '../../../shared/ui/CompactDrawer.vue'
import HelpTip from '../../../shared/ui/HelpTip.vue'
import FormSwitch from '../../../shared/ui/FormSwitch.vue'
import ConfigurationHelp from './ConfigurationHelp.vue'
import ErrorNotice from '../../../shared/ui/ErrorNotice.vue'
import RuleConditionEditor from './RuleConditionEditor.vue'
import { conditionSummary, validCondition } from '../model/category-condition'
import { categoryTotal } from '../model/portal'
import type { Category, Rule, RulePreview } from '../model/contracts'
const props = defineProps<{ sourceId: string; actions: string[]; view: 'categories' | 'rules' }>()
const { t } = useI18n(),
  client = useQueryClient(),
  dialog = useDialog(),
  message = useMessage()
const mayCategory = computed(() => props.actions.includes('SYSTEM_MANAGE')),
  mayRule = computed(() => props.actions.includes('SYSTEM_MANAGE'))
const error = ref<unknown>(null),
  busy = ref(false),
  mode = ref<'category' | 'rule' | null>(null),
  editing = ref<Category | Rule | null>(null),
  preview = ref<RulePreview | null>(null)
const initial = ref(''),
  draft = reactive({
    name: '',
    parentId: null as string | null,
    sortOrder: 0,
    priority: 10,
    enabled: true,
    categoryId: null as string | null,
    condition: JSON.stringify({ field: 'NAME', operator: 'STARTS_WITH', value: '' }),
  })
const { form, required, validate, resetValidation } = useFormValidation()
const conditionItem = ref<FormItemInst | null>(null),
  validationAttempted = ref(false)
watch(
  () => draft.condition,
  async () => {
    if (!validationAttempted.value) return
    await nextTick()
    await conditionItem.value?.validate().catch(() => {})
  },
)
const formRules = computed<FormRules>(() => ({
  name: {
    ...required(t(mode.value === 'category' ? 'knowledge.categoryName' : 'knowledge.ruleName')),
    validator: (_rule, value: string) =>
      !!value?.trim() ||
      new Error(
        t(
          mode.value === 'category' ? 'categoryUi.categoryNameRequired' : 'categoryUi.nameRequired',
        ),
      ),
  },
  ...(mode.value === 'rule'
    ? {
        categoryId: {
          required: true,
          trigger: ['change', 'blur'],
          validator: (_rule, value) => !!value || new Error(t('categoryUi.categoryRequired')),
        },
        condition: {
          required: true,
          trigger: 'change',
          validator: () => {
            try {
              return (
                validCondition(JSON.parse(draft.condition)) ||
                new Error(t('categoryUi.conditionRequired'))
              )
            } catch {
              return new Error(t('error.RULE_INVALID'))
            }
          },
        },
      }
    : {}),
}))
const guard = useDraftGuard(() => !!mode.value && JSON.stringify(draft) !== initial.value)
defineExpose({ confirmClose: guard })
const categories = useQuery({
  queryKey: computed(() => ['categories', props.sourceId, 'manage', mayCategory.value]),
  queryFn: () => api<Category[]>('/datasources/' + props.sourceId + '/categories?manage=true'),
})
const rules = useQuery({
  queryKey: computed(() => ['rules', props.sourceId]),
  queryFn: () => api<Rule[]>('/datasources/' + props.sourceId + '/rules'),
  enabled: mayRule,
})
const options = computed(() =>
  (categories.data.value || [])
    .filter((c) => c.id)
    .map((c) => ({ value: c.id!, label: categoryLabel(c) })),
)
function categoryLabel(c: Category): string {
  const parent = categories.data.value?.find((p) => p.id === c.parentId)
  return parent && parent.id ? categoryLabel(parent) + ' / ' + c.name : c.name || ''
}
async function edit(kind: 'category' | 'rule', row: Category | Rule | null) {
  if (!(await guard())) return
  editing.value = row
  mode.value = kind
  error.value = null
  Object.assign(draft, {
    name: row?.name || '',
    parentId: row && 'parentId' in row ? row.parentId : null,
    sortOrder: row && 'sortOrder' in row ? row.sortOrder : 0,
    priority: row && 'priority' in row ? row.priority : 10,
    enabled: row && 'enabled' in row ? row.enabled : true,
    categoryId: row && 'categoryId' in row ? row.categoryId : null,
    condition: JSON.stringify(
      row && 'condition' in row
        ? row.condition
        : { field: 'NAME', operator: 'STARTS_WITH', value: '' },
      null,
      2,
    ),
  })
  initial.value = JSON.stringify(draft)
  validationAttempted.value = false
  resetValidation()
}
async function refresh() {
  preview.value = null
  await Promise.all([
    client.invalidateQueries({ queryKey: ['categories'] }),
    client.invalidateQueries({ queryKey: ['rules'] }),
    client.invalidateQueries({ queryKey: ['object'] }),
    client.invalidateQueries({ queryKey: ['catalog'] }),
  ])
}
async function save() {
  if (busy.value) return
  validationAttempted.value = true
  if (!(await validate())) return
  busy.value = true
  error.value = null
  try {
    let condition: unknown
    if (mode.value === 'rule') {
      try {
        condition = JSON.parse(draft.condition)
      } catch {
        throw new ApiError({ code: 'RULE_INVALID' }, 400)
      }
    }
    const body =
      mode.value === 'category'
        ? {
            name: draft.name,
            parentId: draft.parentId,
            sortOrder: draft.sortOrder,
            revision: editing.value?.revision ?? null,
          }
        : {
            name: draft.name,
            priority: draft.priority,
            enabled: draft.enabled,
            categoryId: draft.categoryId,
            condition,
            revision: editing.value?.revision ?? null,
          }
    await api(
      '/datasources/' +
        props.sourceId +
        (mode.value === 'category' ? '/categories' : '/rules') +
        (editing.value ? '/' + editing.value.id : ''),
      editing.value ? 'PUT' : 'POST',
      body,
    )
    mode.value = null
    await refresh()
    previewOpen.value = false
    message.success(() => t('knowledge.saved'))
  } catch (e) {
    error.value = e
  } finally {
    busy.value = false
  }
}
async function cancel() {
  if (busy.value) return
  if (await guard()) mode.value = null
}
function remove(kind: 'categories' | 'rules', row: Category | Rule) {
  dialog.warning({
    title: t('delete'),
    content: t(kind === 'categories' ? 'knowledge.categoryDeleteHint' : 'knowledge.deleteRule'),
    positiveText: t('delete'),
    negativeText: t('cancel'),
    onPositiveClick: async () => {
      try {
        await api(
          '/datasources/' +
            props.sourceId +
            '/' +
            kind +
            '/' +
            row.id +
            '?revision=' +
            row.revision,
          'DELETE',
        )
        await refresh()
      } catch (e) {
        error.value = e
      }
    },
  })
}
const previewOpen = ref(false)
const categoryTree = computed(() => {
  const nodes = new Map<string, Category & { children?: Category[] }>()
  for (const row of categories.data.value || []) if (row.id) nodes.set(row.id, { ...row })
  const roots: Category[] = []
  for (const row of nodes.values()) {
    const parent = row.parentId && nodes.get(row.parentId)
    if (parent) (parent.children ||= []).push(row)
    else roots.push(row)
  }
  return roots
})
const categoryColumns = computed<DataTableColumns<Category>>(() => [
  { title: t('knowledge.categoryName'), key: 'name', minWidth: 240, ellipsis: { tooltip: true } },
  {
    title: t('knowledge.count'),
    key: 'objectCount',
    width: 100,
    render: (row) => categoryTotal(categories.data.value || [], row.id),
  },
  {
    title: t('actions'),
    key: 'actions',
    fixed: 'right',
    width: 120,
    render: (row) =>
      h(
        NSpace,
        { wrap: false, size: 12 },
        {
          default: () => [
            h(
              NButton,
              { text: true, type: 'primary', size: 'small', onClick: () => edit('category', row) },
              { default: () => t('edit') },
            ),
            h(
              NButton,
              {
                text: true,
                type: 'error',
                size: 'small',
                onClick: () => remove('categories', row),
              },
              { default: () => t('delete') },
            ),
          ],
        },
      ),
  },
])
const ruleColumns = computed<DataTableColumns<Rule>>(() => [
  { title: t('knowledge.ruleName'), key: 'name', minWidth: 160, ellipsis: { tooltip: true } },
  {
    title: () =>
      h('span', { class: 'label-with-help' }, [
        t('sample.priority'),
        h(HelpTip, {
          text: t('formUi.priorityHint'),
          label: t('formUi.helpFor', { field: t('sample.priority') }),
        }),
      ]),
    key: 'priority',
    width: 110,
  },
  {
    title: t('compact.ruleCondition'),
    key: 'condition',
    minWidth: 230,
    ellipsis: { tooltip: true },
    render: (r) => conditionSummary(r.condition, t),
  },
  {
    title: t('status'),
    key: 'enabled',
    width: 80,
    render: (r) =>
      h(
        'span',
        { class: r.enabled ? 'status-enabled' : 'muted' },
        t(r.enabled ? 'enabled' : 'disabled'),
      ),
  },
  {
    title: t('knowledge.category'),
    key: 'categoryId',
    minWidth: 140,
    ellipsis: { tooltip: true },
    render: (r) => options.value.find((o) => o.value === r.categoryId)?.label || r.categoryId,
  },
  {
    title: t('actions'),
    key: 'actions',
    fixed: 'right',
    width: 120,
    render: (row) =>
      h(
        NSpace,
        { wrap: false, size: 12 },
        {
          default: () => [
            h(
              NButton,
              { text: true, type: 'primary', size: 'small', onClick: () => edit('rule', row) },
              { default: () => t('edit') },
            ),
            h(
              NButton,
              { text: true, type: 'error', size: 'small', onClick: () => remove('rules', row) },
              { default: () => t('delete') },
            ),
          ],
        },
      ),
  },
])
const previewColumns = computed<DataTableColumns<RulePreview['matches'][number]>>(() => [
  { title: t('catalog.objectName'), key: 'objectName', minWidth: 160 },
  {
    title: t('formUi.beforeCategory'),
    key: 'before',
    minWidth: 140,
    render: (r) =>
      options.value.find((o) => o.value === r.previousCategoryId)?.label ||
      t('knowledge.unclassified'),
  },
  {
    title: t('formUi.afterCategory'),
    key: 'categoryId',
    minWidth: 140,
    ellipsis: { tooltip: true },
    render: (r) =>
      options.value.find((o) => o.value === r.categoryId)?.label || t('knowledge.unclassified'),
  },
  {
    title: t('knowledge.scope'),
    key: 'origin',
    render: (r) =>
      t(
        r.origin === 'MANUAL'
          ? 'formUi.manualKept'
          : r.ruleId
            ? 'knowledge.ruleOrigin'
            : 'formUi.unmatched',
      ),
    minWidth: 160,
  },
  {
    title: t('status'),
    key: 'change',
    width: 110,
    render: (r) =>
      t(
        r.origin === 'MANUAL'
          ? 'formUi.manualKept'
          : changed(r)
            ? 'categoryUi.changed'
            : 'categoryUi.unchanged',
      ),
  },
  {
    title: t('knowledge.ruleName'),
    key: 'ruleId',
    render: (r) => rules.data.value?.find((rule) => rule.id === r.ruleId)?.name || '—',
  },
])
const previewBusy = ref(false),
  previewFilter = ref('all')
const changed = (r: RulePreview['matches'][number]) => r.previousCategoryId !== r.categoryId
const previewCounts = computed(() => {
  const rows = preview.value?.matches || []
  return {
    total: rows.length,
    matched: rows.filter((r) => !!r.ruleId).length,
    unmatched: rows.filter((r) => r.origin !== 'MANUAL' && !r.ruleId).length,
    changed: rows.filter(changed).length,
  }
})
const previewRows = computed(() =>
  (preview.value?.matches || []).filter(
    (r) =>
      previewFilter.value === 'all' ||
      (previewFilter.value === 'changed'
        ? changed(r)
        : previewFilter.value === 'matched'
          ? !!r.ruleId
          : r.origin !== 'MANUAL' && !r.ruleId),
  ),
)
async function runPreview() {
  if (previewBusy.value) return
  previewBusy.value = true
  preview.value = null
  previewFilter.value = 'all'
  previewOpen.value = true
  try {
    error.value = null
    preview.value = await api<RulePreview>(
      '/datasources/' + props.sourceId + '/rules/preview',
      'POST',
      {},
    )
    previewOpen.value = true
  } catch (e) {
    error.value = e
  } finally {
    previewBusy.value = false
  }
}
async function apply() {
  if (!preview.value) return
  busy.value = true
  try {
    await api('/datasources/' + props.sourceId + '/rules/apply', 'POST', {
      revision: preview.value.revision,
    })
    await refresh()
    previewOpen.value = false
    message.success(() => t('knowledge.saved'))
  } catch (e) {
    error.value = e
  } finally {
    busy.value = false
  }
}
function revoked() {
  previewOpen.value = false
  mode.value = null
  preview.value = null
}
window.addEventListener('idict:permissions-changed', revoked)
onBeforeUnmount(() => window.removeEventListener('idict:permissions-changed', revoked))
</script>
<template>
  <ErrorNotice :error="error || categories.error.value || rules.error.value" />
  <component
    :is="mode === 'category' ? CompactModal : CompactDrawer"
    :show="!!mode"
    :busy="busy"
    :width="mode === 'category' ? 480 : 600"
    :title="t(mode === 'category' ? 'knowledge.categories' : 'knowledge.rules')"
    @close="cancel"
    ><ConfigurationHelp :topic="mode === 'category' ? 'categories' : 'rules'" />
    <ErrorNotice :error="error" /><NForm
      ref="form"
      :model="draft"
      :rules="formRules"
      class="compact-form rule-form"
      :disabled="busy"
      label-placement="top"
      @submit.prevent="save"
      ><NFormItem
        path="name"
        :label="t(mode === 'category' ? 'knowledge.categoryName' : 'knowledge.ruleName')"
        ><NInput
          v-model:value="draft.name"
          :maxlength="128"
          :input-props="{
            'aria-label': t(mode === 'category' ? 'knowledge.categoryName' : 'knowledge.ruleName'),
          }" /></NFormItem
      ><template v-if="mode === 'category'"
        ><NFormItem :label="t('knowledge.parent')"
          ><NSelect
            v-model:value="draft.parentId"
            clearable
            :placeholder="t('knowledge.root')"
            :options="options.filter((o) => o.value !== editing?.id)"
        /></NFormItem>
        <details class="advanced-settings" :open="draft.sortOrder !== 0">
          <summary>{{ t('formUi.advanced') }} · {{ draft.sortOrder }}</summary>
          <NFormItem :label="t('knowledge.sortOrder')"
            ><NInputNumber v-model:value="draft.sortOrder" :min="0" :max="1000000"
          /></NFormItem></details></template
      ><template v-else
        ><FormSwitch v-model:value="draft.enabled" :label="t('enabled')" :disabled="busy" />
        <h3 class="form-section-title">{{ t('formUi.matching') }}</h3>
        <NFormItem path="categoryId" :label="t('knowledge.category')"
          ><NSelect
            v-model:value="draft.categoryId"
            data-testid="rule-category"
            :options="options"
            :placeholder="t('knowledge.category')" /></NFormItem
        ><NFormItem ref="conditionItem" path="condition"
          ><template #label
            ><span class="label-with-help"
              >{{ t('compact.ruleCondition')
              }}<HelpTip
                :text="t('knowledge.conditionHint')"
                :label="
                  t('formUi.helpFor', { field: t('compact.ruleCondition') })
                " /></span></template
          ><RuleConditionEditor
            :key="editing?.id || 'new'"
            v-model="draft.condition"
            :disabled="busy"
        /></NFormItem>
        <details class="advanced-settings" :open="draft.priority !== 10">
          <summary>
            {{ t('formUi.advanced') }} · {{ t('knowledge.priority') }} {{ draft.priority }}
          </summary>
          <NFormItem :label="t('knowledge.priority')"
            ><NInputNumber v-model:value="draft.priority" :min="0" :max="1000000"
          /></NFormItem>
          <p class="form-hint">{{ t('formUi.priorityHint') }}</p>
        </details>
      </template></NForm
    >
    <template #footer
      ><NSpace
        ><NButton :disabled="busy" @click="cancel">{{ t('cancel') }}</NButton
        ><NButton type="primary" :loading="busy" @click="save">{{ t('save') }}</NButton></NSpace
      ></template
    >
  </component>
  <section v-if="view === 'categories' && mayCategory" class="list-panel">
    <div class="panel-toolbar">
      <h3 class="label-with-help">
        {{ t('knowledge.categories') }}<ConfigurationHelp topic="categories" />
      </h3>
      <NButton
        size="small"
        :theme-overrides="{ heightSmall: '28px' }"
        type="primary"
        @click="edit('category', null)"
        >{{ t('create') }}</NButton
      >
    </div>
    <ViewportTable
      :columns="categoryColumns"
      :data="categoryTree"
      :row-key="(row: Category) => row.id!"
      :scroll-x="520"
      default-expand-all
    />
  </section>
  <section v-if="view === 'rules' && mayRule" class="list-panel">
    <div class="panel-toolbar">
      <h3 class="label-with-help">{{ t('knowledge.rules') }}<ConfigurationHelp topic="rules" /></h3>
      <div class="panel-actions">
        <NButton
          size="small"
          :theme-overrides="{ heightSmall: '28px' }"
          :disabled="busy || !!mode"
          :loading="previewBusy"
          @click="runPreview"
          >{{ t('knowledge.preview') }}</NButton
        ><NButton
          size="small"
          :theme-overrides="{ heightSmall: '28px' }"
          type="primary"
          @click="edit('rule', null)"
          >{{ t('create') }}</NButton
        >
      </div>
    </div>
    <ViewportTable :columns="ruleColumns" :data="rules.data.value || []" :scroll-x="820" />
  </section>
  <CompactModal
    :show="previewOpen"
    :title="t('knowledge.preview')"
    :width="1000"
    :busy="busy || previewBusy"
    class="preview-modal"
    @close="previewOpen = false"
  >
    <p class="muted preview-context">{{ t('ui.previewSaved') }}</p>
    <ErrorNotice :error="error" />
    <div class="category-preview-toolbar">
      <span>{{ t('categoryUi.previewCounts', previewCounts) }}</span>
      <NSelect
        v-model:value="previewFilter"
        :disabled="previewBusy"
        :aria-label="t('categoryUi.filterLabel')"
        :options="
          ['all', 'matched', 'unmatched', 'changed'].map((value) => ({
            value,
            label: t('categoryUi.filter.' + value),
          }))
        "
      />
    </div>
    <ViewportTable
      :columns="previewColumns"
      :data="previewRows"
      :loading="previewBusy"
      :row-key="(row: RulePreview['matches'][number]) => row.objectId"
      :scroll-x="860"
    >
      <template #empty>{{
        t(
          previewBusy
            ? 'categoryUi.loading'
            : error
              ? 'categoryUi.previewFailed'
              : preview?.matches.length
                ? 'categoryUi.noFiltered'
                : 'categoryUi.noObjects',
        )
      }}</template>
    </ViewportTable>
    <template #footer>
      <div class="preview-actions">
        <NButton :disabled="busy || previewBusy" @click="previewOpen = false">{{
          t('compact.close')
        }}</NButton>
        <NButton v-if="error" :loading="previewBusy" @click="runPreview">{{
          t('refresh')
        }}</NButton>
        <NButton v-if="preview && mayCategory" type="primary" :loading="busy" @click="apply">{{
          t('knowledge.apply')
        }}</NButton>
      </div>
    </template>
  </CompactModal>
</template>
