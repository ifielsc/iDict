<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import { ref, computed, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { useQuery, useQueryClient } from '@tanstack/vue-query'
import { NButton, NSelect, NSpace, NForm, NFormItem } from 'naive-ui'
import { api } from '../../../shared/api/http'
import CompactModal from '../../../shared/ui/CompactModal.vue'
import { useDraftGuard } from '../../../shared/forms/use-draft-guard'
import ErrorNotice from '../../../shared/ui/ErrorNotice.vue'
import type { ObjectDetail, Category } from '../model/contracts'
const props = defineProps<{ detail: ObjectDetail; canManage: boolean }>(),
  { t } = useI18n(),
  client = useQueryClient()
const category = ref<string | null>(props.detail.category.categoryId),
  error = ref<unknown>(null),
  editing = ref(false),
  busy = ref(false)
const categories = useQuery({
  queryKey: computed(() => ['categories', props.detail.summary.sourceId, props.canManage]),
  queryFn: () =>
    api<Category[]>(
      '/datasources/' + props.detail.summary.sourceId + '/categories?manage=' + props.canManage,
    ),
})
function categorySegments(id: string | null): string[] {
  const names: string[] = [],
    seen = new Set<string>()
  while (id && !seen.has(id)) {
    seen.add(id)
    const row = categories.data.value?.find((c) => c.id === id)
    if (!row) break
    names.unshift(row.name || '')
    id = row.parentId
  }
  return names
}
function categoryPath(id: string | null): string {
  return categorySegments(id).join(' / ') || t('knowledge.unclassified')
}
const segments = computed(() => categorySegments(props.detail.category.categoryId))
const categoryName = computed(() => categoryPath(props.detail.category.categoryId))

watch(
  () => props.detail.category.categoryId,
  (value) => {
    if (!editing.value) category.value = value
  },
)
const initial = ref(category.value)
const guard = useDraftGuard(() => editing.value && category.value !== initial.value)
defineExpose({ confirmClose: async () => !busy.value && (await guard()) })
function begin() {
  category.value = props.detail.category.categoryId
  initial.value = category.value
  error.value = null
  editing.value = true
}
async function close() {
  if (!busy.value && (await guard())) editing.value = false
}
async function save(origin: string) {
  if (busy.value) return
  busy.value = true
  try {
    await api('/catalog/objects/' + props.detail.summary.id + '/category', 'PUT', {
      categoryId: origin === 'RULE' ? null : category.value,
      origin,
      revision: props.detail.category.revision,
    })
    editing.value = false
    await Promise.all([
      client.invalidateQueries({ queryKey: ['object'] }),
      client.invalidateQueries({ queryKey: ['categories'] }),
      client.invalidateQueries({ queryKey: ['catalog'] }),
    ])
  } catch (e) {
    error.value = e
  } finally {
    busy.value = false
  }
}
</script>
<template>
  <ErrorNotice :error="error" />
  <div class="category-assignment">
    <div class="category-assignment-label">
      <span>{{ t('knowledge.category') }}</span>
      <NButton
        v-if="canManage && !editing"
        text
        type="primary"
        :aria-label="t('knowledge.assign')"
        @click="begin"
        >✎</NButton
      >
    </div>
    <strong
      class="category-path"
      :title="
        categoryName +
        ' · ' +
        t(detail.category.origin === 'MANUAL' ? 'knowledge.manual' : 'knowledge.ruleOrigin')
      "
      ><template v-if="segments.length"
        ><template v-for="(name, index) in segments" :key="index"
          ><span v-if="index" class="category-separator"> / </span
          ><span :class="index === segments.length - 1 ? 'category-leaf' : 'category-ancestor'">{{
            name
          }}</span></template
        ></template
      ><template v-else>{{ categoryName }}</template></strong
    >
  </div>
  <CompactModal
    :show="editing && canManage"
    :title="t('knowledge.assign')"
    :width="480"
    :busy="busy"
    @close="close"
  >
    <ErrorNotice :error="error" />
    <NForm label-placement="top" :disabled="busy"
      ><NFormItem :label="t('knowledge.category')">
        <NSelect
          v-model:value="category"
          clearable
          :aria-label="t('knowledge.category')"
          :placeholder="t('knowledge.unclassified')"
          :options="
            categories.data.value
              ?.filter((c) => c.id)
              .map((c) => ({ value: c.id!, label: categoryPath(c.id) })) || []
          "
        /> </NFormItem
    ></NForm>
    <template #footer
      ><NSpace
        ><NButton :disabled="busy" @click="save('RULE')">{{ t('knowledge.useRules') }}</NButton
        ><NButton :disabled="busy" @click="close">{{ t('cancel') }}</NButton
        ><NButton type="primary" :loading="busy" @click="save('MANUAL')">{{
          t('save')
        }}</NButton></NSpace
      ></template
    >
  </CompactModal>
</template>
