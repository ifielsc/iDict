<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import { ref } from 'vue'
import { NButton } from 'naive-ui'
import { useI18n } from 'vue-i18n'
import OverflowText from '../../../shared/ui/OverflowText.vue'
defineProps<{ text: string; fieldName: string; highlight?: string }>()
const emit = defineEmits<{ open: [] }>()
const clipped = ref(false)
const { t } = useI18n()
</script>
<template>
  <span class="field-remark-cell">
    <OverflowText :text="text" :highlight="highlight" @overflow="clipped = $event" />
    <NButton
      v-if="text && clipped"
      text
      type="primary"
      class="field-remark-open"
      :aria-label="t('categoryUi.readRemark', { field: fieldName })"
      @click="emit('open')"
      >…</NButton
    >
  </span>
</template>
<style scoped>
.field-remark-cell {
  display: flex;
  align-items: center;
  gap: 4px;
  min-width: 0;
}
.field-remark-cell :deep(.overflow-text) {
  flex: 1;
}
.field-remark-open {
  flex: 0 0 24px;
  height: 28px;
  font-size: 18px;
}
</style>
