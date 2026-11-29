<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import { computed, onBeforeUnmount, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { NButton, NForm, NFormItem, NInput, useMessage, type FormRules } from 'naive-ui'
import { useI18n } from 'vue-i18n'
import { api } from '../../../shared/api/http'
import { useAuth } from '../public/session'
import { useDraftGuard } from '../../../shared/forms/use-draft-guard'
import { useFormValidation } from '../../../shared/forms/use-form-validation'
import { validPassword } from '../../../shared/forms/account'
import CompactDrawer from '../../../shared/ui/CompactDrawer.vue'
import ErrorNotice from '../../../shared/ui/ErrorNotice.vue'
const emit = defineEmits<{ close: [] }>()
const { t } = useI18n(),
  auth = useAuth(),
  router = useRouter(),
  message = useMessage()
const busy = ref(false),
  error = ref<unknown>(null)
const password = reactive({ currentPassword: '', newPassword: '', confirmation: '' })
let active = true
const clearPasswords = () => {
  password.currentPassword = password.newPassword = password.confirmation = ''
}
const guard = useDraftGuard(() => !!auth.user && Object.values(password).some(Boolean))
const { form, required, validate } = useFormValidation()
const rules = computed<FormRules>(() => ({
  currentPassword: required(t('identity.currentPassword'), false),
  newPassword: [
    required(t('identity.newPassword'), false),
    {
      trigger: ['blur', 'input'],
      validator: (_rule, value: string) =>
        !value || validPassword(value) || new Error(t('passwordHint')),
    },
    {
      trigger: ['blur', 'input'],
      validator: (_rule, value: string) =>
        !value || value !== password.currentPassword || new Error(t('identity.unchanged')),
    },
  ],
  confirmation: [
    required(t('identity.confirmation'), false),
    {
      trigger: ['blur', 'input'],
      validator: (_rule, value: string) =>
        value === password.newPassword || new Error(t('identity.mismatch')),
    },
  ],
}))
async function confirmClose() {
  return !busy.value && (await guard())
}
defineExpose({ confirmClose, busy })
async function close() {
  if (!busy.value && (await guard())) {
    clearPasswords()
    emit('close')
  }
}
async function save() {
  if (busy.value || !(await validate())) return
  busy.value = true
  error.value = null
  try {
    await api('/auth/change-password', 'POST', { ...password })
    clearPasswords()
    auth.clear()
    emit('close')
    message.success(() => t('identity.passwordDone'), { duration: 5000 })
    await router.replace('/login')
  } catch (e) {
    if (active) error.value = e
  } finally {
    clearPasswords()
    if (active) busy.value = false
  }
}
onBeforeUnmount(() => {
  active = false
  clearPasswords()
})
</script>
<template>
  <CompactDrawer
    :show="true"
    :width="480"
    :busy="busy"
    :title="t('identity.changePassword')"
    @close="close"
  >
    <p class="identity-subtitle">
      {{ auth.user?.displayName || auth.user?.loginName }} · {{ auth.user?.loginName }}
    </p>
    <ErrorNotice :error="error" />
    <NForm
      ref="form"
      :model="password"
      :rules="rules"
      label-placement="top"
      size="small"
      @submit.prevent="save"
    >
      <NFormItem
        v-for="key in ['currentPassword', 'newPassword', 'confirmation'] as const"
        :key="key"
        :path="key"
        :label="t('identity.' + key)"
        required
      >
        <NInput
          v-model:value="password[key]"
          type="password"
          show-password-on="click"
          :disabled="busy"
          :input-props="{
            'aria-label': t('identity.' + key),
            autocomplete: key === 'currentPassword' ? 'current-password' : 'new-password',
          }"
        />
      </NFormItem>
      <p class="muted">{{ t('passwordHint') }}</p>
      <p class="identity-password-impact">{{ t('identity.passwordImpact') }}</p>
    </NForm>
    <template #footer
      ><div class="identity-footer">
        <NButton :disabled="busy" @click="close">{{ t('cancel') }}</NButton
        ><NButton type="primary" :loading="busy" :disabled="busy" @click="save">{{
          t('identity.savePassword')
        }}</NButton>
      </div></template
    >
  </CompactDrawer>
</template>
