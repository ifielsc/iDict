<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import { computed } from 'vue'
import {
  NConfigProvider,
  NDialogProvider,
  NMessageProvider,
  NGlobalStyle,
  darkTheme,
  zhCN,
  enUS,
  dateZhCN,
  dateEnUS,
} from 'naive-ui'
import { themeOverrides } from '../shared/ui/theme'
import { usePreferences } from '../shared/preferences/store'
const prefs = usePreferences()
const overrides = computed(() => themeOverrides(prefs.dark))
</script>
<template>
  <NConfigProvider
    :theme="prefs.dark ? darkTheme : null"
    :locale="prefs.locale === 'en' ? enUS : zhCN"
    :date-locale="prefs.locale === 'en' ? dateEnUS : dateZhCN"
    :theme-overrides="overrides"
    ><NGlobalStyle /><NDialogProvider
      ><NMessageProvider><RouterView /></NMessageProvider></NDialogProvider
  ></NConfigProvider>
</template>
