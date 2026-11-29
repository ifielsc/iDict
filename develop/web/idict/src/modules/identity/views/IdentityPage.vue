<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import { computed, h, onBeforeUnmount, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { useQuery, useQueryClient } from '@tanstack/vue-query'
import {
  NButton,
  NCard,
  NForm,
  NFormItem,
  NInput,
  NSelect,
  NTag,
  useDialog,
  useMessage,
  type DataTableColumns,
  type FormRules,
} from 'naive-ui'
import { api, type Page } from '../../../shared/api/http'
import { useAuth } from '../../auth/public/session'
import { useDraftGuard } from '../../../shared/forms/use-draft-guard'
import { useFormValidation } from '../../../shared/forms/use-form-validation'
import ErrorNotice from '../../../shared/ui/ErrorNotice.vue'
import ListPagination from '../../../shared/ui/ListPagination.vue'
import CompactDrawer from '../../../shared/ui/CompactDrawer.vue'
import ViewportTable from '../../../shared/ui/ViewportTable.vue'
import FormSwitch from '../../../shared/ui/FormSwitch.vue'
import type { IdentityRow } from '../model/contracts'
import GrantPanel from './GrantPanel.vue'
import { roleDisplayName } from '../model/role-name'
import UserEditor from './UserEditor.vue'
const props = defineProps<{ kind: 'users' | 'roles' }>()
const { t, locale } = useI18n(),
  client = useQueryClient(),
  dialog = useDialog(),
  message = useMessage(),
  auth = useAuth(),
  router = useRouter()
const isUser = computed(() => props.kind === 'users')
const canManage = computed(() => !!auth.user?.globalActions.includes('SYSTEM_MANAGE'))
const search = ref(''),
  keywords = ref(''),
  status = ref<string | null>(null),
  roleFilter = ref<string | null>(null)
const page = ref(1),
  size = ref(20),
  checked = ref<string[]>([])
const wide = ref(window.innerWidth >= 960)
const measure = () => {
  wide.value = window.innerWidth >= 960
}
window.addEventListener('resize', measure)
onBeforeUnmount(() => window.removeEventListener('resize', measure))
const open = ref(false),
  editing = ref<IdentityRow | null>(null),
  readOnly = ref(false),
  busy = ref(false),
  error = ref<unknown>(null),
  formError = ref<unknown>(null)
const grantRole = ref<IdentityRow | null>(null),
  grantPanel = ref<InstanceType<typeof GrantPanel> | null>(null)
const draft = reactive({ identifier: '', name: '', enabled: true }),
  initial = ref('')
const { form, required, validate, resetValidation } = useFormValidation()
const confirmLeave = useDraftGuard(
  () =>
    !!auth.user &&
    !isUser.value &&
    open.value &&
    !readOnly.value &&
    JSON.stringify(draft) !== initial.value,
)
const rules = computed<FormRules>(() => ({
  identifier: [
    required(t('roleCode')),
    { trigger: ['blur', 'input'], pattern: /^[A-Z][A-Z0-9_]{2,63}$/, message: t('roleCodeRule') },
  ],
  name: required(t('roleName')),
}))
const list = useQuery({
  queryKey: computed(() => [
    props.kind,
    'page',
    page.value,
    size.value,
    keywords.value,
    status.value,
    roleFilter.value,
  ]),
  enabled: canManage,
  queryFn: () =>
    api<Page<IdentityRow>>(
      '/admin/' +
        props.kind +
        '?' +
        new URLSearchParams({
          pageNo: String(page.value),
          pageSize: String(size.value),
          keywords: keywords.value,
          ...(isUser.value && status.value !== null ? { enabled: status.value } : {}),
          ...(isUser.value && roleFilter.value ? { roleId: roleFilter.value } : {}),
        }),
    ),
})
const roleOptions = useQuery({
  queryKey: ['roles', 'options'],
  enabled: computed(() => isUser.value && canManage.value),
  queryFn: async () => {
    const rows: IdentityRow[] = []
    let number = 1,
      total = 1
    while (rows.length < total) {
      const result = await api<Page<IdentityRow>>('/admin/roles?pageSize=100&pageNo=' + number++)
      rows.push(...result.list)
      total = result.total
      if (!result.list.length) break
    }
    return rows
  },
})
function roleName(role: IdentityRow) {
  return roleDisplayName(role, t)
}
const editingRoleName = computed({
  get: () =>
    roleName({ ...editing.value, code: draft.identifier, name: draft.name } as IdentityRow),
  set: (value: string) => {
    draft.name =
      editing.value && value === roleName(editing.value) ? editing.value.name || '' : value
  },
})
const options = computed(() =>
  (roleOptions.data.value || []).map((role) => ({
    label: roleName(role),
    value: role.id,
    disabled: !role.enabled,
  })),
)
const rowActions = (row: IdentityRow) =>
  h('div', { class: 'identity-row-actions' }, [
    h(
      NButton,
      { size: 'small', text: true, type: 'primary', onClick: () => edit(row, true) },
      { default: () => t('ui.details') },
    ),
    h(
      NButton,
      {
        size: 'small',
        text: true,
        type: 'primary',
        disabled: !!row.systemAdmin || busy.value,
        onClick: () => edit(row),
      },
      { default: () => t('edit') },
    ),
    ...(!isUser.value
      ? [
          h(
            NButton,
            {
              size: 'small',
              text: true,
              type: 'primary',
              disabled: !!row.systemAdmin || busy.value,
              onClick: () => {
                grantRole.value = row
              },
            },
            { default: () => t('knowledge.grants') },
          ),
        ]
      : []),
    h(
      NButton,
      {
        size: 'small',
        text: true,
        type: 'error',
        disabled: !!row.systemAdmin || busy.value,
        onClick: () => remove([row.id]),
      },
      { default: () => t('delete') },
    ),
  ])
const columns = computed<DataTableColumns<IdentityRow>>(() => [
  { type: 'selection', disabled: (row) => !!row.systemAdmin },
  {
    title: t(isUser.value ? 'loginName' : 'roleCode'),
    key: isUser.value ? 'loginName' : 'code',
    width: isUser.value ? 150 : undefined,
    minWidth: isUser.value ? undefined : 160,
    ellipsis: { tooltip: true },
    render: (row) =>
      h(
        NButton,
        { text: true, type: 'primary', onClick: () => edit(row, true) },
        { default: () => row.loginName || row.code },
      ),
  },
  ...(isUser.value
    ? [
        {
          title: t('identity.displayName'),
          key: 'displayName',
          width: 110,
          ellipsis: { tooltip: true },
          render: (row: IdentityRow) => row.displayName || row.loginName,
        },
        {
          title: t('identity.department'),
          key: 'department',
          width: 110,
          ellipsis: { tooltip: true },
          render: (row: IdentityRow) => row.department || '—',
        },
        {
          title: t('identity.role'),
          key: 'roleIds',
          width: 130,
          ellipsis: { tooltip: true },
          render: (row: IdentityRow) =>
            (row.roleIds || [])
              .map((id) => options.value.find((r) => r.value === id)?.label || id)
              .join(', ') || '—',
        },
      ]
    : [
        {
          title: t('roleName'),
          key: 'name',
          minWidth: 180,
          ellipsis: { tooltip: true },
          render: roleName,
        },
      ]),
  {
    title: t('status'),
    key: 'enabled',
    width: 90,
    render: (row) =>
      h(
        NTag,
        { type: row.enabled ? 'success' : 'default', bordered: false, size: 'small' },
        { default: () => t(row.enabled ? 'enabled' : 'disabled') },
      ),
  },
  {
    title: t('actions'),
    key: 'actions',
    width: isUser.value ? (locale.value === 'en' ? 180 : 140) : locale.value === 'en' ? 330 : 240,
    fixed: wide.value ? 'right' : undefined,
    render: rowActions,
  },
])
let requestGeneration = 0
onBeforeUnmount(() => {
  requestGeneration++
})
async function edit(row: IdentityRow | null, detail = false) {
  const kind = props.kind
  if (busy.value || !(await confirmLeave()) || props.kind !== kind) return
  const generation = ++requestGeneration
  busy.value = true
  error.value = null
  try {
    const selected = row ? await api<IdentityRow>('/admin/' + kind + '/' + row.id) : null
    if (generation !== requestGeneration) return
    editing.value = selected
    Object.assign(draft, {
      identifier: editing.value?.code || '',
      name: editing.value?.name || '',
      enabled: editing.value?.enabled ?? true,
    })
    initial.value = JSON.stringify(draft)
    formError.value = null
    resetValidation()
    readOnly.value = detail
    open.value = true
  } catch (e) {
    if (generation === requestGeneration) error.value = e
  } finally {
    if (generation === requestGeneration) busy.value = false
  }
}
async function close() {
  if (!busy.value && (await confirmLeave())) open.value = false
}
async function closeGrants() {
  if (!grantPanel.value || (await grantPanel.value.confirmClose())) grantRole.value = null
}
async function refresh() {
  await client.invalidateQueries({ queryKey: [props.kind] })
  if (isUser.value) await client.invalidateQueries({ queryKey: ['roles', 'options'] })
}
async function userSaved(password: boolean) {
  open.value = false
  message.success(() => t(password ? 'identity.passwordSet' : 'saved'))
  await auth.initialize()
  if (canManage.value) await refresh()
}
async function saveRole() {
  if (busy.value || !(await validate())) return
  busy.value = true
  formError.value = null
  try {
    await api(
      '/admin/roles' + (editing.value ? '/' + editing.value.id : ''),
      editing.value ? 'PUT' : 'POST',
      {
        code: draft.identifier,
        name: draft.name,
        enabled: draft.enabled,
        revision: editing.value?.revision,
      },
    )
    open.value = false
    initial.value = ''
    message.success(() => t('saved'))
    await refresh()
  } catch (e) {
    formError.value = e
  } finally {
    busy.value = false
  }
}
function remove(ids: string[]) {
  dialog.warning({
    title: t('confirmDelete'),
    content: t('deleteHint', { count: ids.length }),
    positiveText: t('delete'),
    negativeText: t('cancel'),
    onPositiveClick: async () => {
      busy.value = true
      error.value = null
      try {
        await api('/admin/' + props.kind, 'DELETE', { ids })
        checked.value = []
        message.success(() => t('deleted'))
        if ((list.data.value?.list.length || 0) <= ids.length && page.value > 1) page.value--
        await refresh()
      } catch (e) {
        error.value = e
      } finally {
        busy.value = false
      }
    },
  })
}
function applySearch() {
  keywords.value = search.value.trim()
  page.value = 1
  checked.value = []
}
function clearSearch() {
  search.value = ''
  applySearch()
}
watch([page, size, status, roleFilter], () => {
  checked.value = []
})
watch([status, roleFilter], () => {
  page.value = 1
})
watch(
  () => props.kind,
  () => {
    requestGeneration++
    busy.value = false
    search.value = keywords.value = ''
    page.value = 1
    checked.value = []
    open.value = false
    grantRole.value = null
    status.value = null
    roleFilter.value = null
    error.value = null
  },
)
watch(canManage, (value) => {
  if (!value) {
    open.value = false
    grantRole.value = null
    if (auth.user) void router.replace('/portal')
  }
})
</script>
<template>
  <div class="identity-page">
    <section class="page-heading heading-row">
      <div>
        <div class="eyebrow">{{ t('accessManagement') }}</div>
        <h1>{{ t(kind) }}</h1>
        <p>{{ t(isUser ? 'identity.usersIntro' : 'rolesIntro') }}</p>
      </div>
      <NButton type="primary" :disabled="busy" @click="edit(null)"
        >＋ {{ t(isUser ? 'createUser' : 'createRole') }}</NButton
      >
    </section>
    <ErrorNotice :error="error || list.error.value || (isUser && roleOptions.error.value)" />
    <NCard :bordered="false" class="table-card identity-table-card">
      <div class="identity-toolbar">
        <form class="identity-search" @submit.prevent="applySearch">
          <NInput
            v-model:value="search"
            size="small"
            clearable
            :placeholder="t(isUser ? 'identity.usersSearch' : 'identity.rolesSearch')"
            :input-props="{ 'aria-label': t('search') }"
            :maxlength="128"
            @clear="clearSearch"
          />
          <NSelect
            v-if="isUser"
            v-model:value="status"
            size="small"
            class="identity-status-filter"
            clearable
            :placeholder="t('identity.allStatus')"
            :aria-label="t('status')"
            :options="[
              { label: t('enabled'), value: 'true' },
              { label: t('disabled'), value: 'false' },
            ]"
          />
          <NSelect
            v-if="isUser"
            v-model:value="roleFilter"
            size="small"
            clearable
            filterable
            :placeholder="t('identity.allRoles')"
            :aria-label="t('identity.role')"
            :options="options.map(({ value, label }) => ({ value, label }))"
          />
          <NButton attr-type="submit" type="primary" size="small">{{ t('search') }}</NButton>
        </form>
        <NButton
          v-if="checked.length"
          type="error"
          secondary
          :disabled="busy"
          @click="remove(checked)"
          >{{ t('deleteSelected', { count: checked.length }) }}</NButton
        >
      </div>
      <ViewportTable
        v-model:checked-row-keys="checked"
        :columns="columns"
        :data="list.data.value?.list || []"
        :row-key="(row: IdentityRow) => row.id"
        :loading="list.isFetching.value"
        :scroll-x="isUser ? (locale === 'en' ? 840 : 800) : locale === 'en' ? 850 : 760"
      />
      <ListPagination
        v-model:page="page"
        v-model:page-size="size"
        :total="list.data.value?.total || 0"
        size-picker
      />
    </NCard>
  </div>
  <UserEditor
    v-if="open && isUser"
    :row="editing"
    :read-only="readOnly"
    :options="options"
    @close="open = false"
    @saved="userSaved"
  />
  <CompactDrawer
    :show="open && !isUser"
    :busy="busy"
    :title="t(readOnly ? 'ui.details' : editing ? 'visual.editRole' : 'createRole')"
    @close="close"
  >
    <dl v-if="readOnly && editing" class="detail-list">
      <dt>{{ t('roleCode') }}</dt>
      <dd>{{ editing.code }}</dd>
      <dt>{{ t('roleName') }}</dt>
      <dd>{{ roleName(editing) }}</dd>
      <dt>{{ t('status') }}</dt>
      <dd>{{ t(editing.enabled ? 'enabled' : 'disabled') }}</dd>
      <dt>{{ t('ui.createdAt') }}</dt>
      <dd>{{ editing.createdAt }}</dd>
      <dt>{{ t('updatedAt') }}</dt>
      <dd>{{ editing.updatedAt }}</dd>
    </dl>
    <template v-else>
      <ErrorNotice :error="formError" />
      <NForm
        ref="form"
        :model="draft"
        :rules="rules"
        label-placement="top"
        size="small"
        @submit.prevent="saveRole"
      >
        <NFormItem path="identifier" :label="t('roleCode')" required
          ><NInput
            v-model:value="draft.identifier"
            :disabled="!!editing || busy"
            :maxlength="64"
            :input-props="{ 'aria-label': t('roleCode') }"
        /></NFormItem>
        <NFormItem path="name" :label="t('roleName')" required
          ><NInput
            v-model:value="editingRoleName"
            :maxlength="128"
            :disabled="busy"
            :input-props="{ 'aria-label': t('roleName') }"
        /></NFormItem>
        <FormSwitch v-model:value="draft.enabled" :label="t('enabled')" :disabled="busy" />
      </NForm>
    </template>
    <template #footer
      ><div class="identity-footer">
        <NButton :disabled="busy" @click="close">{{
          t(readOnly ? 'identity.close' : 'cancel')
        }}</NButton
        ><NButton
          v-if="readOnly && editing && !editing.systemAdmin"
          type="primary"
          @click="readOnly = false"
          >{{ t('edit') }}</NButton
        ><NButton v-if="!readOnly" type="primary" :loading="busy" @click="saveRole">{{
          t('save')
        }}</NButton>
      </div></template
    >
  </CompactDrawer>
  <CompactDrawer
    :show="!!grantRole"
    :busy="grantPanel?.busy"
    :width="600"
    :title="t('knowledge.grants')"
    class="identity-grant-drawer"
    @close="closeGrants"
  >
    <GrantPanel
      v-if="grantRole"
      ref="grantPanel"
      :role-id="grantRole.id"
      :role-code="grantRole.code"
      :role-name="roleName(grantRole)"
    />
    <template #footer
      ><div class="identity-footer permission-footer">
        <span v-if="grantPanel?.formOpen" class="muted">{{ t('identity.grantPending') }}</span
        ><NButton
          :disabled="grantPanel?.busy"
          @click="grantPanel?.formOpen ? grantPanel.cancel() : closeGrants()"
          >{{ t(grantPanel?.formOpen ? 'cancel' : 'identity.close') }}</NButton
        ><NButton
          v-if="grantPanel?.formOpen"
          type="primary"
          :loading="grantPanel.busy"
          @click="grantPanel.save()"
          >{{ t('identity.saveGrant') }}</NButton
        >
      </div></template
    >
  </CompactDrawer>
</template>
