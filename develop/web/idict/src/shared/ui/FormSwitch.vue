<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import { NFormItem, NSwitch } from 'naive-ui'
defineProps<{ value: boolean; label: string; disabled?: boolean }>()
defineEmits<{ 'update:value': [value: boolean] }>()
</script>
<template>
  <NFormItem :label="label" label-placement="left" :show-feedback="false" class="form-switch-field">
    <NSwitch
      :value="value"
      :disabled="disabled"
      :aria-label="label"
      @update:value="$emit('update:value', $event)"
    />
  </NFormItem>
</template>
