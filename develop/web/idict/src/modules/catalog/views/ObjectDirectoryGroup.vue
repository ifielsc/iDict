<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import { computed } from 'vue'
import { useI18n } from 'vue-i18n'
import { useInfiniteQuery } from '@tanstack/vue-query'
import { NButton, NEmpty, NSpin } from 'naive-ui'
import { api, type Page } from '../../../shared/api/http'
import { useAuth } from '../../auth/public/session'
import AppIcon from '../../../shared/ui/AppIcon.vue'
import ErrorNotice from '../../../shared/ui/ErrorNotice.vue'
import type { ObjectSummary } from '../model/contracts'
import { directoryParams, type DirectoryFilter, type ObjectKindCount } from '../model/directory'

const props = defineProps<
  DirectoryFilter & {
    group: ObjectKindCount
    expanded: boolean
    active: boolean
    selectedId: string | null
    selectedKind: string | null
  }
>()
const emit = defineEmits<{
  toggle: []
  chooseKind: [kind: string]
  choose: [object: ObjectSummary]
}>()
const { t } = useI18n()
const auth = useAuth()
const pageSize = 30
const objects = useInfiniteQuery({
  queryKey: computed(() => [
    'catalog',
    'directory',
    props.sourceId,
    props.group.objectType,
    props.keywords,
    props.categoryId,
    props.group.objectCount,
    auth.user?.policyVersion,
  ]),
  initialPageParam: 1,
  queryFn: ({ pageParam }) => {
    const params = directoryParams(props)
    params.set('kind', props.group.objectType)
    params.set('pageNo', String(pageParam))
    params.set('pageSize', String(pageSize))
    return api<Page<ObjectSummary>>('/catalog/search?' + params)
  },
  getNextPageParam: (last) => (last.pageNo * pageSize < last.total ? last.pageNo + 1 : undefined),
  enabled: computed(() => props.active && props.expanded),
})
const items = computed(() => {
  const seen = new Set<string>()
  return (objects.data.value?.pages.flatMap((page) => page.list) || []).filter((item) => {
    if (seen.has(item.id)) return false
    seen.add(item.id)
    return true
  })
})
function title(object: ObjectSummary) {
  return [object.objectName, object.routineSignature, object.effectiveComment]
    .filter(Boolean)
    .join(' · ')
}
function more() {
  if (objects.isFetching.value) return
  if (objects.data.value) void objects.fetchNextPage()
  else void objects.refetch()
}
</script>
<template>
  <section class="directory-group" :aria-label="t('objectType.' + group.objectType)">
    <div
      class="directory-group-heading"
      :class="{ selected: selectedKind === group.objectType && !selectedId }"
    >
      <button
        type="button"
        class="directory-toggle"
        :aria-expanded="expanded"
        :aria-label="
          t(expanded ? 'ui.collapseKind' : 'ui.expandKind', {
            kind: t('objectType.' + group.objectType),
          })
        "
        @click="emit('toggle')"
      >
        <AppIcon name="chevron" />
      </button>
      <button type="button" class="directory-kind" @click="emit('chooseKind', group.objectType)">
        <span>{{ t('objectType.' + group.objectType) }}</span
        ><span class="directory-count">{{ group.objectCount }}</span>
      </button>
    </div>
    <div v-show="expanded" class="directory-children">
      <ErrorNotice :error="objects.error.value" />
      <NSpin :show="objects.isPending.value && objects.isFetching.value">
        <nav :aria-label="t('objectType.' + group.objectType)">
          <button
            v-for="object in items"
            :key="object.id"
            type="button"
            class="directory-object"
            :class="{ selected: selectedId === object.id }"
            :aria-current="selectedId === object.id ? 'true' : undefined"
            :title="title(object)"
            :aria-label="title(object)"
            @click="emit('choose', object)"
          >
            <AppIcon name="table" />
            <span class="directory-object-text">
              <span class="physical-name">{{ object.objectName }}</span>
              <small v-if="object.effectiveComment">{{ object.effectiveComment }}</small>
            </span>
          </button>
        </nav>
        <NEmpty
          v-if="!objects.isPending.value && !objects.error.value && !items.length"
          :description="t('ui.noObjects')"
          size="small"
        />
      </NSpin>
      <NButton
        v-if="objects.hasNextPage.value || objects.error.value"
        size="small"
        text
        type="primary"
        class="directory-more"
        :loading="objects.isFetching.value"
        :disabled="objects.isFetching.value"
        @click="more"
      >
        {{ t(objects.error.value ? 'portal.retry' : 'portal.more') }}
      </NButton>
    </div>
  </section>
</template>

<style scoped>
.directory-more {
  margin: 8px 0 8px 28px;
}
</style>
