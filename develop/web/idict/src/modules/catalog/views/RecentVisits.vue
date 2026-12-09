<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { api, ApiError } from '../../../shared/api/http'
import {
  clearRecentObjects,
  readRecentObjects,
  rememberObject,
  writeRecentObjects,
  type RecentObject,
} from '../../../shared/browser/recent-objects'
import { useAuth } from '../../auth/public/session'
import type { CatalogSource, ObjectDetail, ObjectSummary } from '../model/contracts'
import type { PortalObject } from '../model/portal'
import { portalObjectPath } from '../model/portal-navigation'

const props = defineProps<{
  current?: ObjectDetail
  sources: CatalogSource[]
  objectKey: string | null
  sourceId: string
  unavailable: boolean
}>()
const emit = defineEmits<{ select: [entry: PortalObject] }>()
const { t, locale } = useI18n(),
  auth = useAuth()
const items = ref<RecentObject[]>([]),
  records = ref<ObjectSummary[]>([])
let generation = 0
const key = (v: RecentObject) => v.sourceId + ':' + v.resourceKey
const isCurrent = (v: RecentObject) =>
  v.sourceId === props.sourceId && v.resourceKey === props.objectKey
const visible = computed(() =>
  items.value.flatMap((item) => {
    const summary = records.value.find((v) => key(v) === key(item))
    return summary ? [summary] : []
  }),
)
const sourceName = (v: ObjectSummary) => props.sources.find((s) => s.id === v.sourceId)?.name || ''
const title = (v: ObjectSummary) =>
  [sourceName(v), v.schema, v.objectName, v.effectiveComment].filter(Boolean).join(' · ')
watch(
  () => auth.user?.id,
  async (account, previous) => {
    const started = ++generation
    if (previous && previous !== account) clearRecentObjects(previous)
    items.value = account ? readRecentObjects(account) : []
    records.value = []
    if (!account) return
    const restored = await Promise.all(
      items.value.map(async (item) => {
        try {
          return {
            item,
            summary: (await api<ObjectDetail>(portalObjectPath(item.sourceId, item.resourceKey)))
              .summary,
          }
        } catch (e) {
          return { item, remove: e instanceof ApiError && [403, 404].includes(e.status) }
        }
      }),
    )
    if (started !== generation || auth.user?.id !== account) return
    for (const result of restored) {
      if (result.summary && !records.value.some((v) => key(v) === key(result.summary!)))
        records.value.push(result.summary)
      if (result.remove) items.value = items.value.filter((v) => key(v) !== key(result.item))
    }
    writeRecentObjects(account, items.value)
  },
  { immediate: true },
)
watch(
  () => props.current,
  (detail) => {
    if (!detail || !auth.user || !isCurrent(detail.summary)) return
    const summary = detail.summary
    items.value = rememberObject(items.value, summary)
    records.value = [summary, ...records.value.filter((v) => key(v) !== key(summary))].filter((v) =>
      items.value.some((i) => key(i) === key(v)),
    )
    writeRecentObjects(auth.user.id, items.value)
  },
  { immediate: true },
)
function choose(summary: ObjectSummary) {
  if (isCurrent(summary)) return
  emit('select', {
    summary,
    sourceName: sourceName(summary),
    categoryId: null,
    categoryPath: [],
    description: '',
  })
}
watch(
  () => [props.unavailable, props.sourceId, props.objectKey],
  () => {
    if (!props.unavailable || !auth.user) return
    items.value = items.value.filter((v) => !isCurrent(v))
    records.value = records.value.filter((v) => !isCurrent(v))
    writeRecentObjects(auth.user.id, items.value)
  },
)
function revoke() {
  generation++
  items.value = []
  records.value = []
  clearRecentObjects(auth.user?.id)
}
window.addEventListener('idict:permissions-changed', revoke)
onBeforeUnmount(() => {
  generation++
  window.removeEventListener('idict:permissions-changed', revoke)
})
</script>
<template>
  <nav v-if="visible.length" class="portal-recent" :aria-label="t('portal.recent')">
    <span class="portal-recent-label"
      >{{ t('portal.recent') }}{{ locale === 'zh-CN' ? '：' : ':' }}</span
    >
    <div class="portal-recent-items">
      <button
        v-for="item in visible"
        :key="key(item)"
        type="button"
        :title="title(item)"
        :aria-current="isCurrent(item) ? 'page' : undefined"
        @click="choose(item)"
      >
        {{ item.effectiveComment || item.objectName }}
      </button>
    </div>
  </nav>
</template>
