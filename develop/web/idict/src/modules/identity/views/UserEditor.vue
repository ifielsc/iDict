<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import { computed, onBeforeUnmount, reactive, ref, watch } from 'vue'
import {
  NButton,
  NTab,
  NTabs,
  NForm,
  NFormItem,
  NInput,
  NSelect,
  type FormRules,
  type SelectOption,
} from 'naive-ui'
import { useI18n } from 'vue-i18n'
import { tabProps } from '../../../shared/ui/tabs'
import { api } from '../../../shared/api/http'
import { useAuth } from '../../auth/public/session'
import { useDraftGuard } from '../../../shared/forms/use-draft-guard'
import { useFormValidation } from '../../../shared/forms/use-form-validation'
import { validEmail, validPassword } from '../../../shared/forms/account'
import CompactDrawer from '../../../shared/ui/CompactDrawer.vue'
import UserProfileFields from '../../../shared/ui/UserProfileFields.vue'
import FormSwitch from '../../../shared/ui/FormSwitch.vue'
import ErrorNotice from '../../../shared/ui/ErrorNotice.vue'
import type { IdentityRow } from '../model/contracts'

const props = defineProps<{ row: IdentityRow | null; readOnly: boolean; options: SelectOption[] }>()
const emit = defineEmits<{ close: []; saved: [password: boolean] }>()
const { t } = useI18n(),
  auth = useAuth()
const row = ref(props.row)
const readOnly = ref(props.readOnly),
  section = ref<'profile' | 'password'>('profile')
const busy = ref(false),
  error = ref<unknown>(null)
const profile = ref({
  displayName: row.value?.displayName || '',
  department: row.value?.department || '',
  phone: row.value?.phone || '',
  email: row.value?.email || '',
  remark: row.value?.remark || '',
})
const draft = reactive({
  loginName: row.value?.loginName || '',
  enabled: row.value?.enabled ?? true,
  roleIds: [...(row.value?.roleIds || ['2'])],
  password: '',
  confirmation: '',
})
const model = computed(() => ({ ...draft, ...profile.value }))
const fingerprint = () =>
  JSON.stringify({ ...draft, password: '', confirmation: '', ...profile.value })
let baseline = fingerprint()
const dirty = () =>
  !!auth.user &&
  !readOnly.value &&
  (fingerprint() !== baseline || !!draft.password || !!draft.confirmation)
const confirmLeave = useDraftGuard(dirty)
const { form, required, validate, resetValidation } = useFormValidation()
const rules = computed<FormRules>(() => ({
  loginName: [
    required(t('loginName')),
    {
      pattern: /^[a-zA-Z0-9][a-zA-Z0-9_.-]{2,63}$/,
      trigger: ['blur', 'input'],
      message: t('loginNameRule'),
    },
  ],
  email: {
    trigger: ['blur', 'input'],
    validator: (_rule, value: string) => validEmail(value) || new Error(t('identity.emailInvalid')),
  },
  password: [
    required(t('identity.newPassword'), false),
    {
      trigger: ['blur', 'input'],
      validator: (_rule, value: string) =>
        !value || validPassword(value) || new Error(t('passwordHint')),
    },
  ],
  confirmation: [
    required(t('identity.confirmation'), false),
    {
      trigger: ['blur', 'input'],
      validator: (_rule, value: string) =>
        value === draft.password || new Error(t('identity.mismatch')),
    },
  ],
}))
const roles = computed(() =>
  draft.roleIds.map((id) => props.options.find((o) => o.value === id)?.label || id).join(', '),
)
async function close() {
  if (busy.value || !(await confirmLeave())) return
  draft.password = draft.confirmation = ''
  emit('close')
}
async function switchSection(next: 'profile' | 'password') {
  if (busy.value || next === section.value || !(await confirmLeave())) return
  Object.assign(profile.value, {
    displayName: row.value?.displayName || '',
    department: row.value?.department || '',
    phone: row.value?.phone || '',
    email: row.value?.email || '',
    remark: row.value?.remark || '',
  })
  Object.assign(draft, {
    loginName: row.value?.loginName || '',
    enabled: row.value?.enabled ?? true,
    roleIds: [...(row.value?.roleIds || ['2'])],
    password: '',
    confirmation: '',
  })
  baseline = fingerprint()
  section.value = next
  error.value = null
  resetValidation()
}
async function ownPassword() {
  if (!(await confirmLeave())) return
  emit('close')
  window.dispatchEvent(new CustomEvent('idict:account-open', { detail: 'password' }))
}
async function save() {
  if (busy.value || !(await validate())) return
  busy.value = true
  error.value = null
  const passwordOnly = !!row.value && section.value === 'password'
  try {
    if (passwordOnly) {
      await api('/admin/users/' + row.value!.id + '/password', 'POST', {
        newPassword: draft.password,
        confirmation: draft.confirmation,
        revision: row.value!.revision,
      })
    } else {
      await api(
        '/admin/users' + (row.value ? '/' + row.value.id : ''),
        row.value ? 'PUT' : 'POST',
        {
          loginName: draft.loginName,
          password: row.value ? null : draft.password,
          ...profile.value,
          enabled: draft.enabled,
          roleIds: draft.roleIds,
          revision: row.value?.revision,
        },
      )
    }
    baseline = fingerprint()
    draft.password = draft.confirmation = ''
    emit('saved', passwordOnly)
  } catch (e) {
    error.value = e
  } finally {
    draft.password = draft.confirmation = ''
    busy.value = false
  }
}
watch(
  () => auth.user?.id,
  (value) => {
    if (!value) {
      draft.password = draft.confirmation = ''
      emit('close')
    }
  },
)
onBeforeUnmount(() => {
  draft.password = draft.confirmation = ''
})
</script>
<template>
  <CompactDrawer
    :show="true"
    :busy="busy"
    :compact-top="!row"
    :title="t(readOnly ? 'ui.details' : row ? 'visual.editUser' : 'createUser')"
    @close="close"
  >
    <p v-if="row" class="identity-subtitle">
      {{ row.displayName || row.loginName }} · {{ row.loginName }}
    </p>
    <dl v-if="readOnly && row" class="detail-list">
      <dt>{{ t('loginName') }}</dt>
      <dd>{{ row.loginName }}</dd>
      <template
        v-for="key in ['displayName', 'department', 'phone', 'email', 'remark'] as const"
        :key="key"
      >
        <dt>{{ t('identity.' + key) }}</dt>
        <dd class="identity-note">{{ row[key] || '—' }}</dd>
      </template>
      <dt>{{ t('identity.role') }}</dt>
      <dd>{{ roles || '—' }}</dd>
      <dt>{{ t('status') }}</dt>
      <dd>{{ t(row.enabled ? 'enabled' : 'disabled') }}</dd>
      <dt>{{ t('ui.createdAt') }}</dt>
      <dd>{{ row.createdAt }}</dd>
      <dt>{{ t('updatedAt') }}</dt>
      <dd>{{ row.updatedAt }}</dd>
    </dl>
    <template v-else>
      <NTabs
        v-if="row"
        :value="section"
        type="line"
        size="small"
        class="identity-tabs"
        @update:value="switchSection"
      >
        <NTab name="profile" :disabled="busy" v-bind="tabProps(section === 'profile')">{{
          t('identity.profileTab')
        }}</NTab>
        <NTab name="password" :disabled="busy" v-bind="tabProps(section === 'password')">{{
          t('identity.setPassword')
        }}</NTab>
      </NTabs>
      <ErrorNotice :error="error" />
      <template v-if="section === 'password' && row?.id === auth.user?.id">
        <p>{{ t('identity.selfPassword') }}</p>
        <NButton type="primary" @click="ownPassword">{{ t('identity.openSelfPassword') }}</NButton>
      </template>
      <NForm
        v-else
        ref="form"
        :model="model"
        :rules="rules"
        label-placement="top"
        class="user-editor-form"
        size="small"
        @submit.prevent="save"
      >
        <template v-if="section === 'profile'">
          <h3 class="form-section-title">{{ t('identity.basic') }}</h3>
          <div class="identity-form-grid">
            <NFormItem path="loginName" :label="t('loginName')" required
              ><NInput
                v-model:value="draft.loginName"
                :maxlength="64"
                :disabled="!!row || busy"
                :input-props="{ 'aria-label': t('loginName'), autocomplete: 'off' }"
            /></NFormItem>
            <UserProfileFields v-model="profile" :disabled="busy" />
          </div>
          <p class="muted identity-hint">{{ t('identity.fallback') }}</p>
          <h3 class="form-section-title">{{ t('identity.account') }}</h3>
          <div class="identity-account-fields">
            <NFormItem :label="t('identity.role')" :show-feedback="false"
              ><NSelect
                v-model:value="draft.roleIds"
                multiple
                :options="options"
                :disabled="busy"
                :aria-label="t('identity.role')"
            /></NFormItem>
            <p v-if="!draft.roleIds.length" class="muted">{{ t('identity.emptyRoles') }}</p>
            <FormSwitch
              v-model:value="draft.enabled"
              :label="t('identity.enabledAccount')"
              :disabled="busy"
            />
          </div>
        </template>
        <template v-if="!row || section === 'password'">
          <h3 v-if="!row" class="form-section-title">{{ t('identity.initialPassword') }}</h3>
          <NFormItem
            path="password"
            :label="t(row ? 'identity.newPassword' : 'identity.initialPassword')"
            required
            ><NInput
              v-model:value="draft.password"
              type="password"
              show-password-on="click"
              :disabled="busy"
              :input-props="{
                autocomplete: 'new-password',
                'aria-label': t(row ? 'identity.newPassword' : 'identity.initialPassword'),
              }"
          /></NFormItem>
          <NFormItem path="confirmation" :label="t('identity.confirmation')" required
            ><NInput
              v-model:value="draft.confirmation"
              type="password"
              show-password-on="click"
              :disabled="busy"
              :input-props="{
                autocomplete: 'new-password',
                'aria-label': t('identity.confirmation'),
              }"
          /></NFormItem>
          <p class="muted">{{ t('passwordHint') }}</p>
          <p v-if="row" class="identity-password-impact">{{ t('identity.passwordImpact') }}</p>
        </template>
      </NForm>
    </template>
    <template #footer>
      <div class="identity-footer">
        <NButton :disabled="busy" @click="close">{{
          t(readOnly ? 'identity.close' : 'cancel')
        }}</NButton>
        <NButton v-if="readOnly" type="primary" @click="readOnly = false">{{ t('edit') }}</NButton>
        <NButton
          v-else-if="!(section === 'password' && row?.id === auth.user?.id)"
          type="primary"
          :loading="busy"
          @click="save"
          >{{ t(section === 'password' ? 'identity.savePassword' : 'save') }}</NButton
        >
      </div>
    </template>
  </CompactDrawer>
</template>
<style scoped>
.user-editor-form > .form-section-title:first-child {
  margin-top: 0;
}
</style>
