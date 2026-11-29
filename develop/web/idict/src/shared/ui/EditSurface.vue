<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import CompactModal from './CompactModal.vue'
import CompactDrawer from './CompactDrawer.vue'
defineProps<{ inline?: boolean; drawer?: boolean; title: string; width?: number; busy?: boolean }>()
const emit = defineEmits<{ close: [] }>()
</script>
<template>
  <template v-if="inline"><slot /></template>
  <component
    :is="drawer ? CompactDrawer : CompactModal"
    v-else
    :show="true"
    :title="title"
    :width="width"
    :busy="busy"
    @close="emit('close')"
  >
    <slot />
    <template #footer><slot name="footer" /></template>
  </component>
</template>
