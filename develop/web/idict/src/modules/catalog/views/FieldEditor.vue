<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import { computed, ref, onBeforeUnmount, watch, nextTick, onMounted } from 'vue'
import { useI18n } from 'vue-i18n'
import { NButton, NInput, NSelect, NSpace, useMessage, type InputInst } from 'naive-ui'
import { api, ApiError } from '../../../shared/api/http'
import ErrorNotice from '../../../shared/ui/ErrorNotice.vue'
import { useDraftGuard } from '../../../shared/forms/use-draft-guard'
import type { ObjectDetail, Note } from '../model/contracts'
const tableScroll = ref<HTMLElement | null>(null)
const props = defineProps<{ detail: ObjectDetail; readOnly: boolean }>()
const emit = defineEmits<{ saved: []; details: [name: string] }>()
const { t } = useI18n(),
  message = useMessage()
type Draft = { base: Note; mode: 'INHERIT' | 'OVERRIDE'; label: string; remark: string }
const drafts = ref<Record<string, Draft>>({})
const failures = ref<Record<string, unknown>>({})
const conflicts = ref<Record<string, Note>>({})
const active = ref<string | null>(null),
  busy = ref(false)
let generation = 0
const inputs = new Map<string, InputInst>()
const canEdit = computed(
  () =>
    !props.readOnly &&
    props.detail.actions.includes('SYSTEM_MANAGE') &&
    ['TABLE', 'VIEW'].includes(props.detail.summary.objectType),
)
const clone = (n: Note): Note => ({ ...n })
const original = (name: string) => props.detail.columnNotes[name]!
function value(name: string, part: 'label' | 'remark') {
  const d = drafts.value[name]
  return d
    ? d[part]
    : (part === 'label' ? original(name)?.fieldLabel : original(name)?.fieldRemark) || ''
}
function changed(d: Draft) {
  return (
    d.mode !== d.base.commentMode ||
    (d.mode === 'OVERRIDE' &&
      (d.label !== (d.base.fieldLabel || '') || d.remark !== (d.base.fieldRemark || '')))
  )
}
const dirty = computed(() => Object.entries(drafts.value).filter(([, d]) => changed(d)))
const guard = useDraftGuard(() => dirty.value.length > 0 || busy.value)
async function confirmClose() {
  return !busy.value && (await guard())
}
defineExpose({
  confirmClose,
  resetDrafts: clear,
  finishEditing: () => {
    active.value = null
  },
})
function outside(event: PointerEvent) {
  if (busy.value || !active.value) return
  const row = (event.target as Element).closest('.field-active')
  if (!row || !tableScroll.value?.contains(row)) active.value = null
}
onMounted(() => document.addEventListener('pointerdown', outside))
const rows = computed(() => props.detail.structure.columns)
function begin(name: string, focus: 'label' | 'remark' | null = 'label') {
  if (!canEdit.value || busy.value) return
  if (!drafts.value[name]) {
    const n = original(name)
    drafts.value[name] = {
      base: clone(n),
      mode: n.commentMode,
      label: n.fieldLabel || '',
      remark: n.fieldRemark || '',
    }
  }
  active.value = name
  if (focus) void nextTick(() => inputs.get(name + ':' + focus)?.focus())
}
function change(name: string, part: 'label' | 'remark', text: string) {
  begin(name, null)
  const d = drafts.value[name]
  if (!d) return
  d.mode = 'OVERRIDE'
  d[part] = text
}
function mode(name: string, next: 'INHERIT' | 'OVERRIDE') {
  begin(name, null)
  const d = drafts.value[name]
  if (!d) return
  d.mode = next
  if (next === 'INHERIT') {
    d.label = original(name).sourceFieldLabel || ''
    d.remark = original(name).sourceFieldRemark || ''
  }
}
function cellKey(event: KeyboardEvent, name: string, part: 'label' | 'remark') {
  if (event.key === 'Escape') {
    const d = drafts.value[name]
    if (d) {
      d[part] = (part === 'label' ? d.base.fieldLabel : d.base.fieldRemark) || ''
      if (d.label === (d.base.fieldLabel || '') && d.remark === (d.base.fieldRemark || ''))
        d.mode = d.base.commentMode
    }
    active.value = null
  } else if (event.key === 'Enter' && !event.shiftKey) {
    event.preventDefault()
    active.value = null
  }
}
async function cancel() {
  if (busy.value || !(await guard())) return
  drafts.value = {}
  failures.value = {}
  conflicts.value = {}
  active.value = null
}
function resolve(name: string, keepMine: boolean) {
  const latest = conflicts.value[name],
    draft = drafts.value[name]
  if (!latest || !draft) return
  if (keepMine) draft.base = clone(latest)
  else {
    delete drafts.value[name]
    emit('saved')
  }
  delete conflicts.value[name]
  delete failures.value[name]
}
async function save() {
  if (busy.value || !canEdit.value) return
  const token = generation,
    objectId = props.detail.summary.id
  busy.value = true
  let successful = 0
  try {
    for (const [name, d] of [...dirty.value]) {
      if (token !== generation || !canEdit.value) break
      if (conflicts.value[name]) continue
      delete failures.value[name]
      try {
        await api(
          '/catalog/objects/' + objectId + '/columns/' + d.base.columnKey + '/note',
          'PUT',
          {
            commentMode: d.mode,
            commentOverride: null,
            fieldLabel: d.mode === 'OVERRIDE' ? d.label : null,
            fieldRemark: d.mode === 'OVERRIDE' ? d.remark : null,
            description: d.base.description,
            updateFrequency: null,
            businessUpdatedAt: null,
            revision: d.base.revision,
          },
        )
        if (token !== generation) break
        delete drafts.value[name]
        if (active.value === name) active.value = null
        delete conflicts.value[name]
        successful++
      } catch (e) {
        if (token !== generation) break
        if (e instanceof ApiError && [401, 403, 404].includes(e.status)) {
          clear()
          emit('saved')
          break
        }
        failures.value[name] = e
        if (e instanceof ApiError && e.detail.code === 'CONFLICT') {
          try {
            const latest = await api<ObjectDetail>('/catalog/objects/' + objectId)
            if (token !== generation) break
            const n = latest.columnNotes[name]
            if (n && latest.actions.includes('SYSTEM_MANAGE')) conflicts.value[name] = n
            else {
              clear()
              emit('saved')
              break
            }
          } catch (refreshError) {
            if (refreshError instanceof ApiError && [401, 403, 404].includes(refreshError.status)) {
              clear()
              emit('saved')
              break
            }
          }
        }
      }
    }
    if (token === generation && successful) {
      message.success(() => t('ui.savedItems', { count: successful }))
      emit('saved')
    }
  } finally {
    busy.value = false
  }
}
function clear() {
  generation++
  drafts.value = {}
  failures.value = {}
  conflicts.value = {}
  active.value = null
}
watch(() => props.detail.summary.id, clear)
watch(canEdit, (allowed) => {
  if (!allowed) clear()
})
watch(
  () => props.detail.columnNotes,
  (notes) => {
    for (const name of Object.keys(drafts.value)) if (!notes[name]) delete drafts.value[name]
  },
)
window.addEventListener('idict:permissions-changed', clear)
onBeforeUnmount(() => {
  document.removeEventListener('pointerdown', outside)
  clear()
  window.removeEventListener('idict:permissions-changed', clear)
})
</script>
<template>
  <section class="field-workspace">
    <div
      ref="tableScroll"
      class="field-table-scroll"
      tabindex="0"
      :aria-label="t('catalog.columns')"
    >
      <table class="field-table">
        <thead>
          <tr>
            <th>#</th>
            <th>{{ t('ui.physicalName') }}</th>
            <th>{{ t('ui.fieldLabel') }}</th>
            <th>{{ t('catalog.rawType') }}</th>
            <th>{{ t('catalog.nullable') }}</th>
            <th>{{ t('ui.fieldRemark') }}</th>
            <th v-if="canEdit">{{ t('ui.origin') }}</th>
            <th>{{ t('ui.details') }}</th>
          </tr>
        </thead>
        <tbody>
          <tr
            v-for="row in rows"
            :key="row.name"
            :class="{
              'field-active': active === row.name,
              'field-dirty': drafts[row.name] && changed(drafts[row.name]!),
            }"
          >
            <td>
              <span
                v-if="drafts[row.name] && changed(drafts[row.name]!)"
                :aria-label="t('unsaved')"
                class="dirty-dot"
                >●</span
              >{{ row.ordinal }}
            </td>
            <td class="physical-name">{{ row.name }}</td>
            <td>
              <NInput
                v-if="canEdit && active === row.name"
                :ref="
                  (el) => {
                    if (el) inputs.set(row.name + ':label', el as unknown as InputInst)
                  }
                "
                :value="value(row.name, 'label')"
                :disabled="busy"
                :maxlength="4000"
                :input-props="{ 'aria-label': row.name + ' ' + t('ui.fieldLabel') }"
                @update:value="(v) => change(row.name, 'label', v)"
                @keydown="(e) => cellKey(e, row.name, 'label')"
              />
              <button
                v-else-if="canEdit"
                class="cell-editor"
                @click="begin(row.name)"
                @keydown.enter="begin(row.name)"
                @keydown.f2.prevent="begin(row.name)"
              >
                {{ value(row.name, 'label') || '—' }} <span>✎</span>
              </button>
              <span v-else>{{ value(row.name, 'label') || '—' }}</span>
            </td>
            <td class="physical-name">{{ row.displayType || row.rawType }}</td>
            <td>
              {{ row.nullable == null ? '—' : t(row.nullable ? 'catalog.yes' : 'catalog.no') }}
            </td>
            <td>
              <NInput
                v-if="canEdit && active === row.name"
                :ref="
                  (el) => {
                    if (el) inputs.set(row.name + ':remark', el as unknown as InputInst)
                  }
                "
                :value="value(row.name, 'remark')"
                :disabled="busy"
                type="textarea"
                :autosize="{ minRows: 1, maxRows: 4 }"
                :maxlength="4000"
                :input-props="{ 'aria-label': row.name + ' ' + t('ui.fieldRemark') }"
                @update:value="(v) => change(row.name, 'remark', v)"
                @keydown="(e) => cellKey(e, row.name, 'remark')"
              />
              <button
                v-else-if="canEdit"
                class="cell-editor"
                @click="begin(row.name, 'remark')"
                @keydown.f2.prevent="begin(row.name, 'remark')"
              >
                {{ value(row.name, 'remark') || '—' }} <span>✎</span>
              </button>
              <span v-else class="remark-text">{{ value(row.name, 'remark') || '—' }}</span>
            </td>
            <td v-if="canEdit">
              <NSelect
                v-if="active === row.name"
                :value="drafts[row.name]?.mode || original(row.name)?.commentMode"
                :disabled="busy"
                size="small"
                :aria-label="row.name + ' ' + t('ui.origin')"
                :options="[
                  { value: 'INHERIT', label: t('ui.followSource') },
                  { value: 'OVERRIDE', label: t('ui.manualOverride') },
                ]"
                @update:value="(v) => mode(row.name, v)"
              /><button
                v-else
                type="button"
                class="source-mode"
                :aria-label="row.name + ' ' + t('ui.origin')"
                @click="begin(row.name, null)"
              >
                {{
                  t(
                    (drafts[row.name]?.mode || original(row.name)?.commentMode) === 'INHERIT'
                      ? 'ui.followSource'
                      : 'ui.manualOverride',
                  )
                }}
              </button>
            </td>
            <td>
              <NButton text type="primary" @click="emit('details', row.name)">{{
                t('ui.details')
              }}</NButton>
            </td>
          </tr>
          <tr v-if="!rows.length">
            <td :colspan="7 + (canEdit ? 1 : 0)" class="muted">
              {{ t('ui.noFields') }}
            </td>
          </tr>
        </tbody>
      </table>
    </div>
    <p
      v-if="active && original(active)?.parseStatus === 'AMBIGUOUS'"
      class="inline-warning"
      role="status"
    >
      {{ t('ui.parseWarning') }}
    </p>
    <p
      v-if="
        active &&
        drafts[active]?.mode === 'OVERRIDE' &&
        !value(active, 'label') &&
        !value(active, 'remark')
      "
      class="muted"
    >
      {{ t('knowledge.emptyOverride') }}
    </p>
    <section v-for="(failure, name) in failures" :key="name" class="field-failure">
      <strong>{{ name }}</strong
      ><ErrorNotice :error="failure" />
      <template v-if="conflicts[name] && drafts[name]">
        <p>
          {{ t('ui.serverValues') }}: {{ conflicts[name]!.fieldLabel }} /
          {{ conflicts[name]!.fieldRemark }}
        </p>
        <p>{{ t('ui.myDraft') }}: {{ drafts[name]!.label }} / {{ drafts[name]!.remark }}</p>
        <NSpace
          ><NButton :disabled="busy" @click="resolve(String(name), false)">{{
            t('ui.useServer')
          }}</NButton>
          <NButton :disabled="busy" @click="resolve(String(name), true)">{{
            t('ui.keepDraft')
          }}</NButton></NSpace
        >
      </template>
    </section>
    <footer v-if="canEdit && dirty.length" class="field-save-bar">
      <div>
        <strong>{{ t('ui.modifiedItems', { count: dirty.length }) }}</strong
        ><small>{{ t('ui.saveHint') }}</small>
      </div>
      <NSpace
        ><NButton :disabled="busy" @click="cancel">{{ t('ui.cancelChanges') }}</NButton
        ><NButton type="primary" :loading="busy" @click="save">{{
          t('ui.saveItems', { count: dirty.length })
        }}</NButton></NSpace
      >
    </footer>
  </section>
</template>
