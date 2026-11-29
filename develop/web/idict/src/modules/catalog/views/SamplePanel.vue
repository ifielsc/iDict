<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import { ref, watch, onBeforeUnmount } from 'vue'
import { useI18n } from 'vue-i18n'
import { NAlert, NButton, NSpin, NTag } from 'naive-ui'
import { api } from '../../../shared/api/http'
import HelpTip from '../../../shared/ui/HelpTip.vue'
import ErrorNotice from '../../../shared/ui/ErrorNotice.vue'
import TypedResultTable from './TypedResultTable.vue'
import type { Sample } from '../model/samples'
const props = defineProps<{
  objectId: string
  labels?: Record<string, string>
  compact?: boolean
}>()
const { t } = useI18n()
const sample = ref<Sample | null>(null),
  error = ref<unknown>(null),
  busy = ref(false)
let generation = 0
defineExpose({ refresh, busy })
async function refresh() {
  const current = ++generation
  busy.value = true
  error.value = null
  sample.value = null
  try {
    const data = await api<Sample>('/catalog/objects/' + props.objectId + '/sample')
    if (current === generation) sample.value = data
  } catch (e) {
    if (current === generation) error.value = e
  } finally {
    if (current === generation) busy.value = false
  }
}
function clear() {
  generation++
  sample.value = null
  error.value = null
  busy.value = false
}
watch(() => props.objectId, refresh, { immediate: true })
window.addEventListener('idict:permissions-changed', clear)
onBeforeUnmount(() => {
  clear()
  window.removeEventListener('idict:permissions-changed', clear)
})
</script>
<template>
  <section class="sample-workspace" :class="{ 'portal-sample': compact }">
    <div v-if="!compact" class="sample-status-bar">
      <HelpTip :text="t('sample.currentOnly')" />
      <NTag
        v-if="sample"
        size="small"
        :bordered="false"
        :type="sample.status === 'READY' ? 'success' : 'warning'"
        >{{ t('sampleState.' + sample.status) }}</NTag
      >
      <span v-if="sample?.sampledAt">{{ t('sample.sampledAt') }}: {{ sample.sampledAt }}</span>
      <NButton
        text
        type="primary"
        :loading="busy"
        :title="t('refine.refreshSampleHint')"
        @click="refresh"
        >{{ t('refine.refreshSample') }}</NButton
      >
    </div>
    <NAlert
      v-if="compact && (error || ['FAILED', 'UNAVAILABLE'].includes(sample?.status || ''))"
      type="warning"
      :show-icon="false"
    >
      {{ t('portal.sampleUnavailable') }}
      <NButton text type="primary" @click="refresh">{{ t('portal.retry') }}</NButton>
    </NAlert>
    <ErrorNotice v-if="!compact" :error="error" /><NSpin :show="busy">
      <NAlert
        v-if="!compact && sample && sample.status !== 'READY'"
        type="warning"
        :show-icon="false"
        >{{
          sample.errorCode ? t('error.' + sample.errorCode) : t('sampleState.' + sample.status)
        }}
        · {{ t('refine.sampleNextStep') }}</NAlert
      >
      <TypedResultTable
        v-if="sample?.result"
        :result="sample.result"
        hide-row-limit
        :labels="labels"
        :ordinal-label="compact ? t('portal.ordinal') : undefined"
        :empty-text="compact ? t('portal.noSamples') : undefined"
      />
      <div
        v-else-if="
          compact && !busy && !error && sample && !['FAILED', 'UNAVAILABLE'].includes(sample.status)
        "
        class="sample-empty-state"
      >
        <span class="sample-empty-message" role="status">{{ t('portal.noSamples') }}</span>
      </div>
    </NSpin>
  </section>
</template>
