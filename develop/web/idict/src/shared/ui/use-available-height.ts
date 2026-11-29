// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
import { ref, onMounted, onBeforeUnmount, type Ref } from 'vue'
export function useAvailableHeight(target: Ref<HTMLElement | null>, bottomSpace = 24) {
  const height = ref(240)
  let observer: ResizeObserver | undefined
  let frame = 0
  const measure = () => {
    cancelAnimationFrame(frame)
    frame = requestAnimationFrame(() => {
      const el = target.value
      if (!el) return
      const top = el.getBoundingClientRect().top + window.scrollY
      height.value = Math.max(240, window.innerHeight - top - bottomSpace)
      el.style.setProperty(
        '--available-height',
        `${Math.max(240, window.innerHeight - top - bottomSpace)}px`,
      )
    })
  }
  onMounted(() => {
    observer = new ResizeObserver(measure)
    if (target.value?.parentElement) observer.observe(target.value.parentElement)
    window.addEventListener('resize', measure)
    measure()
  })
  onBeforeUnmount(() => {
    observer?.disconnect()
    window.removeEventListener('resize', measure)
    cancelAnimationFrame(frame)
  })
  return height
}
