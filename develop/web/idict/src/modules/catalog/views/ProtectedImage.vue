<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import { ref, watch, onBeforeUnmount } from 'vue'
import { imageBlob } from '../../../shared/api/http'
import ErrorNotice from '../../../shared/ui/ErrorNotice.vue'
const props = defineProps<{ id: string; alt: string }>()
const url = ref(''),
  error = ref<unknown>(null)
let sequence = 0
function clear() {
  sequence++
  if (url.value) URL.revokeObjectURL(url.value)
  url.value = ''
}
async function load() {
  clear()
  const current = sequence
  error.value = null
  try {
    const blob = await imageBlob('/attachments/' + props.id)
    if (current === sequence) url.value = URL.createObjectURL(blob)
  } catch (e) {
    if (current === sequence) error.value = e
  }
}
watch(
  () => props.id,
  () => {
    void load()
  },
  { immediate: true },
)
window.addEventListener('idict:permissions-changed', clear)
onBeforeUnmount(() => {
  clear()
  window.removeEventListener('idict:permissions-changed', clear)
})
</script>
<template>
  <ErrorNotice :error="error" /><img
    v-if="url"
    :src="url"
    :alt="alt"
    style="max-width: 100%; max-height: 420px; object-fit: contain"
  />
</template>
