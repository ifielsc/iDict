<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import { computed } from 'vue'
import ProtectedImage from './ProtectedImage.vue'
const props = defineProps<{ text: string }>()
const lines = computed(() =>
  props.text.split(/\r?\n/).map((line) => {
    const parts: { text?: string; id?: string; alt?: string }[] = []
    let start = 0
    for (const m of line.matchAll(/!\[([^\]\r\n]{0,128})\]\(attachment:([1-9][0-9]*)\)/g)) {
      parts.push({ text: line.slice(start, m.index) }, { id: m[2], alt: m[1] })
      start = m.index + m[0].length
    }
    parts.push({ text: line.slice(start) })
    const heading = /^#{1,3} /.test(line),
      bullet = line.startsWith('- ')
    if (parts[0]?.text && heading) parts[0].text = parts[0].text.replace(/^#{1,3} /, '')
    if (parts[0]?.text && bullet) parts[0].text = '• ' + parts[0].text.slice(2)
    return { parts, heading }
  }),
)
</script>
<template>
  <div class="description-view">
    <p v-for="(line, i) in lines" :key="i" :class="{ 'description-heading': line.heading }">
      <template v-for="(part, j) in line.parts" :key="j"
        ><ProtectedImage v-if="part.id" :id="part.id" :alt="part.alt || ''" /><span v-else>{{
          part.text
        }}</span></template
      >
    </p>
  </div>
</template>
<style scoped>
.description-view {
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}
.description-heading {
  font-size: 1.1em;
  font-weight: 600;
}
</style>
