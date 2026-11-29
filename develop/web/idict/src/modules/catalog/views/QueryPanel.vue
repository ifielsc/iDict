<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import { ref, onMounted, onBeforeUnmount } from 'vue'
import { useI18n } from 'vue-i18n'
import { NButton, NForm, NInput, NInputNumber } from 'naive-ui'
import { api } from '../../../shared/api/http'
import { useDraftGuard } from '../../../shared/forms/use-draft-guard'
import HelpTip from '../../../shared/ui/HelpTip.vue'
import ErrorNotice from '../../../shared/ui/ErrorNotice.vue'
import TypedResultTable from './TypedResultTable.vue'
import type { TypedResult, QueryParameter } from '../model/samples'
import ParameterEditor from './ParameterEditor.vue'
const props = defineProps<{
  sourceId: string
  initialSql?: string
  portal?: boolean
}>()
const { t } = useI18n()
const sql = ref(props.initialSql || ''),
  parameters = ref<QueryParameter[]>([]),
  maxRows = ref(100),
  timeout = ref(10)
const parametersOpen = ref(false),
  editorHeight = ref(props.portal ? 150 : 170)
const workspace = ref<HTMLElement | null>(null),
  parameterRegion = ref<HTMLElement | null>(null),
  parameterHeight = ref(0),
  short = ref(false)
let observer: ResizeObserver | undefined
onMounted(() => {
  observer = new ResizeObserver(() => {
    short.value = (workspace.value?.clientHeight || 0) < 300
    parameterHeight.value = parameterRegion.value?.clientHeight || 0
  })
  if (workspace.value) observer.observe(workspace.value)
  if (parameterRegion.value) observer.observe(parameterRegion.value)
})
onBeforeUnmount(() => observer?.disconnect())
let dragStart: { y: number; height: number } | null = null
function resizeStart(e: PointerEvent) {
  dragStart = { y: e.clientY, height: editorHeight.value }
  ;(e.currentTarget as HTMLElement).setPointerCapture(e.pointerId)
}
function resizeMove(e: PointerEvent) {
  if (dragStart)
    editorHeight.value = Math.max(120, Math.min(500, dragStart.height + e.clientY - dragStart.y))
}
function resizeKey(e: KeyboardEvent) {
  if (['ArrowUp', 'ArrowDown'].includes(e.key)) {
    e.preventDefault()
    editorHeight.value = Math.max(
      120,
      Math.min(500, editorHeight.value + (e.key === 'ArrowUp' ? -20 : 20)),
    )
  }
}
const result = ref<TypedResult | null>(null),
  cancelled = ref(false),
  error = ref<unknown>(null),
  busy = ref(false),
  requestId = ref<string | null>(null)
let generation = 0
const guard = useDraftGuard(
  () =>
    (!!sql.value.trim() && sql.value !== (props.initialSql || '')) ||
    parameters.value.length > 0 ||
    busy.value,
)
defineExpose({ confirmClose: guard })
async function run() {
  if (busy.value) return
  const current = ++generation,
    id = crypto.randomUUID()
  result.value = null
  cancelled.value = false
  error.value = null
  busy.value = true
  requestId.value = id
  try {
    const data = await api<TypedResult>('/datasources/' + props.sourceId + '/queries', 'POST', {
      requestId: id,
      sql: sql.value,
      parameters: parameters.value.map((p) => ({
        ...p,
        value: p.type === 'NULL' ? null : p.value,
      })),
      maxRows: maxRows.value,
      timeoutSeconds: timeout.value,
    })
    if (current === generation) result.value = data
  } catch (e) {
    if (current === generation) error.value = e
  } finally {
    if (current === generation) {
      busy.value = false
      requestId.value = null
    }
  }
}
async function cancel(clear = false) {
  const id = requestId.value
  generation++
  result.value = null
  error.value = null
  requestId.value = null
  busy.value = false
  cancelled.value = !clear
  if (clear) {
    sql.value = ''
    parameters.value = []
  }
  if (id) {
    try {
      await api('/datasources/' + props.sourceId + '/queries/' + id, 'DELETE')
    } catch (e) {
      if (!clear) error.value = e
    }
  }
}
function revoke() {
  void cancel(true)
}
window.addEventListener('idict:permissions-changed', revoke)
onBeforeUnmount(() => {
  revoke()
  window.removeEventListener('idict:permissions-changed', revoke)
})
</script>
<template>
  <section ref="workspace" class="query-workspace" :class="{ 'query-short': short }">
    <NForm
      class="query-form"
      :class="{ 'parameters-open': parametersOpen }"
      :style="{ height: editorHeight + (parametersOpen ? parameterHeight + 4 : 0) + 'px' }"
      @submit.prevent="run"
    >
      <div class="query-toolbar">
        <strong class="label-with-help"
          >{{ t(props.portal ? 'portal.readOnlySql' : 'sample.sql')
          }}<HelpTip v-if="!portal" :text="t('sample.queryHint')"
        /></strong>
        <span v-if="result" role="status" class="query-result-summary">{{
          t('sample.resultSummary', { rows: result.rows.length, ms: result.elapsedMillis })
        }}</span>
        <span v-else-if="!portal" class="muted">{{ t('compact.queryReadOnly') }}</span>
        <NButton
          text
          type="primary"
          :aria-expanded="parametersOpen"
          @click="parametersOpen = !parametersOpen"
          >{{ t('compact.parameters') }} ({{ parameters.length }})
          {{ parametersOpen ? '▴' : '▾' }}</NButton
        >
        <div class="panel-actions">
          <label class="query-limit"
            >{{ t('sample.rowLimit')
            }}<NInputNumber
              v-model:value="maxRows"
              size="small"
              :min="1"
              :max="1000"
              :disabled="busy"
              :input-props="{ 'aria-label': t('sample.rowLimit') }"
          /></label>
          <label class="query-limit"
            >{{ t('sample.timeout')
            }}<NInputNumber
              v-model:value="timeout"
              size="small"
              :min="1"
              :max="30"
              :disabled="busy"
              :input-props="{ 'aria-label': t('sample.timeout') }"
          /></label>
          <NButton v-if="busy" size="small" @click="cancel()">{{ t('sample.cancelQuery') }}</NButton
          ><NButton v-else size="small" @click="cancel(true)">{{ t('sample.clearQuery') }}</NButton>
          <NButton
            size="small"
            type="primary"
            attr-type="submit"
            :loading="busy"
            :disabled="!sql.trim()"
            >{{ t('sample.run') }}</NButton
          >
        </div>
      </div>
      <NInput
        v-model:value="sql"
        class="query-editor"
        type="textarea"
        :disabled="busy"
        :maxlength="16384"
        :input-props="{ 'aria-label': t('sample.sql'), spellcheck: false }"
        placeholder="SELECT * FROM table_name"
      />
      <div v-show="parametersOpen" ref="parameterRegion" class="query-parameters">
        <ParameterEditor v-model="parameters" :disabled="busy" compact />
      </div>
    </NForm>
    <div
      class="query-separator"
      role="separator"
      aria-orientation="horizontal"
      tabindex="0"
      :aria-label="t('compact.queryHeight')"
      :aria-valuenow="editorHeight"
      :aria-valuemin="120"
      :aria-valuemax="500"
      @pointerdown="resizeStart"
      @pointermove="resizeMove"
      @pointerup="dragStart = null"
      @lostpointercapture="dragStart = null"
      @keydown="resizeKey"
    />
    <ErrorNotice :error="error" />
    <div v-if="!result || busy || cancelled" class="query-result-heading">
      <p v-if="!result || busy || cancelled" role="status" class="muted">
        {{
          t(
            busy
              ? 'ui.queryRunning'
              : cancelled
                ? 'ui.queryCancelled'
                : result
                  ? result.rows.length
                    ? 'ui.resultReady'
                    : 'ui.resultEmpty'
                  : 'ui.queryIdle',
          )
        }}
      </p>
    </div>
    <TypedResultTable
      v-if="result"
      :result="result"
      hide-size-limit
      hide-row-limit
      query-headers
      :single-line-header="!result.columns.some((column) => column.fieldLabel)"
      :natural="short"
      :ordinal-label="portal ? t('portal.ordinal') : undefined"
    />
  </section>
</template>
