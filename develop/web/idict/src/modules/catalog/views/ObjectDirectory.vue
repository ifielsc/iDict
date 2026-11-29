<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import { ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { NEmpty, NSpin } from 'naive-ui'
import type { ObjectSummary } from '../model/contracts'
import type { DirectoryFilter, ObjectKindCount } from '../model/directory'
import ObjectDirectoryGroup from './ObjectDirectoryGroup.vue'

const props = defineProps<
  DirectoryFilter & {
    groups: ObjectKindCount[]
    active: boolean
    loading: boolean
    selectedId: string | null
    selectedKind: string | null
  }
>()
const emit = defineEmits<{ choose: [object: ObjectSummary]; chooseKind: [kind: string | null] }>()
const { t } = useI18n()
const expanded = ref<string[]>([])
let initialized = false
watch(
  () => props.groups,
  (groups) => {
    if (!initialized && groups.length) {
      expanded.value = [groups[0]!.objectType]
      initialized = true
    }
  },
  { immediate: true },
)
function toggle(kind: string) {
  expanded.value = expanded.value.includes(kind)
    ? expanded.value.filter((value) => value !== kind)
    : [...expanded.value, kind]
}
function chooseKind(kind: string) {
  if (!expanded.value.includes(kind)) expanded.value = [...expanded.value, kind]
  emit('chooseKind', kind)
}
</script>
<template>
  <NSpin :show="loading">
    <button
      type="button"
      class="directory-all"
      :class="{ selected: !selectedKind && !selectedId }"
      @click="emit('chooseKind', null)"
    >
      {{ t('catalog.all')
      }}<span class="directory-count">{{
        groups.reduce((sum, group) => sum + group.objectCount, 0)
      }}</span>
    </button>
    <ObjectDirectoryGroup
      v-for="group in groups"
      :key="group.objectType"
      :group="group"
      :source-id="sourceId"
      :keywords="keywords"
      :category-id="categoryId"
      :active="active"
      :expanded="expanded.includes(group.objectType)"
      :selected-id="selectedId"
      :selected-kind="selectedKind"
      @toggle="toggle(group.objectType)"
      @choose="emit('choose', $event)"
      @choose-kind="chooseKind"
    />
    <NEmpty v-if="!loading && !groups.length" size="small" :description="t('ui.noObjects')" />
  </NSpin>
</template>
