// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
import { nextTick, ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import type { FormInst, FormItemRule } from 'naive-ui'

export function useFormValidation() {
  const form = ref<(FormInst & { $el: HTMLElement }) | null>(null)
  const { t, locale } = useI18n()
  let attempted = false
  function required(label: string, trim = true): FormItemRule {
    return {
      required: true,
      trigger: ['input', 'blur', 'change'],
      validator: (_rule, value: unknown) =>
        value == null || (typeof value === 'string' && !(trim ? value.trim() : value))
          ? new Error(t('requiredField', { field: label }))
          : true,
    }
  }
  async function validate(focus = true) {
    if (!form.value) return false
    attempted = true
    try {
      await form.value.validate()
      return true
    } catch {
      if (focus) {
        await nextTick()
        // Feedback text can still be leaving during its transition; use the current input state.
        const input = form.value?.$el.querySelector<HTMLElement>(
          '.n-input--error-status input:not(:disabled), .n-base-selection--error-status [tabindex="0"]',
        )
        input?.scrollIntoView({ block: 'center' })
        input?.focus({ preventScroll: true })
      }
      return false
    }
  }
  function resetValidation() {
    attempted = false
    form.value?.restoreValidation()
  }
  watch(
    locale,
    () => {
      if (attempted) void validate(false)
    },
    { flush: 'post' },
  )
  return { form, required, validate, resetValidation }
}
