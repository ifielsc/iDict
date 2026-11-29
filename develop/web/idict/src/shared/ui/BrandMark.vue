<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import { computed } from 'vue'
import { usePreferences } from '../preferences/store'
import lockupLight from '../../assets/brand/idict-lockup-light.svg'
import lockupDark from '../../assets/brand/idict-lockup-dark.svg'
import markLight from '../../assets/brand/idict-mark-light.svg'
import markDark from '../../assets/brand/idict-mark-dark.svg'

const props = defineProps<{ compact?: boolean; subtitle?: string }>()
const prefs = usePreferences()
const source = computed(() =>
  props.compact ? (prefs.dark ? markDark : markLight) : prefs.dark ? lockupDark : lockupLight,
)
</script>

<template>
  <span class="idict-brand" :class="{ 'idict-brand--compact': compact }">
    <img :src="source" alt="iDict" :width="compact ? 64 : 194.9" height="64" />
    <small v-if="subtitle && !compact" class="idict-brand-caption">{{ subtitle }}</small>
  </span>
</template>

<style scoped>
.idict-brand {
  display: inline-flex;
  flex-direction: column;
  width: var(--brand-width, 122px);
  max-width: 100%;
  flex: none;
}
.idict-brand img {
  display: block;
  width: 100%;
  height: auto;
}
.idict-brand-caption {
  padding-left: 41%;
  margin-top: 4px;
  color: var(--muted);
  font-size: 12px;
  font-weight: 400;
  line-height: 1.5;
  letter-spacing: 0;
  white-space: nowrap;
}
.idict-brand--compact {
  width: 40px;
}
</style>
