<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import { NButton } from 'naive-ui'
import AppIcon from './AppIcon.vue'
import { useI18n } from 'vue-i18n'
import { usePreferences } from '../preferences/store'
const prefs = usePreferences()
const { t } = useI18n()
</script>
<template>
  <div class="preference-controls">
    <NButton
      quaternary
      size="small"
      data-testid="theme"
      :aria-label="t('switchTheme')"
      :title="t('switchTheme')"
      @mousedown.prevent
      @click="prefs.toggleTheme()"
      ><AppIcon :name="prefs.dark ? 'moon' : 'sun'" /><span>{{
        prefs.dark ? t('dark') : t('light')
      }}</span></NButton
    ><NButton
      quaternary
      size="small"
      data-testid="locale"
      :aria-label="t('switchLanguage')"
      :title="t('switchLanguage')"
      @mousedown.prevent
      @click="prefs.setLocale(prefs.locale === 'en' ? 'zh-CN' : 'en')"
      ><AppIcon name="globe" /><span>{{
        prefs.locale === 'en' ? 'English' : '中文'
      }}</span></NButton
    >
  </div>
</template>
