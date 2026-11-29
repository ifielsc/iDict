<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import { computed, h, reactive, ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRoute, useRouter } from 'vue-router'
import { useQuery, useQueryClient } from '@tanstack/vue-query'
import {
  NAlert,
  NButton,
  NCard,
  NDataTable,
  NForm,
  NFormItem,
  NInput,
  NInputNumber,
  NModal,
  NSelect,
  NSpace,
  NTag,
  useDialog,
  useMessage,
  type DataTableColumns,
  type FormRules,
} from 'naive-ui'
import { api, type Page } from '../../../shared/api/http'
import { useDraftGuard } from '../../../shared/forms/use-draft-guard'
import { useFormValidation } from '../../../shared/forms/use-form-validation'
import { useAuth } from '../../auth/public/session'
import ListPagination from '../../../shared/ui/ListPagination.vue'
import HelpTip from '../../../shared/ui/HelpTip.vue'
import FormSwitch from '../../../shared/ui/FormSwitch.vue'
import CompactDrawer from '../../../shared/ui/CompactDrawer.vue'
import ErrorNotice from '../../../shared/ui/ErrorNotice.vue'
import type { SourceDTO, SourceForm, DeleteSummary } from '../public/contracts'
const { t } = useI18n(),
  router = useRouter(),
  route = useRoute(),
  query = useQueryClient(),
  dialog = useDialog(),
  message = useMessage()
const auth = useAuth()
const search = ref(''),
  keywords = ref(''),
  page = ref(1),
  pageSize = ref(20),
  open = ref(false),
  busy = ref(false)
const error = ref<unknown>(null),
  formError = ref<unknown>(null),
  deleting = ref<DeleteSummary | null>(null),
  deleteError = ref<unknown>(null)
const editing = ref<SourceDTO | null>(null),
  initial = ref('')
const testing = ref(false),
  testPassed = ref(false),
  testError = ref<unknown>(null)
const defaults = (): SourceForm => ({
  name: '',
  enabled: true,
  databaseType: 'MYSQL',
  host: '',
  port: 3306,
  databaseName: '',
  schemaName: '',
  username: '',
  credentialAction: 'REPLACE',
  password: '',
  tls: false,
})
const draft = reactive<SourceForm>(defaults())
const { form, required, validate, resetValidation } = useFormValidation()
const rules = computed<FormRules>(() => ({
  name: required(t('source.name')),
  host: required(t('source.host')),
  port: required(t('source.port')),
  databaseName: required(t('source.database')),
  schemaName: required(t('source.schema')),
  username: required(t('source.username')),
  password: required(t('password'), false),
}))
watch(draft, () => {
  testPassed.value = false
  testError.value = null
})
const confirmLeave = useDraftGuard(() => open.value && JSON.stringify(draft) !== initial.value)
const list = useQuery({
  queryKey: computed(() => ['sources', page.value, pageSize.value, keywords.value]),
  queryFn: () =>
    api<Page<SourceDTO>>(
      '/datasources?' +
        new URLSearchParams({
          pageNo: String(page.value),
          pageSize: String(pageSize.value),
          keywords: keywords.value,
        }),
    ),
  refetchInterval: 5000,
})
const columns = computed<DataTableColumns<SourceDTO>>(() => [
  { title: t('source.name'), key: 'name', minWidth: 230 },
  { title: t('source.type'), key: 'databaseType', width: 130 },
  { title: t('source.schema'), key: 'schemaName', minWidth: 150 },
  { title: t('source.objects'), key: 'objectCount', width: 95 },
  {
    title: t('status'),
    key: 'enabled',
    width: 90,
    render: (row) =>
      h(
        NTag,
        { bordered: false, type: row.enabled ? 'success' : 'default', size: 'small' },
        { default: () => t(row.enabled ? 'enabled' : 'disabled') },
      ),
  },
  {
    title: t('source.lastSync'),
    key: 'lastSyncAt',
    minWidth: 175,
    render: (row) => row.lastSyncAt || t('source.never'),
  },
  {
    title: t('actions'),
    key: 'actions',
    width: 330,
    fixed: 'right',
    render: (row) =>
      h(
        NSpace,
        { size: 4, align: 'center', wrap: false },
        {
          default: () => [
            h(
              NButton,
              {
                size: 'small',
                quaternary: true,
                type: 'primary',
                onClick: () => router.push('/admin/catalog/' + row.id),
              },
              { default: () => t('source.browse') },
            ),
            h(
              NButton,
              {
                size: 'small',
                quaternary: true,
                type: 'primary',
                disabled: busy.value || !row.enabled || !row.actions.includes('SYSTEM_MANAGE'),
                onClick: () => synchronize(row),
              },
              { default: () => t('source.sync') },
            ),
            h(
              NButton,
              {
                size: 'small',
                quaternary: true,
                type: 'primary',
                disabled: busy.value,
                onClick: () => edit(row.id),
              },
              { default: () => t('edit') },
            ),
            h(
              NButton,
              {
                size: 'small',
                quaternary: true,
                type: 'error',
                disabled: busy.value,
                onClick: () => previewDelete(row.id),
              },
              { default: () => t('delete') },
            ),
          ],
        },
      ),
  },
])
function start(row: SourceDTO | null) {
  editing.value = row
  Object.assign(
    draft,
    row
      ? {
          name: row.name,
          enabled: row.enabled,
          databaseType: row.databaseType,
          host: row.host,
          port: row.port,
          databaseName: row.databaseName,
          schemaName: row.schemaName,
          username: row.username,
          tls: row.tls,
          credentialAction: 'KEEP',
          password: '',
        }
      : defaults(),
  )
  // Keep the form restricted to request fields; never submit response-only properties.
  initial.value = JSON.stringify(draft)
  formError.value = null
  resetValidation()
  testPassed.value = false
  testError.value = null
  open.value = true
}
watch(
  () => route.query.create,
  (value) => {
    if (value === '1' && auth.user?.managementActions.includes('SYSTEM_MANAGE') && !open.value) {
      start(null)
      const rest = { ...route.query }
      delete rest.create
      void router.replace({ query: rest })
    }
  },
  { immediate: true },
)
async function edit(id: string) {
  busy.value = true
  try {
    start(await api<SourceDTO>('/datasources/' + id))
  } catch (e) {
    error.value = e
  } finally {
    busy.value = false
  }
}
function changeType(value: string) {
  draft.databaseType = value
  draft.port =
    { MYSQL: 3306, POSTGRESQL: 5432, ORACLE: 1521, SQLSERVER: 1433 }[value as 'MYSQL'] || 3306
  draft.schemaName =
    value === 'MYSQL'
      ? draft.databaseName
      : value === 'POSTGRESQL'
        ? 'public'
        : value === 'SQLSERVER'
          ? 'dbo'
          : ''
}
async function close() {
  if (!busy.value && (await confirmLeave())) {
    open.value = false
    draft.password = ''
  }
}
async function save() {
  if (busy.value) return
  formError.value = null
  if (!(await validate()) || busy.value) return
  if (editing.value && editing.value.schemaName !== draft.schemaName) {
    dialog.warning({
      title: t('source.schema'),
      content: t('source.scopeWarning'),
      positiveText: t('save'),
      negativeText: t('cancel'),
      onPositiveClick: submit,
    })
  } else await submit()
}
function payload() {
  return {
    name: draft.name,
    enabled: draft.enabled,
    databaseType: draft.databaseType,
    host: draft.host,
    port: draft.port,
    databaseName: draft.databaseName,
    schemaName: draft.schemaName,
    username: draft.username,
    credentialAction: draft.credentialAction,
    password: draft.credentialAction === 'REPLACE' ? draft.password : null,
    tls: draft.tls,
    revision: editing.value?.revision,
  }
}
async function submit() {
  busy.value = true
  formError.value = null
  try {
    await api(
      '/datasources' + (editing.value ? '/' + editing.value.id : ''),
      editing.value ? 'PUT' : 'POST',
      payload(),
    )
    open.value = false
    message.success(() => t('saved'))
    await query.invalidateQueries({ queryKey: ['sources'] })
  } catch (e) {
    formError.value = e
  } finally {
    draft.password = ''
    busy.value = false
  }
}
async function testConnection() {
  if (busy.value) return
  formError.value = null
  if (!(await validate()) || busy.value) return
  busy.value = true
  testing.value = true
  formError.value = null
  testPassed.value = false
  testError.value = null
  try {
    await api(
      '/datasources' + (editing.value ? '/' + editing.value.id : '') + '/test',
      'POST',
      payload(),
    )
    testPassed.value = true
  } catch (e) {
    testError.value = e
  } finally {
    testing.value = false
    busy.value = false
  }
}
async function synchronize(row: SourceDTO) {
  busy.value = true
  error.value = null
  try {
    await api('/datasources/' + row.id + '/sync', 'POST', {})
    message.success(() => t('source.started'))
    await router.push('/admin/catalog/' + row.id + '?tab=tasks')
  } catch (e) {
    error.value = e
  } finally {
    busy.value = false
  }
}
async function previewDelete(id: string) {
  busy.value = true
  error.value = null
  deleteError.value = null
  try {
    deleting.value = await api<DeleteSummary>('/datasources/' + id + '/delete-summary')
  } catch (e) {
    error.value = e
  } finally {
    busy.value = false
  }
}
async function remove() {
  if (!deleting.value || busy.value) return
  busy.value = true
  deleteError.value = null
  try {
    const result = await api<{ cleanupComplete: boolean }>(
      '/datasources/' + deleting.value.sourceId,
      'DELETE',
      { confirmationToken: deleting.value.confirmationToken },
    )
    deleting.value = null
    if (result.cleanupComplete) message.success(() => t('deleted'))
    else message.warning(() => t('source.cleanupWarning'), { duration: 0, closable: true })
    if (list.data.value?.list.length === 1 && page.value > 1) page.value--
    await query.invalidateQueries({ queryKey: ['sources'] })
    await query.invalidateQueries({ queryKey: ['catalog'] })
  } catch (e) {
    deleteError.value = e
  } finally {
    busy.value = false
  }
}
function applySearch() {
  keywords.value = search.value.trim()
  page.value = 1
}
watch(search, (value) => {
  if (!value) applySearch()
})
</script>
<template>
  <section class="page-heading heading-row">
    <div>
      <h1>{{ t('source.title') }}</h1>
      <p>{{ t('source.intro') }}</p>
    </div>
    <NButton
      v-if="auth.user?.globalActions.includes('SYSTEM_MANAGE')"
      type="primary"
      @click="start(null)"
      >＋ {{ t('source.create') }}</NButton
    >
  </section>
  <ErrorNotice :error="error || list.error.value" />
  <NCard class="table-card"
    ><div class="table-toolbar">
      <form class="search-form" @submit.prevent="applySearch">
        <NInput
          v-model:value="search"
          :placeholder="t('searchPlaceholder')"
          :input-props="{ 'aria-label': t('search') }"
          :maxlength="128"
          clearable
        /><NButton attr-type="submit">{{ t('search') }}</NButton>
      </form>
    </div>
    <NDataTable
      :columns="columns"
      :data="list.data.value?.list || []"
      :row-key="(row: SourceDTO) => row.id"
      :loading="list.isPending.value"
      :scroll-x="1200"
      :bordered="false"
    />
    <ListPagination
      v-model:page="page"
      v-model:page-size="pageSize"
      :total="list.data.value?.total || 0"
      size-picker
    />
  </NCard>
  <CompactDrawer
    :show="open"
    :busy="busy"
    :title="t(editing ? 'visual.editSource' : 'source.create')"
    @close="close"
  >
    <ErrorNotice :error="formError" />
    <div class="form-section-heading">
      <h3>{{ t('visual.basic') }}</h3>
      <HelpTip :text="t('source.targetHint')" />
    </div>
    <NForm
      ref="form"
      :model="draft"
      :rules="rules"
      label-placement="top"
      size="small"
      @submit.prevent="save"
    >
      <NFormItem path="name" :label="t('source.name')" required
        ><NInput
          v-model:value="draft.name"
          :disabled="busy"
          :maxlength="128"
          :input-props="{ 'aria-label': t('source.name') }"
      /></NFormItem>
      <NFormItem :label="t('source.type')" required
        ><NSelect
          :value="draft.databaseType"
          :options="
            ['MYSQL', 'ORACLE', 'SQLSERVER', 'POSTGRESQL'].map((value) => ({
              value,
              label: value,
            }))
          "
          :disabled="!!editing || busy"
          :aria-label="t('source.type')"
          @update:value="changeType"
      /></NFormItem>
      <h3 class="form-section-title">{{ t('visual.connection') }}</h3>
      <div class="source-form-pair">
        <NFormItem path="host" :label="t('source.host')" required
          ><NInput
            v-model:value="draft.host"
            :disabled="busy"
            :input-props="{ 'aria-label': t('source.host') }" /></NFormItem
        ><NFormItem path="port" :label="t('source.port')" required
          ><NInputNumber
            v-model:value="draft.port"
            :min="1"
            :max="65535"
            :disabled="busy"
            :input-props="{ 'aria-label': t('source.port') }"
        /></NFormItem>
      </div>
      <NFormItem path="databaseName" :label="t('source.database')" required
        ><NInput
          v-model:value="draft.databaseName"
          :disabled="!!editing || busy"
          :maxlength="128"
          :input-props="{ 'aria-label': t('source.database') }"
          @update:value="
            (value) => {
              if (draft.databaseType === 'MYSQL') draft.schemaName = value
            }
          "
      /></NFormItem>
      <NFormItem
        :path="draft.databaseType === 'MYSQL' ? undefined : 'schemaName'"
        :label="t('source.schema')"
        required
        ><NInput
          v-model:value="draft.schemaName"
          :disabled="draft.databaseType === 'MYSQL' || busy"
          :maxlength="128"
          :input-props="{ 'aria-label': t('source.schema') }"
      /></NFormItem>
      <h3 class="form-section-title">{{ t('visual.security') }}</h3>
      <NFormItem path="username" :label="t('source.username')" required
        ><NInput
          v-model:value="draft.username"
          :disabled="busy"
          :maxlength="128"
          :input-props="{ 'aria-label': t('source.username'), autocomplete: 'off' }"
      /></NFormItem>
      <NFormItem :label="t('source.credentialAction')"
        ><NSelect
          v-model:value="draft.credentialAction"
          :options="
            (editing ? ['KEEP', 'REPLACE', 'CLEAR'] : ['REPLACE', 'CLEAR']).map((value) => ({
              value,
              label: t('source.' + value),
            }))
          "
          :disabled="busy"
          :aria-label="t('source.credentialAction')"
      /></NFormItem>
      <NFormItem
        v-if="draft.credentialAction === 'REPLACE'"
        path="password"
        :label="t('password')"
        required
        ><NInput
          v-model:value="draft.password"
          type="password"
          :disabled="busy"
          show-password-on="click"
          :input-props="{ 'aria-label': t('password'), autocomplete: 'new-password' }"
          :maxlength="1024"
      /></NFormItem>
      <p v-if="draft.credentialAction === 'REPLACE'" class="muted">{{ t('source.secretHint') }}</p>
      <div class="form-switch-row">
        <FormSwitch v-model:value="draft.tls" :label="t('source.tls')" :disabled="busy" />
        <FormSwitch v-model:value="draft.enabled" :label="t('enabled')" :disabled="busy" />
      </div> </NForm
    ><template #footer
      ><div class="source-footer-layout">
        <div class="source-test-result" aria-live="polite">
          <NAlert v-if="testPassed" type="success" :show-icon="false">{{
            t('source.tested')
          }}</NAlert>
          <ErrorNotice :error="testError" />
        </div>
        <div class="source-footer">
          <div class="source-test-action">
            <NButton :disabled="busy && !testing" :loading="testing" @click="testConnection">{{
              t(testing ? 'source.testing' : 'source.test')
            }}</NButton>
            <HelpTip :text="t('source.testHint')" />
          </div>
          <NSpace
            ><NButton :disabled="busy" @click="close">{{ t('cancel') }}</NButton
            ><NButton
              type="primary"
              :disabled="testing"
              :loading="busy && !testing"
              @click="save"
              >{{ t('save') }}</NButton
            ></NSpace
          >
        </div>
      </div></template
    ></CompactDrawer
  >
  <NModal
    :show="!!deleting"
    preset="card"
    :title="t('source.deleteTitle')"
    style="width: min(580px, calc(100vw - 32px))"
    :mask-closable="!busy"
    :closable="!busy"
    @update:show="
      (v) => {
        if (!v && !busy) deleting = null
      }
    "
    ><ErrorNotice :error="deleteError" /><NAlert type="warning" :show-icon="false">{{
      t('source.deleteWarning')
    }}</NAlert>
    <h3>{{ deleting?.name }}</h3>
    <p>{{ t('source.deleteCounts', deleting?.counts || { objects: 0, columns: 0, tasks: 0 }) }}</p>
    <p v-if="deleting">
      {{ t('knowledge.notes') }}: {{ deleting.counts.notes || 0 }} ·
      {{ t('knowledge.attachments') }}: {{ deleting.counts.attachments || 0 }} ·
      {{ t('knowledge.categories') }}: {{ deleting.counts.categories || 0 }} ·
      {{ t('knowledge.rules') }}: {{ deleting.counts.rules || 0 }} · {{ t('knowledge.grants') }}:
      {{ deleting.counts.grants || 0 }} · {{ t('export.title') }}:
      {{ deleting.counts.exports || 0 }}
    </p>
    <template #footer
      ><NSpace justify="end"
        ><NButton :disabled="busy" @click="deleting = null">{{ t('cancel') }}</NButton
        ><NButton type="error" :loading="busy" @click="remove">{{
          t('source.deleteTitle')
        }}</NButton></NSpace
      ></template
    ></NModal
  >
</template>
