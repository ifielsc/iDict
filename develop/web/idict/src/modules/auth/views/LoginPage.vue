<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import { computed, ref, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { internalDestination } from '../../../shared/browser/login-location'
import { useI18n } from 'vue-i18n'
import { NButton, NConfigProvider, NForm, NFormItem, NInput } from 'naive-ui'
import type { GlobalThemeOverrides } from 'naive-ui'
import { useAuth } from '../public/session'
import { usePreferences } from '../../../shared/preferences/store'
import PreferencesControl from '../../../shared/ui/PreferencesControl.vue'
import ErrorNotice from '../../../shared/ui/ErrorNotice.vue'
import BrandMark from '../../../shared/ui/BrandMark.vue'
import './login.css'
const { t } = useI18n()
const auth = useAuth(),
  prefs = usePreferences(),
  router = useRouter(),
  route = useRoute()
const name = ref(''),
  password = ref(''),
  busy = ref(false),
  error = ref<unknown>(null)
// Keep the selected login treatment local to this page.
const loginTheme = computed<GlobalThemeOverrides>(() => {
  const dark = prefs.dark
  const primary = dark ? '#6544E8' : '#3064DA'
  const hover = dark ? '#7453EE' : '#2857C7'
  return {
    Input: {
      heightMedium: '38px',
      fontSizeMedium: '13px',
      color: dark ? '#1B2C45' : '#FFFFFF',
      colorFocus: dark ? '#1B2C45' : '#FFFFFF',
      placeholderColor: dark ? '#A4B3C8' : '#65748C',
      border: `1px solid ${dark ? '#62748D' : '#C0CCDE'}`,
      borderHover: `1px solid ${dark ? '#A08FE8' : '#839ED0'}`,
      borderFocus: `1px solid ${dark ? '#A08FE8' : '#7360C9'}`,
      boxShadowFocus: '0 0 0 3px #7962D11C',
    },
    Form: { labelPaddingVertical: '0 0 6px' },
    Button: {
      heightMedium: '40px',
      fontSizeMedium: '13px',
      fontWeight: '500',
      colorPrimary: primary,
      colorHoverPrimary: hover,
      colorPressedPrimary: hover,
      colorFocusPrimary: primary,
      colorDisabledPrimary: primary,
      borderPrimary: `1px solid ${dark ? '#8974F0' : primary}`,
      borderHoverPrimary: `1px solid ${hover}`,
      borderPressedPrimary: `1px solid ${hover}`,
      borderFocusPrimary: `1px solid ${dark ? '#8974F0' : primary}`,
      borderDisabledPrimary: `1px solid ${dark ? '#8974F0' : primary}`,
      textColorPrimary: '#FFFFFF',
      textColorHoverPrimary: '#FFFFFF',
      textColorPressedPrimary: '#FFFFFF',
      textColorFocusPrimary: '#FFFFFF',
      textColorDisabledPrimary: '#FFFFFF',
    },
  }
})
onMounted(async () => {
  try {
    await auth.initialize()
  } catch (e) {
    error.value = e
  }
})
async function submit() {
  if (busy.value || !name.value || !password.value) return
  busy.value = true
  error.value = null
  try {
    if (!auth.ready) await auth.initialize()
    await auth.login(name.value, password.value)
    if (auth.user) prefs.setLocale(auth.user.locale)
    await router.replace(
      internalDestination(route.query.redirect) || (auth.user?.systemAdmin ? '/admin' : '/portal'),
    )
  } catch (e) {
    error.value = e
  } finally {
    password.value = ''
    busy.value = false
  }
}
</script>
<template>
  <NConfigProvider :theme-overrides="loginTheme" abstract>
    <main class="login-page">
      <header class="login-header">
        <RouterLink class="login-brand" to="/" aria-label="iDict"><BrandMark /></RouterLink>
        <PreferencesControl />
      </header>
      <div class="login-content">
        <section class="login-card" aria-labelledby="login-title">
          <header class="login-card-heading">
            <h1 id="login-title">{{ t('signIn') }}</h1>
            <p>{{ t('loginHint') }}</p>
          </header>
          <ErrorNotice :error="error" />
          <NForm class="login-form" :show-feedback="false" @submit.prevent="submit"
            ><NFormItem :label="t('loginName')" label-for="login-name"
              ><NInput
                v-model:value="name"
                name="username"
                :placeholder="t('loginNamePlaceholder')"
                :input-props="{
                  id: 'login-name',
                  autocomplete: 'username',
                  'aria-label': t('loginName'),
                }"
                :maxlength="64"
                :disabled="busy"
              >
                <template #prefix
                  ><svg class="login-field-icon" viewBox="0 0 24 24" aria-hidden="true">
                    <circle cx="12" cy="8" r="3.5" />
                    <path d="M5 21v-2a7 7 0 0 1 14 0v2" /></svg
                ></template> </NInput></NFormItem
            ><NFormItem :label="t('password')" label-for="login-password"
              ><NInput
                v-model:value="password"
                name="password"
                type="password"
                show-password-on="click"
                :placeholder="t('loginPasswordPlaceholder')"
                :input-props="{
                  id: 'login-password',
                  autocomplete: 'current-password',
                  'aria-label': t('password'),
                }"
                :disabled="busy"
              >
                <template #prefix
                  ><svg class="login-field-icon" viewBox="0 0 24 24" aria-hidden="true">
                    <rect x="5" y="10" width="14" height="11" rx="2" />
                    <path d="M8 10V6a4 4 0 0 1 8 0v4m-4 5v2" /></svg
                ></template> </NInput></NFormItem
            ><NButton
              type="primary"
              attr-type="submit"
              block
              :loading="busy"
              :disabled="!name || !password"
              >{{ t('signIn') }}</NButton
            ></NForm
          >
          <p class="login-footnote">{{ t('accountHelp') }}</p>
        </section>
      </div>
    </main>
  </NConfigProvider>
</template>
