<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import { computed, h, onBeforeUnmount, reactive, ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { useQuery, useQueryClient } from '@tanstack/vue-query'
import {
  NAlert,
  NCheckbox,
  NCheckboxGroup,
  NButton,
  NForm,
  NFormItem,
  NInput,
  NSelect,
  NRadioGroup,
  NRadioButton,
  NTab,
  NTabs,
  NTag,
  useDialog,
  useMessage,
  type DataTableColumns,
  type FormRules,
} from 'naive-ui'
import { api, type Page } from '../../../shared/api/http'
import ErrorNotice from '../../../shared/ui/ErrorNotice.vue'
import ViewportTable from '../../../shared/ui/ViewportTable.vue'
import ListPagination from '../../../shared/ui/ListPagination.vue'
import { tabProps } from '../../../shared/ui/tabs'
import { useDraftGuard } from '../../../shared/forms/use-draft-guard'
import { useFormValidation } from '../../../shared/forms/use-form-validation'
import { useAuth } from '../../auth/public/session'
import { roleDisplayName } from '../model/role-name'
import type { IdentityRow } from '../model/contracts'
interface Grant {
  id: string
  roleId: string
  action: string
  effect: string
  scopeType: string
  sourceId: string | null
  schemaKey: string | null
  resourceKey: string | null
  revision: string
}
interface GrantGroup extends Grant {
  grants: Grant[]
  legacy: boolean
}
interface Target {
  id: string
  name: string
  schemas: { key: string; name: string }[]
  objects: { id: string; resourceKey: string; name: string; type: string; schemaKey: string }[]
}
interface Preview {
  allowed: boolean
  reason: string
  matching: Grant[]
  readMatching: Grant[]
}

const props = defineProps<{ roleId: string; roleCode?: string; roleName?: string }>()
const { t, locale } = useI18n(),
  client = useQueryClient(),
  dialog = useDialog(),
  message = useMessage(),
  auth = useAuth()
const scopes: Record<string, string[]> = Object.fromEntries(
  ['RESOURCE_READ', 'SAMPLE_READ', 'QUERY_EXECUTE', 'DOCUMENT_EXPORT', 'DDL_EXPORT'].map(
    (action) => [action, ['DATASOURCE', 'SCHEMA', 'OBJECT']],
  ),
)
const previewScopes: Record<string, string[]> = { ...scopes, SYSTEM_MANAGE: ['GLOBAL'] }
const tab = ref<'rules' | 'preview'>('rules'),
  formOpen = ref(false),
  editing = ref<GrantGroup | null>(null)
const busy = ref(false),
  error = ref<unknown>(null),
  initial = ref('')
const draft = reactive({
  actions: ['RESOURCE_READ'] as string[],
  effect: 'ALLOW',
  scopeType: 'DATASOURCE',
  sourceId: null as string | null,
  schemaKey: null as string | null,
  resourceKey: null as string | null,
})
const filter = reactive({ text: '', action: null as string | null, effect: null as string | null })
const page = ref(1),
  size = ref(20)
const { form, required, validate, resetValidation } = useFormValidation()
const rules = computed<FormRules>(() => ({
  actions: {
    required: true,
    type: 'array',
    min: 1,
    message: t('identity.chooseActions'),
    trigger: 'change',
  },
  sourceId: required(t('source.title')),
  schemaKey: required(t('source.schema')),
  resourceKey: required(t('catalog.objectName')),
}))
const guard = useDraftGuard(
  () => !!auth.user && formOpen.value && JSON.stringify(draft) !== initial.value,
)
async function confirmClose() {
  return !busy.value && (await guard())
}
defineExpose({ confirmClose, save, cancel, formOpen, busy, tab })
const grants = useQuery({
  queryKey: computed(() => ['grants', props.roleId]),
  queryFn: () => api<Grant[]>('/admin/roles/' + props.roleId + '/grants'),
})
const targets = useQuery({
  queryKey: ['permission-targets'],
  queryFn: () => api<Target[]>('/admin/permissions/targets'),
})
async function all(kind: string) {
  const rows: IdentityRow[] = []
  let number = 1,
    total = 1
  while (rows.length < total) {
    const data = await api<Page<IdentityRow>>('/admin/' + kind + '?pageSize=100&pageNo=' + number++)
    rows.push(...data.list)
    total = data.total
    if (!data.list.length) break
  }
  return rows
}
const users = useQuery({ queryKey: ['users', 'permission-options'], queryFn: () => all('users') })
const roles = useQuery({ queryKey: ['roles', 'permission-options'], queryFn: () => all('roles') })
const actionOptions = computed(() =>
  Object.keys(scopes).map((value) => ({ value, label: t('permissionAction.' + value) })),
)
const previewActions = computed(() => [
  ...actionOptions.value,
  { value: 'SYSTEM_MANAGE', label: t('permissionAction.SYSTEM_MANAGE') },
])
const allSelected = computed(() => draft.actions.length === actionOptions.value.length)
const needsRead = computed(
  () =>
    draft.effect === 'ALLOW' &&
    draft.actions.some((a) => a !== 'RESOURCE_READ') &&
    !draft.actions.includes('RESOURCE_READ'),
)
function selectAll(value: boolean) {
  draft.actions = value ? Object.keys(scopes) : []
}
const effects = computed(() => [
  { value: 'ALLOW', label: t('knowledge.allow') },
  { value: 'DENY', label: t('knowledge.deny') },
])
const source = computed(() => targets.data.value?.find((s) => s.id === draft.sourceId))
const targetOptions = computed(
  () => targets.data.value?.map((s) => ({ value: s.id, label: s.name })) || [],
)
function resourceLabel(s: Target, resource: Target['objects'][number]) {
  const schema = s.schemas.find((o) => o.key === resource.schemaKey)?.name
  return [schema, resource.name].filter(Boolean).join('.')
}
function targetParts(g: Grant) {
  if (g.scopeType === 'GLOBAL') return [t('knowledge.GLOBAL'), '']
  const s = targets.data.value?.find((s) => s.id === g.sourceId)
  if (!s) return [g.sourceId || '—', g.resourceKey || g.schemaKey || '']
  const object = s.objects.find((o) => o.resourceKey === g.resourceKey)
  const target =
    g.scopeType === 'OBJECT'
      ? object
        ? resourceLabel(s, object)
        : g.resourceKey
      : g.scopeType === 'SCHEMA'
        ? s.schemas.find((o) => o.key === g.schemaKey)?.name || g.schemaKey
        : t('knowledge.DATASOURCE')
  return [s.name, target || '']
}
function targetName(g: Grant) {
  return targetParts(g).filter(Boolean).join(' / ')
}
function targetLine(g: Grant) {
  const parts = targetParts(g)
  return (
    t('knowledge.' + g.scopeType) +
    (g.scopeType === 'GLOBAL'
      ? ''
      : (locale.value === 'zh-CN' ? '：' : ': ') +
        (g.scopeType === 'DATASOURCE' ? parts[0] : parts.filter(Boolean).join(' / ')))
  )
}
function grantRoleName(g: Grant) {
  const role = roles.data.value?.find((r) => r.id === g.roleId)
  return role ? roleDisplayName(role, t) : g.roleId
}
const baseColumns = computed<DataTableColumns<GrantGroup>>(() => [
  {
    title: t('identity.scopeTarget'),
    key: 'sourceId',
    render: (g) =>
      h('span', { class: 'permission-resource-line', title: targetLine(g) }, targetLine(g)),
  },
  {
    title: t('knowledge.action'),
    key: 'action',
    width: locale.value === 'en' ? 165 : 142,
    render: (g) =>
      h('div', { class: 'permission-action-tags' }, [
        ...[...new Set(g.grants.map((row) => row.action))].map((action) =>
          h(
            NTag,
            { size: 'small', bordered: false },
            { default: () => t('permissionAction.' + action) },
          ),
        ),
        ...(g.legacy ? [h('small', { class: 'muted' }, t('identity.legacyInactive'))] : []),
      ]),
  },
  {
    title: t('knowledge.effect'),
    key: 'effect',
    width: 66,
    render: (g) =>
      h(
        NTag,
        { type: g.effect === 'DENY' ? 'error' : 'success', bordered: false, size: 'small' },
        { default: () => t(g.effect === 'DENY' ? 'knowledge.deny' : 'knowledge.allow') },
      ),
  },
])
const columns = computed<DataTableColumns<GrantGroup>>(() => [
  ...baseColumns.value,
  {
    title: t('actions'),
    key: 'actions',
    width: locale.value === 'en' ? 108 : 92,
    render: (row) =>
      h('div', { class: 'identity-row-actions' }, [
        h(
          NButton,
          {
            size: 'small',
            text: true,
            type: 'primary',
            disabled: busy.value || row.legacy,
            onClick: () => edit(row),
          },
          { default: () => t('edit') },
        ),
        h(
          NButton,
          {
            size: 'small',
            text: true,
            type: 'error',
            disabled: busy.value,
            onClick: () => remove(row),
            'aria-label': t('knowledge.revoke'),
          },
          { default: () => t('identity.revokeShort') },
        ),
      ]),
  },
])
const grouped = computed(() => {
  const result = new Map<string, GrantGroup>()
  for (const grant of grants.data.value || []) {
    const legacy = !scopes[grant.action]
    const key = JSON.stringify([
      grant.scopeType,
      grant.sourceId,
      grant.schemaKey,
      grant.resourceKey,
      grant.effect,
      legacy,
    ])
    const current = result.get(key)
    if (current) current.grants.push(grant)
    else result.set(key, { ...grant, grants: [grant], legacy })
  }
  return [...result.values()]
})
const filtered = computed(() =>
  grouped.value.filter(
    (g) =>
      (!filter.action || g.grants.some((row) => row.action === filter.action)) &&
      (!filter.effect || filter.effect === g.effect) &&
      targetName(g).toLowerCase().includes(filter.text.trim().toLowerCase()),
  ),
)
const visible = computed(() =>
  filtered.value.slice((page.value - 1) * size.value, page.value * size.value),
)
watch(filter, () => {
  page.value = 1
})
watch(
  () => filtered.value.length,
  (length) => {
    page.value = Math.min(page.value, Math.max(1, Math.ceil(length / size.value)))
  },
)
watch(
  () => draft.sourceId,
  () => {
    if (!editing.value) {
      draft.schemaKey = null
      draft.resourceKey = null
    }
  },
)
async function edit(row: GrantGroup | null = null) {
  if (busy.value || !(await guard())) return
  editing.value = row
  Object.assign(
    draft,
    row
      ? {
          actions: [...new Set(row.grants.map((g) => g.action))],
          effect: row.effect,
          scopeType: row.scopeType,
          sourceId: row.sourceId,
          schemaKey: row.schemaKey,
          resourceKey: row.resourceKey,
        }
      : {
          actions: ['RESOURCE_READ'],
          effect: 'ALLOW',
          scopeType: 'DATASOURCE',
          sourceId: null,
          schemaKey: null,
          resourceKey: null,
        },
  )
  initial.value = JSON.stringify(draft)
  error.value = null
  resetValidation()
  formOpen.value = true
}
async function cancel() {
  if (busy.value || !(await guard())) return
  formOpen.value = false
  editing.value = null
  error.value = null
}
async function switchTab(value: 'rules' | 'preview') {
  if (busy.value || value === tab.value || !(await guard())) return
  formOpen.value = false
  editing.value = null
  tab.value = value
  error.value = null
}
let active = true
onBeforeUnmount(() => {
  active = false
  previewGeneration++
})
async function save() {
  if (busy.value || !(await validate())) return
  busy.value = true
  error.value = null
  try {
    const result = await api<{ created: number; removed: number; skipped: number }>(
      '/admin/roles/' + props.roleId + '/grants/batch',
      editing.value ? 'PUT' : 'POST',
      {
        ...draft,
        schemaKey: draft.scopeType === 'SCHEMA' ? draft.schemaKey : null,
        resourceKey: draft.scopeType === 'OBJECT' ? draft.resourceKey : null,
        originals: editing.value?.grants.map((g) => ({ id: g.id, revision: g.revision })),
      },
    )
    if (!active) return
    initial.value = JSON.stringify(draft)
    formOpen.value = false
    editing.value = null
    clearPreview()
    message.success(() => t('identity.grantsSaved', result))
    await client.invalidateQueries({ queryKey: ['grants', props.roleId] })
  } catch (e) {
    if (active) error.value = e
  } finally {
    if (active) busy.value = false
  }
}
function remove(row: GrantGroup) {
  dialog.warning({
    title: t('knowledge.revoke'),
    content:
      targetLine(row) + ' · ' + row.grants.map((g) => t('permissionAction.' + g.action)).join(', '),
    positiveText: t('knowledge.revoke'),
    negativeText: t('cancel'),
    onPositiveClick: async () => {
      if (busy.value || !(await guard())) return false
      busy.value = true
      error.value = null
      try {
        await api(
          '/admin/roles/' + props.roleId + '/grants/batch',
          'DELETE',
          row.grants.map((g) => ({ id: g.id, revision: g.revision })),
        )
        if (!active) return
        formOpen.value = false
        editing.value = null
        clearPreview()
        message.success(() => t('identity.grantRevoked'))
        await client.invalidateQueries({ queryKey: ['grants', props.roleId] })
      } catch (e) {
        if (active) error.value = e
      } finally {
        if (active) busy.value = false
      }
    },
  })
}
const preview = ref<Preview | null>(null),
  previewBusy = ref(false)
const previewDraft = reactive({
  userId: null as string | null,
  action: 'RESOURCE_READ',
  sourceId: null as string | null,
  objectId: null as string | null,
})
const previewSource = computed(() =>
  targets.data.value?.find((s) => s.id === previewDraft.sourceId),
)
const objectAction = computed(() => previewScopes[previewDraft.action]?.includes('OBJECT'))
const previewNeedsSource = computed(() => !previewScopes[previewDraft.action]?.includes('GLOBAL'))
const previewGlobalOnly = computed(
  () =>
    previewScopes[previewDraft.action]?.length === 1 &&
    previewScopes[previewDraft.action]?.includes('GLOBAL'),
)
const previewReady = computed(
  () =>
    !!previewDraft.userId &&
    (!previewNeedsSource.value || !!previewDraft.sourceId) &&
    (!objectAction.value || !!previewDraft.objectId),
)
const previewGroups = computed(() =>
  preview.value
    ? [
        { title: t('knowledge.matchedGrants'), grants: preview.value.matching },
        ...(objectAction.value && previewDraft.action !== 'RESOURCE_READ'
          ? [{ title: t('knowledge.readPrerequisite'), grants: preview.value.readMatching }]
          : []),
      ]
    : [],
)
let previewGeneration = 0
function clearPreview() {
  preview.value = null
  previewBusy.value = false
  previewGeneration++
}
watch(previewDraft, clearPreview, { flush: 'sync' })
watch(
  () => previewDraft.sourceId,
  () => {
    previewDraft.objectId = null
  },
  { flush: 'sync' },
)
watch(
  () => previewDraft.action,
  () => {
    previewDraft.objectId = null
    if (previewGlobalOnly.value) previewDraft.sourceId = null
  },
  { flush: 'sync' },
)
async function inspect() {
  if (!previewReady.value || previewBusy.value) return
  const generation = ++previewGeneration
  previewBusy.value = true
  error.value = null
  try {
    const result = await api<Preview>(
      '/admin/permissions/preview?' +
        new URLSearchParams({
          userId: previewDraft.userId!,
          action: previewDraft.action,
          ...(objectAction.value ? { objectId: previewDraft.objectId! } : {}),
          ...(previewDraft.sourceId && !previewGlobalOnly.value
            ? { sourceId: previewDraft.sourceId }
            : {}),
        }),
    )
    if (active && generation === previewGeneration) preview.value = result
  } catch (e) {
    if (active && generation === previewGeneration) error.value = e
  } finally {
    if (active && generation === previewGeneration) previewBusy.value = false
  }
}
</script>
<template>
  <div class="permission-panel">
    <p class="identity-subtitle">{{ roleName }} · {{ roleCode }}</p>
    <NTabs :value="tab" type="line" size="small" class="identity-tabs" @update:value="switchTab">
      <NTab
        name="rules"
        :disabled="busy"
        :aria-disabled="busy"
        v-bind="tabProps(tab === 'rules')"
        >{{ t('identity.grantRules') }}</NTab
      >
      <NTab
        name="preview"
        :disabled="busy"
        :aria-disabled="busy"
        v-bind="tabProps(tab === 'preview')"
        >{{ t('identity.grantPreview') }}</NTab
      >
    </NTabs>
    <ErrorNotice
      :error="
        error || grants.error.value || targets.error.value || users.error.value || roles.error.value
      "
    />
    <div v-show="tab === 'rules' && !formOpen" class="permission-rules">
      <NAlert :show-icon="false" type="info" class="permission-hint">{{
        t('identity.grantHint')
      }}</NAlert>
      <div class="permission-toolbar">
        <NInput
          v-model:value="filter.text"
          size="small"
          clearable
          :placeholder="t('identity.resourceSearch')"
          :input-props="{ 'aria-label': t('identity.resourceSearch') }"
        />
        <NSelect
          v-model:value="filter.action"
          size="small"
          class="permission-action-filter"
          clearable
          :placeholder="t('identity.allActions')"
          :options="actionOptions"
          :aria-label="t('identity.allActions')"
        />
        <NSelect
          v-model:value="filter.effect"
          size="small"
          class="permission-effect-filter"
          clearable
          :placeholder="t('identity.allEffects')"
          :options="effects"
          :aria-label="t('identity.allEffects')"
        />
        <NButton
          type="primary"
          size="small"
          :aria-label="t('knowledge.grantCreate')"
          :disabled="busy"
          @click="edit()"
          >＋ {{ t('identity.addGrantShort') }}</NButton
        >
      </div>
      <ViewportTable
        :columns="columns"
        :data="visible"
        :loading="grants.isFetching.value"
        :row-key="(row: GrantGroup) => row.id"
        :scroll-x="520"
      />
      <ListPagination v-model:page="page" v-model:page-size="size" :total="filtered.length" />
    </div>
    <section v-if="tab === 'rules' && formOpen" class="permission-editor">
      <div class="permission-editor-heading">
        <h3>{{ t(editing ? 'edit' : 'knowledge.grantCreate') }}</h3>
        <NButton
          quaternary
          size="small"
          :disabled="busy"
          :aria-label="t('identity.backToRules')"
          @click="cancel"
          >← {{ t('identity.backToRules') }}</NButton
        >
      </div>
      <NForm
        ref="form"
        :model="draft"
        :rules="rules"
        label-placement="top"
        size="small"
        @submit.prevent="save"
      >
        <div class="identity-form-grid permission-form-grid">
          <NFormItem :label="t('knowledge.effect')" required
            ><NRadioGroup
              v-model:value="draft.effect"
              :disabled="busy"
              size="small"
              :aria-label="t('knowledge.effect')"
            >
              <NRadioButton
                v-for="effect in effects"
                :key="effect.value"
                :value="effect.value"
                :label="effect.label"
              /> </NRadioGroup
          ></NFormItem>
          <NFormItem :label="t('knowledge.scope')" required
            ><NSelect
              v-model:value="draft.scopeType"
              :disabled="!!editing || busy"
              :options="
                scopes.RESOURCE_READ?.map((value) => ({ value, label: t('knowledge.' + value) }))
              "
              :aria-label="t('knowledge.scope')"
          /></NFormItem>
          <NFormItem
            v-if="draft.scopeType !== 'GLOBAL'"
            path="sourceId"
            :label="t('source.title')"
            required
            ><NSelect
              v-model:value="draft.sourceId"
              data-testid="grant-source"
              filterable
              :disabled="!!editing || busy"
              :options="targetOptions"
              :aria-label="t('source.title')"
          /></NFormItem>
          <NFormItem
            v-if="draft.scopeType === 'SCHEMA'"
            path="schemaKey"
            class="identity-wide"
            :label="t('source.schema')"
            required
            ><NSelect
              v-model:value="draft.schemaKey"
              filterable
              :disabled="!!editing || busy"
              :options="source?.schemas.map((s) => ({ value: s.key, label: s.name })) || []"
              :aria-label="t('source.schema')"
          /></NFormItem>
          <NFormItem
            v-if="draft.scopeType === 'OBJECT'"
            path="resourceKey"
            class="identity-wide"
            :label="t('catalog.objectName')"
            required
            ><NSelect
              v-model:value="draft.resourceKey"
              filterable
              :disabled="!!editing || busy"
              :options="
                source?.objects.map((o) => ({
                  value: o.resourceKey,
                  label: resourceLabel(source!, o) + ' · ' + t('objectType.' + o.type),
                })) || []
              "
              :aria-label="t('catalog.objectName')"
          /></NFormItem>
        </div>
        <NFormItem path="actions" :label="t('knowledge.action')" required>
          <div class="permission-action-picker">
            <div class="permission-selection-heading">
              <NCheckbox
                :checked="allSelected"
                :indeterminate="draft.actions.length > 0 && !allSelected"
                :disabled="busy"
                @update:checked="selectAll"
                >{{ t('identity.selectAllActions') }}</NCheckbox
              >
              <span class="muted">{{
                t('identity.selectedActions', { count: draft.actions.length })
              }}</span>
            </div>
            <NCheckboxGroup
              v-model:value="draft.actions"
              :disabled="busy"
              :aria-label="t('knowledge.action')"
            >
              <div class="permission-action-grid">
                <NCheckbox
                  v-for="action in actionOptions"
                  :key="action.value"
                  :value="action.value"
                  :label="action.label"
                />
              </div>
            </NCheckboxGroup>
          </div>
        </NFormItem>
        <NAlert v-if="needsRead" type="info" :show-icon="false" class="permission-read-hint">
          {{ t('identity.readNeeded') }}
          <NButton
            text
            type="primary"
            size="small"
            :disabled="busy"
            @click="draft.actions.push('RESOURCE_READ')"
            >{{ t('identity.addRead') }}</NButton
          >
        </NAlert>
        <p class="muted identity-hint">{{ t('identity.systemManagementHint') }}</p>
        <p v-if="editing" class="muted identity-hint">{{ t('identity.scopeLocked') }}</p>
      </NForm>
    </section>
    <div v-if="tab === 'preview'" class="permission-preview">
      <p class="muted">{{ t('identity.previewHint') }}</p>
      <div class="identity-form-grid permission-preview-form">
        <NFormItem :label="t('knowledge.previewUser')"
          ><NSelect
            v-model:value="previewDraft.userId"
            size="small"
            data-testid="preview-user"
            filterable
            :options="
              users.data.value?.map((u) => ({
                value: u.id,
                label: (u.displayName || u.loginName) + ' · ' + u.loginName,
              })) || []
            "
            :aria-label="t('knowledge.previewUser')"
        /></NFormItem>
        <NFormItem :label="t('knowledge.action')"
          ><NSelect
            v-model:value="previewDraft.action"
            size="small"
            :options="previewActions"
            :aria-label="t('knowledge.action')"
        /></NFormItem>
        <NFormItem v-if="!previewGlobalOnly" :label="t('source.title')"
          ><NSelect
            v-model:value="previewDraft.sourceId"
            size="small"
            clearable
            filterable
            :options="targetOptions"
            :placeholder="previewNeedsSource ? t('source.choose') : t('knowledge.GLOBAL')"
            :aria-label="t('source.title')"
        /></NFormItem>
        <NFormItem v-if="objectAction" :label="t('catalog.objectName')"
          ><NSelect
            v-model:value="previewDraft.objectId"
            size="small"
            data-testid="preview-object"
            filterable
            :options="
              previewSource?.objects.map((o) => ({
                value: o.id,
                label: resourceLabel(previewSource!, o),
              })) || []
            "
            :aria-label="t('catalog.objectName')"
        /></NFormItem>
      </div>
      <div class="identity-footer">
        <NButton type="primary" :loading="previewBusy" :disabled="!previewReady" @click="inspect">{{
          t('knowledge.preview')
        }}</NButton>
      </div>
      <template v-if="preview">
        <NAlert :type="preview.allowed ? 'success' : 'error'"
          >{{ t(preview.allowed ? 'knowledge.allow' : 'knowledge.deny') }} ·
          {{ t('knowledge.' + preview.reason) }}</NAlert
        >
        <section v-for="group in previewGroups" :key="group.title">
          <h3>{{ group.title }}</h3>
          <p v-if="!group.grants.length" class="muted">{{ t('identity.noMatchingGrants') }}</p>
          <ul v-else class="permission-matches">
            <li v-for="grant in group.grants" :key="grant.id">
              <div class="permission-match-resource">
                <span class="permission-resource-line" :title="targetLine(grant)">{{
                  targetLine(grant)
                }}</span>
                <small>{{ t('identity.role') }}: {{ grantRoleName(grant) }}</small>
              </div>
              <span class="permission-action">{{ t('permissionAction.' + grant.action) }}</span>
              <NTag
                :type="grant.effect === 'DENY' ? 'error' : 'success'"
                :bordered="false"
                size="small"
                >{{ t(grant.effect === 'DENY' ? 'knowledge.deny' : 'knowledge.allow') }}</NTag
              >
            </li>
          </ul>
        </section>
      </template>
    </div>
  </div>
</template>
