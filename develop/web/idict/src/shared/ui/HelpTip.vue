<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, useId } from 'vue'
import { NPopover } from 'naive-ui'
import { useI18n } from 'vue-i18n'
import AppIcon from './AppIcon.vue'
defineProps<{ text: string; label?: string }>()
const { t } = useI18n()
const open = ref(false)
const id = useId()
let focused = false
let closeTimer: ReturnType<typeof setTimeout> | undefined
function clearTimer() {
  clearTimeout(closeTimer)
  closeTimer = undefined
}
function show() {
  clearTimer()
  open.value = true
}
function leave() {
  clearTimer()
  if (!focused) closeTimer = setTimeout(() => (open.value = false), 150)
}
function focus() {
  focused = true
  show()
}
function blur() {
  focused = false
  leave()
}
function dismiss() {
  clearTimer()
  open.value = false
}
function escape(event: KeyboardEvent) {
  if (open.value && event.key === 'Escape') {
    event.preventDefault()
    event.stopPropagation()
    dismiss()
  }
}
onMounted(() => document.addEventListener('keydown', escape, true))
onBeforeUnmount(() => {
  clearTimer()
  document.removeEventListener('keydown', escape, true)
})
</script>
<template>
  <NPopover
    :show="open"
    trigger="manual"
    placement="bottom-start"
    :style="{ padding: 0 }"
    @clickoutside="dismiss"
  >
    <template #trigger
      ><button
        type="button"
        class="help-trigger"
        :aria-label="label || t('visual.help')"
        :aria-expanded="open"
        :aria-describedby="open ? id : undefined"
        @pointerenter="show"
        @pointerleave="leave"
        @focus="focus"
        @blur="blur"
        @click="show"
      >
        <AppIcon name="help" /></button
    ></template>
    <div :id="id" class="help-content" role="tooltip" @pointerenter="show" @pointerleave="leave">
      {{ text }}
    </div>
  </NPopover>
</template>
