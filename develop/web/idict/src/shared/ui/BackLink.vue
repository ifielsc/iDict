<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import { NButton } from 'naive-ui'
import AppIcon from './AppIcon.vue'
</script>
<template>
  <NButton text type="primary" class="back-link"
    ><template #icon><AppIcon name="back" /></template><slot
  /></NButton>
</template>
