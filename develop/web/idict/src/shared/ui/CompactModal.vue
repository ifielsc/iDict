<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import { NModal } from 'naive-ui'
withDefaults(defineProps<{ show: boolean; title: string; width?: number; busy?: boolean }>(), {
  width: 600,
  busy: false,
})
const emit = defineEmits<{ close: [] }>()
</script>
<template>
  <NModal
    :show="show"
    preset="card"
    class="compact-modal"
    :title="title"
    :style="{ width: 'min(' + width + 'px, calc(100vw - 24px))' }"
    :mask-closable="false"
    :close-on-esc="!busy"
    :closable="!busy"
    @update:show="
      (value) => {
        if (!value && !busy) emit('close')
      }
    "
  >
    <slot />
    <template v-if="$slots.footer" #footer><slot name="footer" /></template>
  </NModal>
</template>
