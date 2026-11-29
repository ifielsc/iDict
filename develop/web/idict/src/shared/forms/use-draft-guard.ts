// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
import { onBeforeUnmount } from 'vue'
import { onBeforeRouteLeave, onBeforeRouteUpdate } from 'vue-router'
import { useDialog, type DialogReactive } from 'naive-ui'
import { useI18n } from 'vue-i18n'
export function useDraftGuard(dirty: () => boolean) {
  const dialog = useDialog()
  const { t } = useI18n()
  let pending: Promise<boolean> | undefined
  let active: DialogReactive | undefined
  let settle: ((value: boolean) => void) | undefined
  function confirmLeave(): Promise<boolean> {
    if (pending) return pending
    if (!dirty()) return Promise.resolve(true)
    pending = new Promise((resolve) => {
      let settled = false
      const finish = (value: boolean) => {
        if (!settled) {
          settled = true
          pending = undefined
          settle = undefined
          active?.destroy()
          active = undefined
          resolve(value)
        }
      }
      settle = finish
      active = dialog.warning({
        title: t('unsaved'),
        content: t('discardHint'),
        positiveText: t('discard'),
        negativeText: t('continueEditing'),
        onPositiveClick: () => finish(true),
        onNegativeClick: () => finish(false),
        onClose: () => finish(false),
        onMaskClick: () => finish(false),
        onEsc: () => finish(false),
      })
    })
    return pending
  }
  onBeforeRouteLeave(confirmLeave)
  onBeforeRouteUpdate(confirmLeave)
  const unload = (event: BeforeUnloadEvent) => {
    if (dirty()) {
      event.preventDefault()
      event.returnValue = ''
    }
  }
  window.addEventListener('beforeunload', unload)
  onBeforeUnmount(() => {
    settle?.(false)
    window.removeEventListener('beforeunload', unload)
  })
  return confirmLeave
}
