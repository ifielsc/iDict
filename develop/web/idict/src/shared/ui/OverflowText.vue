<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import { nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { NTooltip } from 'naive-ui'
import HighlightedText from './HighlightedText.vue'

const props = defineProps<{ text: string; highlight?: string }>()
const emit = defineEmits<{ overflow: [boolean] }>()
const element = ref<HTMLElement | null>(null),
  clipped = ref(false),
  shown = ref(false)
let observer: ResizeObserver | undefined
function measure() {
  clipped.value = !!element.value && element.value.scrollWidth > element.value.clientWidth
  emit('overflow', clipped.value)
  if (!clipped.value) shown.value = false
}
function show() {
  measure()
  shown.value = true
}
onMounted(() => {
  observer = new ResizeObserver(measure)
  if (element.value) observer.observe(element.value)
  measure()
})
watch(
  () => [props.text, props.highlight],
  async () => {
    shown.value = false
    await nextTick()
    measure()
  },
)
onBeforeUnmount(() => observer?.disconnect())
</script>
<template>
  <NTooltip
    trigger="manual"
    :show="shown && clipped"
    :keep-alive-on-hover="false"
    :duration="0"
    :delay="0"
    :style="{
      maxWidth: 'min(420px, calc(100vw - 24px))',
      whiteSpace: 'pre-wrap',
      overflowWrap: 'anywhere',
      pointerEvents: 'none',
    }"
  >
    <template #trigger>
      <span
        ref="element"
        class="overflow-text"
        :tabindex="clipped ? 0 : undefined"
        @mouseenter="show"
        @mouseleave="shown = false"
        @focus="show"
        @blur="shown = false"
        @keydown.esc="shown = false"
        ><HighlightedText :text="text" :term="highlight"
      /></span>
    </template>
    <HighlightedText :text="text" :term="highlight" />
  </NTooltip>
</template>
<style scoped>
.overflow-text {
  display: block;
  min-width: 0;
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.overflow-text:focus-visible {
  outline: 1px solid var(--accent);
  outline-offset: -1px;
}
</style>
