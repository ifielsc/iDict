<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import { NFormItem, NInput } from 'naive-ui'
import { useI18n } from 'vue-i18n'
import type { ProfileDraft } from '../forms/account'
const model = defineModel<ProfileDraft>({ required: true })
defineProps<{ disabled?: boolean; self?: boolean }>()
const { t } = useI18n()
</script>
<template>
  <NFormItem path="displayName" :label="t('identity.displayName')">
    <NInput
      v-model:value="model.displayName"
      :maxlength="128"
      :disabled="disabled"
      :input-props="{ 'aria-label': t('identity.displayName') }"
    />
  </NFormItem>
  <NFormItem path="department" :label="t('identity.department')">
    <NInput
      v-model:value="model.department"
      :maxlength="128"
      :disabled="disabled || self"
      :input-props="{ 'aria-label': t('identity.department') }"
    />
  </NFormItem>
  <NFormItem path="phone" :label="t('identity.phone')">
    <NInput
      v-model:value="model.phone"
      :maxlength="32"
      :disabled="disabled"
      :input-props="{ 'aria-label': t('identity.phone'), autocomplete: 'tel' }"
    />
  </NFormItem>
  <NFormItem path="email" class="identity-wide" :label="t('identity.email')">
    <NInput
      v-model:value="model.email"
      :maxlength="254"
      :disabled="disabled"
      :input-props="{ 'aria-label': t('identity.email'), autocomplete: 'email' }"
    />
  </NFormItem>
  <NFormItem v-if="!self" path="remark" class="identity-wide" :label="t('identity.remark')">
    <NInput
      v-model:value="model.remark"
      type="textarea"
      :autosize="{ minRows: 3, maxRows: 5 }"
      :maxlength="1000"
      :disabled="disabled"
      :input-props="{ 'aria-label': t('identity.remark') }"
    />
  </NFormItem>
</template>
