// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
import { defineStore } from 'pinia'
import { ref } from 'vue'
export type Locale = 'zh-CN' | 'en'
export const usePreferences = defineStore('preferences', () => {
  const locale = ref<Locale>(localStorage.getItem('idict.locale') === 'en' ? 'en' : 'zh-CN')
  const dark = ref(localStorage.getItem('idict.theme') === 'dark')
  function setLocale(value: Locale) {
    locale.value = value
    localStorage.setItem('idict.locale', value)
  }
  function toggleTheme() {
    dark.value = !dark.value
    localStorage.setItem('idict.theme', dark.value ? 'dark' : 'light')
  }
  return { locale, dark, setLocale, toggleTheme }
})
