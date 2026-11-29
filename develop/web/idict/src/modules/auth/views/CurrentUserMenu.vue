<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import { computed, h, ref } from 'vue'
import { NDropdown } from 'naive-ui'
import { useI18n } from 'vue-i18n'
import { useAuth } from '../public/session'
import AppIcon from '../../../shared/ui/AppIcon.vue'
defineOptions({ inheritAttrs: false })
defineProps<{ busy?: boolean }>()
const emit = defineEmits<{ select: [value: 'password' | 'logout'] }>()
const auth = useAuth(),
  { t } = useI18n()
const expanded = ref(false)
const label = computed(() => auth.user?.displayName || auth.user?.loginName || '')
const options = computed(() => [
  { key: 'password', label: t('identity.changePassword'), icon: () => h(AppIcon, { name: 'key' }) },
  { key: 'logout', label: t('signOut'), icon: () => h(AppIcon, { name: 'logout' }) },
])
function select(value: 'password' | 'logout') {
  expanded.value = false
  emit('select', value)
}
function openWithKeyboard(event: KeyboardEvent) {
  if (!expanded.value && ['ArrowDown', 'Enter', ' '].includes(event.key)) {
    event.preventDefault()
    event.stopPropagation()
    expanded.value = true
  }
}
</script>
<template>
  <NDropdown
    v-model:show="expanded"
    trigger="hover"
    :z-index="3000"
    placement="bottom-end"
    :disabled="busy"
    :options="options"
    :menu-props="() => ({ role: 'menu' })"
    :node-props="() => ({ role: 'menuitem' })"
    @select="select"
  >
    <button
      v-bind="$attrs"
      type="button"
      class="account-menu-button"
      :disabled="busy"
      :aria-label="t('identity.userMenu')"
      aria-haspopup="menu"
      :aria-expanded="expanded"
      :title="label"
      @click="expanded = true"
      @keydown="openWithKeyboard"
    >
      <span class="account-menu-name">{{ label }}</span
      ><AppIcon name="chevron" class="account-menu-chevron" />
    </button>
  </NDropdown>
</template>
