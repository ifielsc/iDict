<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { NButton, NInput, NSelect } from 'naive-ui'
import { useI18n } from 'vue-i18n'
import {
  buildCondition,
  conditionIssue,
  nameClause,
  simpleCondition,
  type SimpleCategoryCondition,
  type NameClause,
} from '../model/category-condition'
const props = defineProps<{ modelValue: string; nullable?: boolean; disabled?: boolean }>()
const emit = defineEmits<{ 'update:modelValue': [string] }>()
const { t } = useI18n()
const advanced = ref(false)
const parsed = computed(() => {
  try {
    return JSON.parse(props.modelValue)
  } catch {
    return undefined
  }
})
const projected = computed(() => simpleCondition(parsed.value))
const fresh = (): SimpleCategoryCondition => ({
  include: [nameClause()],
  exclude: [],
  includeMode: 'any',
  excludeMode: 'any',
})
const simple = ref<SimpleCategoryCondition>(projected.value || fresh())
const filterCache = ref(JSON.stringify(buildCondition(fresh()), null, 2))
let simpleEcho: string | null = null
watch(
  () => props.modelValue,
  (value) => {
    if (value === simpleEcho) {
      simpleEcho = null
      return
    }
    if (projected.value) simple.value = projected.value
  },
)
const isDefault = computed(() => props.nullable && parsed.value === null)
const canSimple = computed(() => !!projected.value || isDefault.value)
const showAdvanced = computed(() => advanced.value || !canSimple.value)
const jsonError = computed(() => {
  try {
    const value = JSON.parse(props.modelValue)
    if (value === null && props.nullable) return ''
    const issue = conditionIssue(value)
    return issue
      ? t('categoryUi.jsonCondition', {
          path: issue.path,
          reason: t('categoryUi.issue.' + issue.reason),
        })
      : ''
  } catch (e) {
    const match = String(e).match(/position (\d+)/)
    if (!match) return t('categoryUi.jsonSyntax')
    const prefix = props.modelValue.slice(0, Number(match[1])),
      lines = prefix.split('\n')
    return t('categoryUi.jsonPosition', {
      line: lines.length,
      column: lines[lines.length - 1]!.length + 1,
    })
  }
})
function publish() {
  simpleEcho = JSON.stringify(buildCondition(simple.value), null, 2)
  emit('update:modelValue', simpleEcho)
}
function update(group: 'include' | 'exclude', rows: NameClause[]) {
  simple.value[group] = rows
  publish()
}
function relation(group: 'include' | 'exclude', mode: 'any' | 'all') {
  simple.value[group === 'include' ? 'includeMode' : 'excludeMode'] = mode
  publish()
}
function change(
  group: 'include' | 'exclude',
  index: number,
  part: keyof NameClause,
  value: string,
) {
  update(
    group,
    simple.value[group].map((r, i) => (i === index ? { ...r, [part]: value } : r)),
  )
}
function json(value: string) {
  simpleEcho = null
  emit('update:modelValue', value)
}
function scope(value: string) {
  if (value === 'ALL') {
    filterCache.value = props.modelValue
    advanced.value = false
    json('null')
  } else json(filterCache.value)
}
function format() {
  try {
    json(JSON.stringify(JSON.parse(props.modelValue), null, 2))
  } catch {
    /* Error remains visible next to the editor. */
  }
}
</script>
<template>
  <section class="rule-condition-editor">
    <NSelect
      v-if="nullable"
      class="rule-condition-scope"
      :value="isDefault ? 'ALL' : 'FILTER'"
      :disabled="disabled"
      :aria-label="t('categoryUi.sampleScope')"
      :options="[
        { value: 'ALL', label: t('sample.defaultRule') },
        { value: 'FILTER', label: t('categoryUi.filtered') },
      ]"
      @update:value="scope"
    />
    <div class="panel-toolbar">
      <span>{{ t(showAdvanced ? 'categoryUi.advanced' : 'categoryUi.simple') }}</span>
      <NButton
        size="small"
        :disabled="disabled || (showAdvanced && !canSimple)"
        @click="advanced = !showAdvanced"
        >{{ t(showAdvanced ? 'categoryUi.simple' : 'categoryUi.advanced') }}</NButton
      >
    </div>
    <template v-if="showAdvanced">
      <NInput
        :value="modelValue"
        type="textarea"
        class="rule-json"
        :disabled="disabled"
        :status="jsonError ? 'error' : undefined"
        :autosize="{ minRows: 8, maxRows: 18 }"
        :input-props="{ 'aria-label': t('categoryUi.jsonLabel'), spellcheck: false }"
        @update:value="json"
      />
      <p v-if="jsonError" class="rule-json-error" role="alert">{{ jsonError }}</p>
      <p v-else-if="!canSimple" class="form-hint">{{ t('categoryUi.jsonOnly') }}</p>
      <div class="rule-json-actions">
        <NButton size="small" :disabled="disabled || parsed === undefined" @click="format">{{
          t('categoryUi.formatJson')
        }}</NButton>
      </div>
    </template>
    <p v-else-if="isDefault" class="form-hint">{{ t('formUi.defaultHint') }}</p>
    <template v-else>
      <section
        v-for="group in ['include', 'exclude'] as const"
        :key="group"
        class="category-condition-group"
        :data-group="group"
      >
        <div class="rule-condition-heading">
          <strong>{{ t('categoryUi.' + group) }}</strong>
          <NSelect
            class="rule-relation"
            :value="simple[group === 'include' ? 'includeMode' : 'excludeMode']"
            :disabled="disabled"
            :aria-label="t('categoryUi.relationLabel.' + group)"
            :options="
              ['any', 'all'].map((value) => ({ value, label: t('categoryUi.relation.' + value) }))
            "
            @update:value="relation(group, $event)"
          />
        </div>
        <p class="form-hint">
          {{
            t(
              'categoryUi.hint.' +
                group +
                '.' +
                simple[group === 'include' ? 'includeMode' : 'excludeMode'],
            )
          }}
        </p>
        <div v-for="(row, index) in simple[group]" :key="index" class="category-condition-row">
          <NSelect
            :value="row.operator"
            :disabled="disabled"
            :aria-label="t('ui.operator')"
            :options="
              ['STARTS_WITH', 'ENDS_WITH', 'EQUALS', 'CONTAINS'].map((value) => ({
                value,
                label: t('ui.conditionOperator.' + value),
              }))
            "
            @update:value="change(group, index, 'operator', $event)"
          />
          <NInput
            :value="row.value"
            :disabled="disabled"
            :maxlength="128"
            :placeholder="t('categoryUi.valuePlaceholder')"
            :input-props="{ 'aria-label': t('ui.conditionField.NAME') }"
            @update:value="change(group, index, 'value', $event)"
          />
          <NButton
            text
            :disabled="disabled || (group === 'include' && simple[group].length === 1)"
            :aria-label="t('delete')"
            @click="
              update(
                group,
                simple[group].filter((_, i) => i !== index),
              )
            "
            >×</NButton
          >
        </div>
        <NButton
          size="small"
          :disabled="disabled || simple[group].length >= 30"
          @click="update(group, [...simple[group], nameClause()])"
          >{{ t('categoryUi.add.' + group) }}</NButton
        >
      </section>
      <p class="form-hint">{{ t('categoryUi.nameHint') }}</p>
    </template>
  </section>
</template>
<style scoped>
.rule-condition-editor {
  width: 100%;
  min-width: 0;
}
.rule-condition-scope {
  margin-bottom: 12px;
}
.category-condition-group + .category-condition-group {
  margin-top: 16px;
}
.category-condition-group .form-hint {
  margin: 4px 0 8px;
}
.rule-condition-heading {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}
.rule-condition-heading > .rule-relation {
  width: 136px !important;
  max-width: 136px;
  flex: 0 0 136px;
}
.category-condition-row {
  display: grid;
  grid-template-columns: 110px minmax(0, 1fr) 24px;
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
}
.rule-json-error {
  color: var(--error);
  font-size: 12px;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}
.rule-json-actions {
  margin-top: 8px;
}
.rule-json :deep(textarea) {
  font-family: var(--font-mono, monospace);
}
@media (max-width: 480px) {
  .category-condition-row {
    grid-template-columns: 94px minmax(0, 1fr) 24px;
    gap: 4px;
  }
}
</style>
