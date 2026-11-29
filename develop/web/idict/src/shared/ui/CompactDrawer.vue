<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import { watch, nextTick } from 'vue'
import { NDrawer, NDrawerContent } from 'naive-ui'
const props = withDefaults(
  defineProps<{
    show: boolean
    title: string
    busy?: boolean
    width?: number
    compactTop?: boolean
    keepMounted?: boolean
  }>(),
  {
    busy: false,
    width: 600,
  },
)
let opener: HTMLElement | null = null
watch(
  () => props.show,
  (show) => {
    if (show) opener = document.activeElement instanceof HTMLElement ? document.activeElement : null
    else
      void nextTick(() => {
        if (opener?.isConnected) opener.focus()
      })
  },
)
const emit = defineEmits<{ close: [] }>()
</script>
<template>
  <NDrawer
    :show="show"
    :display-directive="keepMounted ? 'show' : 'if'"
    :width="'min(' + width + 'px, 100vw)'"
    :show-mask="true"
    :mask-closable="false"
    :trap-focus="true"
    :close-on-esc="!busy"
    :style="{ top: 'var(--header-height)', height: 'calc(100% - var(--header-height))' }"
    @update:show="
      (value) => {
        if (!value && !busy) emit('close')
      }
    "
  >
    <NDrawerContent
      :title="title"
      :closable="!busy"
      class="compact-drawer"
      :class="{ 'drawer-compact-top': compactTop }"
    >
      <slot />
      <template v-if="$slots.footer" #footer><slot name="footer" /></template>
    </NDrawerContent>
  </NDrawer>
</template>
