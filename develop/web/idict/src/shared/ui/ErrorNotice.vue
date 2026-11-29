<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import { computed } from 'vue'
import { NAlert } from 'naive-ui'
import { useI18n } from 'vue-i18n'
import { ApiError } from '../api/http'
const props = defineProps<{ error: unknown }>()
const { t, te } = useI18n()
const detail = computed(() => (props.error instanceof ApiError ? props.error.detail : null))
const message = computed(() => {
  const key = 'error.' + (detail.value?.code || 'INTERNAL_ERROR')
  return te(key) ? t(key) : t('error.INTERNAL_ERROR')
})
</script>
<template>
  <NAlert v-if="error" type="error" role="alert" :show-icon="false" class="error-notice"
    >{{ message
    }}<small v-if="detail?.traceId">{{ t('trace') }}: {{ detail.traceId }}</small></NAlert
  >
</template>
