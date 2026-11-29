<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import { NPagination } from 'naive-ui'
import { useI18n } from 'vue-i18n'
withDefaults(
  defineProps<{ page: number; pageSize?: number; total: number; sizePicker?: boolean }>(),
  { pageSize: 20, sizePicker: false },
)
const emit = defineEmits<{ 'update:page': [number]; 'update:pageSize': [number] }>()
const { t } = useI18n()
function changeSize(size: number) {
  emit('update:pageSize', size)
  emit('update:page', 1)
}
</script>
<template>
  <footer class="table-footer">
    <span>{{ t('totalRecords', { count: total }) }}</span>
    <NPagination
      :page="page"
      :page-size="pageSize"
      :item-count="total"
      :page-slot="5"
      :show-size-picker="sizePicker"
      :page-sizes="[10, 20, 50, 100]"
      @update:page="emit('update:page', $event)"
      @update:page-size="changeSize"
    />
  </footer>
</template>
