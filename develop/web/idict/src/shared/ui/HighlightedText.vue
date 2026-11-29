<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import { computed } from 'vue'
import { highlightParts } from './highlight'
const props = defineProps<{ text: string; term?: string }>()
const parts = computed(() => highlightParts(props.text, props.term))
</script>
<template>
  <template v-for="(part, index) in parts" :key="index">
    <mark v-if="part.matched" class="search-match">{{ part.text }}</mark>
    <template v-else>{{ part.text }}</template>
  </template>
</template>
<style scoped>
.search-match {
  background: var(--searchMatch);
  color: var(--searchMatchText);
  font: inherit;
  padding: 0;
  border-radius: 2px;
  box-decoration-break: clone;
}
</style>
