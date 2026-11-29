<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import { NButton, NInput, NSelect } from 'naive-ui'
import { useI18n } from 'vue-i18n'
import type { QueryParameter } from '../model/samples'
const props = defineProps<{ modelValue: QueryParameter[]; disabled?: boolean; compact?: boolean }>()
const emit = defineEmits<{ 'update:modelValue': [QueryParameter[]] }>()
const { t } = useI18n()
const types = [
  'STRING',
  'INTEGER',
  'DECIMAL',
  'BOOLEAN',
  'DATE',
  'TIME',
  'TIMESTAMP',
  'TIMESTAMP_TZ',
  'NULL',
]
function update(index: number, part: 'type' | 'value', value: string) {
  emit(
    'update:modelValue',
    props.modelValue.map((p, i) =>
      i === index
        ? {
            ...p,
            [part]: value,
            ...(part === 'type' ? { value: value === 'NULL' ? null : p.value || '' } : {}),
          }
        : p,
    ),
  )
}
</script>
<template>
  <div class="parameter-editor" :class="{ compact: compact }">
    <p v-if="!compact && !modelValue.length" class="muted">{{ t('ui.noParameters') }}</p>
    <div v-for="(parameter, i) in modelValue" :key="i" class="parameter-row">
      <span>{{ i + 1 }}</span>
      <NSelect
        :size="compact ? 'small' : 'medium'"
        :theme-overrides="
          compact ? { peers: { InternalSelection: { heightSmall: '28px' } } } : undefined
        "
        :value="parameter.type"
        :disabled="disabled"
        :options="types.map((value) => ({ value, label: t('sampleType.' + value) }))"
        :aria-label="t('ui.parameterType') + ' ' + (i + 1)"
        @update:value="update(i, 'type', $event)"
      />
      <NInput
        :size="compact ? 'small' : 'medium'"
        :theme-overrides="compact ? { heightSmall: '28px' } : undefined"
        :value="parameter.value || ''"
        :disabled="disabled || parameter.type === 'NULL'"
        :placeholder="parameter.type === 'NULL' ? 'NULL' : t('ui.parameterValue')"
        :input-props="{ 'aria-label': t('ui.parameterValue') + ' ' + (i + 1) }"
        @update:value="update(i, 'value', $event)"
      />
      <NButton
        :size="compact ? 'small' : 'medium'"
        :text="compact"
        type="error"
        :disabled="disabled"
        :aria-label="t('ui.removeParameter') + ' ' + (i + 1)"
        @click="
          emit(
            'update:modelValue',
            modelValue.filter((_, j) => j !== i),
          )
        "
        >{{ compact ? '×' : t('delete') }}</NButton
      >
    </div>
    <NButton
      :size="compact ? 'small' : 'medium'"
      :text="compact"
      :type="compact ? 'primary' : 'default'"
      :disabled="disabled || modelValue.length >= 100"
      @click="emit('update:modelValue', [...modelValue, { type: 'STRING', value: '' }])"
      >＋ {{ t('ui.addParameter') }}</NButton
    >
  </div>
</template>
