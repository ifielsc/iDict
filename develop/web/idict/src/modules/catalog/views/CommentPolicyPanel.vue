<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import { computed, ref, reactive, watch, onBeforeUnmount } from 'vue'
import { useQuery, useQueryClient } from '@tanstack/vue-query'
import { useI18n } from 'vue-i18n'
import {
  NButton,
  NForm,
  NFormItem,
  NInput,
  NSelect,
  NDescriptions,
  NDescriptionsItem,
  useMessage,
} from 'naive-ui'
import { api } from '../../../shared/api/http'
import CompactModal from '../../../shared/ui/CompactModal.vue'
import ConfigurationHelp from './ConfigurationHelp.vue'
import { campusCommentExample } from '../model/campus-example'
import ErrorNotice from '../../../shared/ui/ErrorNotice.vue'
import { useDraftGuard } from '../../../shared/forms/use-draft-guard'
const props = defineProps<{ sourceId: string }>()
const { t, locale } = useI18n(),
  client = useQueryClient(),
  message = useMessage()
interface Policy {
  parseType: string
  rule: string
  revision: string | null
}
const draft = reactive<Policy>({ parseType: 'NONE', rule: '', revision: null })
let generation = 0
const previewOpen = ref(false)
const example = ref(campusCommentExample('NONE', locale.value)),
  initial = ref(''),
  checked = ref(''),
  busy = ref(false),
  error = ref<unknown>(null)
const result = ref<{ fieldLabel: string; fieldRemark: string; status: string } | null>(null)
const exampleEdited = ref(false)
const policy = useQuery({
  queryKey: computed(() => ['comment-policy', props.sourceId]),
  queryFn: () => api<Policy>('/sources/' + props.sourceId + '/comment-policy'),
})
const signature = () => JSON.stringify([draft.parseType, draft.rule])
const guard = useDraftGuard(() => !!initial.value && signature() !== initial.value)
defineExpose({ confirmClose: async () => !busy.value && (await guard()) })
watch(
  policy.data,
  (value) => {
    if (value && (!initial.value || signature() === initial.value)) {
      if (!initial.value && !exampleEdited.value)
        example.value = campusCommentExample(value.parseType, locale.value)
      Object.assign(draft, value)
      initial.value = signature()
    }
  },
  { immediate: true },
)
function useExample() {
  example.value = campusCommentExample(draft.parseType, locale.value)
  exampleEdited.value = true
  result.value = null
}
function type(value: string) {
  draft.parseType = value
  draft.rule = value === 'NONE' ? '' : value === 'BRACKET' ? '(),（）,[]' : '，|,'
  result.value = null
  checked.value = ''
}
async function preview() {
  if (busy.value || !initial.value) return
  const token = generation
  busy.value = true
  error.value = null
  try {
    const value = await api<{ fieldLabel: string; fieldRemark: string; status: string }>(
      '/sources/' + props.sourceId + '/comment-policy/preview',
      'POST',
      {
        parseType: draft.parseType,
        rule: draft.rule,
        comment: example.value,
      },
    )
    if (token !== generation) return
    result.value = value
    previewOpen.value = true
    checked.value = signature()
  } catch (e) {
    if (token === generation) error.value = e
  } finally {
    busy.value = false
  }
}
async function save() {
  if (busy.value || checked.value !== signature()) return
  const token = generation
  busy.value = true
  error.value = null
  try {
    await api('/sources/' + props.sourceId + '/comment-policy', 'PUT', { ...draft })
    if (token !== generation) return
    initial.value = signature()
    await Promise.all([
      policy.refetch(),
      client.invalidateQueries({ queryKey: ['object'] }),
      client.invalidateQueries({ queryKey: ['catalog'] }),
      client.invalidateQueries({ queryKey: ['categories'] }),
      client.invalidateQueries({ queryKey: ['exports'] }),
    ])
    message.success(() => t('saved'))
  } catch (e) {
    if (token === generation) error.value = e
  } finally {
    busy.value = false
  }
}
async function reset() {
  if (busy.value || !(await guard())) return
  const response = await policy.refetch()
  if (response.data && !response.error) {
    Object.assign(draft, response.data)
    initial.value = signature()
    checked.value = ''
    result.value = null
    error.value = null
  }
}
function revoked() {
  previewOpen.value = false
  generation++
  Object.assign(draft, { parseType: 'NONE', rule: '', revision: null })
  initial.value = ''
  result.value = null
  error.value = null
  checked.value = ''
}
window.addEventListener('idict:permissions-changed', revoked)
onBeforeUnmount(() => {
  revoked()
  window.removeEventListener('idict:permissions-changed', revoked)
})
</script>
<template>
  <section class="policy-panel">
    <div class="panel-toolbar">
      <h3 class="label-with-help">
        {{ t('ui.policyTitle') }}<ConfigurationHelp topic="comments" />
      </h3>
    </div>
    <p class="form-hint">{{ t('ui.policyEffect') }}</p>
    <ErrorNotice :error="error || policy.error.value" />
    <NForm label-placement="top" class="policy-form compact-form" size="small"
      ><div class="policy-grid">
        <NFormItem :label="t('ui.parseType')" :show-feedback="false"
          ><NSelect
            :value="draft.parseType"
            :disabled="busy"
            :options="[
              { value: 'SPLIT', label: t('ui.split') },
              { value: 'BRACKET', label: t('ui.bracket') },
              { value: 'NONE', label: t('ui.none') },
            ]"
            @update:value="type"
        /></NFormItem>
        <NFormItem :label="t('ui.parseRule')" :show-feedback="false"
          ><NInput
            v-model:value="draft.rule"
            :disabled="busy || draft.parseType === 'NONE'"
            :maxlength="500"
            :input-props="{ 'aria-label': t('ui.parseRule') }"
        /></NFormItem>
      </div>
      <p class="form-hint">
        {{ t('ui.policyHints.' + draft.parseType, { separator: '|', example: '，|,' }) }}
      </p>
      <NFormItem class="policy-example" :show-feedback="false">
        <template #label>
          <span class="policy-example-heading">
            <span>{{ t('ui.example') }}</span>
            <NButton size="tiny" :disabled="busy" @click="useExample">{{
              t('ui.useExample')
            }}</NButton>
          </span>
        </template>
        <NInput
          v-model:value="example"
          type="textarea"
          :autosize="{ minRows: 2, maxRows: 4 }"
          :maxlength="4000"
          :disabled="busy"
          :input-props="{ 'aria-label': t('ui.example') }"
          @update:value="exampleEdited = true"
      /></NFormItem>
    </NForm>
    <div class="form-footer">
      <span v-if="checked !== signature()" class="muted">{{ t('ui.previewNeeded') }}</span>
      <NButton :disabled="busy" @click="reset">{{ t('ui.reset') }}</NButton>
      <NButton :loading="busy" :disabled="!initial" @click="preview">{{ t('ui.preview') }}</NButton>
      <NButton
        type="primary"
        :disabled="busy || checked !== signature() || !initial"
        @click="save"
        >{{ t('save') }}</NButton
      >
    </div>
    <CompactModal
      :show="previewOpen"
      :title="t('ui.preview')"
      :width="640"
      @close="previewOpen = false"
    >
      <p class="muted">{{ example }}</p>
      <NDescriptions v-if="result" bordered label-placement="left" :column="1">
        <NDescriptionsItem :label="t('ui.fieldLabel')">{{
          result.fieldLabel || '—'
        }}</NDescriptionsItem>
        <NDescriptionsItem :label="t('ui.fieldRemark')">{{
          result.fieldRemark || '—'
        }}</NDescriptionsItem>
        <NDescriptionsItem :label="t('ui.parseStatus')">{{
          t('ui.' + result.status)
        }}</NDescriptionsItem>
      </NDescriptions>
      <template #footer
        ><NButton @click="previewOpen = false">{{ t('compact.close') }}</NButton></template
      ></CompactModal
    >
  </section>
</template>
<style scoped>
.policy-grid :deep(.n-form-item) {
  margin-bottom: 0;
}
.policy-form > .form-hint {
  margin: 6px 0 10px;
}
.policy-example :deep(.n-form-item-label__text) {
  width: 100%;
}
.policy-example-heading {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  width: 100%;
}
</style>
