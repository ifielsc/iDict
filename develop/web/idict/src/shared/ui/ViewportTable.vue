<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import { NDataTable } from 'naive-ui'
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
defineOptions({ inheritAttrs: false })
const props = defineProps<{ naturalOnMobile?: boolean; natural?: boolean }>()
const narrow = ref(false)
const media = window.matchMedia('(max-width: 640px)')
function measure() {
  narrow.value = media.matches
}
onMounted(() => {
  measure()
  media.addEventListener('change', measure)
})
onBeforeUnmount(() => media.removeEventListener('change', measure))
const natural = computed(() => props.natural || (props.naturalOnMobile && narrow.value))
</script>
<template>
  <div class="viewport-table">
    <NDataTable
      v-bind="$attrs"
      size="small"
      :bordered="false"
      :flex-height="!natural"
      :style="{ height: natural ? 'auto' : '100%' }"
      ><template v-if="$slots.empty" #empty><slot name="empty" /></template
    ></NDataTable>
  </div>
</template>
