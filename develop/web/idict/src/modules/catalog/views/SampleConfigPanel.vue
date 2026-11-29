<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import { computed, reactive, ref, onMounted, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import {
  NAlert,
  NButton,
  NForm,
  NFormItem,
  NInput,
  NSelect,
  NRadio,
  NRadioGroup,
  useMessage,
} from 'naive-ui'
import { api } from '../../../shared/api/http'
import { useDraftGuard } from '../../../shared/forms/use-draft-guard'
import ConfigurationHelp from './ConfigurationHelp.vue'
import ErrorNotice from '../../../shared/ui/ErrorNotice.vue'
import type { SampleConfig } from '../model/samples'
const props = defineProps<{ sourceId: string }>()
const { t } = useI18n(),
  message = useMessage()
const config = ref<SampleConfig | null>(null),
  error = ref<unknown>(null),
  testError = ref<unknown>(null),
  warning = ref(''),
  initial = ref(''),
  busy = ref(false),
  tested = ref<{ checkedObjects: number; totalObjects: number } | null>(null)
const draft = reactive({
  accountMode: 'INHERIT',
  storeType: 'PLATFORM',
  username: '',
  credentialAction: 'REPLACE',
  password: '',
})
const guard = useDraftGuard(() => !!initial.value && JSON.stringify(draft) !== initial.value)
const ready = computed(() => !!config.value && !!draft.accountMode)
const emit = defineEmits<{ saved: [] }>()
defineExpose({ confirmClose: async () => !busy.value && (await guard()), busy, ready, save, reset })
watch(draft, () => {
  testError.value = null
  tested.value = null
})
async function load() {
  error.value = null
  try {
    const data = await api<SampleConfig>('/datasources/' + props.sourceId + '/sample-config')
    config.value = data
    Object.assign(draft, {
      accountMode: data.accountMode === 'RECONFIGURE' ? '' : data.accountMode,
      storeType: data.storeType,
      username: data.username || '',
      credentialAction: data.accountMode === 'SEPARATE' ? 'KEEP' : 'REPLACE',
      password: '',
    })
    initial.value = JSON.stringify(draft)
  } catch (e) {
    error.value = e
  }
}
onMounted(load)
function payload() {
  return {
    accountMode: draft.accountMode,
    storeType: draft.storeType,
    revision: config.value?.revision ?? null,
    sourceRevision: config.value?.sourceRevision,
    ...(draft.accountMode === 'SEPARATE'
      ? {
          username: draft.username,
          credentialAction: draft.credentialAction,
          password: draft.credentialAction === 'REPLACE' ? draft.password : null,
        }
      : {}),
  }
}
async function test() {
  busy.value = true
  testError.value = null
  tested.value = null
  try {
    tested.value = await api(
      '/datasources/' + props.sourceId + '/sample-config/test',
      'POST',
      payload(),
    )
  } catch (e) {
    testError.value = e
  } finally {
    busy.value = false
  }
}
async function save() {
  if (busy.value) return
  error.value = null
  warning.value = ''
  busy.value = true
  try {
    const result = await api<{ cleanupComplete: boolean; warningCode: string }>(
      '/datasources/' + props.sourceId + '/sample-config',
      'PUT',
      payload(),
    )
    warning.value = result.warningCode
    await load()
    message.success(() => t('saved'))
    emit('saved')
  } catch (e) {
    error.value = e
  } finally {
    busy.value = false
  }
}
async function reset() {
  if (await guard()) await load()
}
</script>
<template>
  <div class="panel-toolbar">
    <strong>{{ t('readAccount.sharedSource') }}</strong
    ><ConfigurationHelp topic="connection" />
  </div>
  <ErrorNotice :error="error" />
  <NAlert v-if="warning" type="warning">{{ t('error.' + warning) }}</NAlert>
  <NAlert v-if="config?.accountMode === 'RECONFIGURE'" type="warning">{{
    t('readAccount.reconfigure')
  }}</NAlert>
  <template v-if="config">
    <p class="form-hint">{{ t('readAccount.sameSource') }}</p>
    <section class="read-source-summary" :aria-label="t('readAccount.sharedSource')">
      <dl>
        <dt>{{ t('source.type') }}</dt>
        <dd>{{ config.databaseType }}</dd>
        <dt>{{ t('source.host') }}</dt>
        <dd>{{ config.host }}:{{ config.port }}</dd>
        <dt>{{ t('source.database') }}</dt>
        <dd>{{ config.databaseName }}</dd>
        <dt>{{ t('source.schema') }}</dt>
        <dd>{{ config.schemaName || '—' }}</dd>
        <dt>{{ t('source.tls') }}</dt>
        <dd>{{ t(config.tls ? 'enabled' : 'disabled') }}</dd>
      </dl>
    </section>
    <NForm
      label-placement="top"
      class="settings-form compact-form form-grid"
      :disabled="busy"
      @submit.prevent="save"
    >
      <NFormItem :label="t('readAccount.account')" class="span-all">
        <NRadioGroup v-model:value="draft.accountMode" class="read-account-options">
          <NRadio value="INHERIT"
            >{{ t('readAccount.inherit') }} · {{ config.structureUsername }}</NRadio
          >
          <NRadio value="SEPARATE">{{ t('readAccount.separate') }}</NRadio>
        </NRadioGroup>
      </NFormItem>
      <template v-if="draft.accountMode === 'SEPARATE'">
        <NFormItem :label="t('source.username')"
          ><NInput
            v-model:value="draft.username"
            :maxlength="128"
            :input-props="{ 'aria-label': t('source.username') }"
            autocomplete="off"
        /></NFormItem>
        <NFormItem :label="t('sample.credential')"
          ><NSelect
            v-model:value="draft.credentialAction"
            :options="
              ['KEEP', 'REPLACE', 'CLEAR'].map((value) => ({
                value,
                label: t('sample.' + value),
                disabled: value === 'KEEP' && config?.accountMode !== 'SEPARATE',
              }))
            "
        /></NFormItem>
        <NFormItem
          v-if="draft.credentialAction === 'REPLACE'"
          :label="t('password')"
          class="span-all"
          ><NInput
            v-model:value="draft.password"
            type="password"
            autocomplete="new-password"
            :maxlength="1024"
            :input-props="{ 'aria-label': t('password') }"
        /></NFormItem>
      </template>
      <div class="span-all read-account-test">
        <NButton :loading="busy" :disabled="!draft.accountMode" @click="test">{{
          t('readAccount.test')
        }}</NButton>
        <ErrorNotice :error="testError" />
        <p v-if="tested" class="form-hint" role="status">
          {{
            t('readAccount.tested', { checked: tested.checkedObjects, total: tested.totalObjects })
          }}
        </p>
      </div>
      <details class="advanced-settings span-all" :open="draft.storeType !== 'PLATFORM'">
        <summary>{{ t('formUi.advanced') }} · {{ t('sample.' + draft.storeType) }}</summary>
        <NFormItem :label="t('sample.storage')"
          ><NSelect
            v-model:value="draft.storeType"
            :options="
              ['PLATFORM', 'REDIS'].map((value) => ({ value, label: t('sample.' + value) }))
            "
        /></NFormItem>
      </details>
    </NForm>
  </template>
</template>
