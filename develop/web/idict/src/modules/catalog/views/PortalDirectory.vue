<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import { computed, h, ref, watch, onBeforeUnmount } from 'vue'
import { useI18n } from 'vue-i18n'
import { NButton, NEmpty, NSpin, NTree, type TreeOption } from 'naive-ui'
import { api, type Page } from '../../../shared/api/http'
import AppIcon from '../../../shared/ui/AppIcon.vue'
import ErrorNotice from '../../../shared/ui/ErrorNotice.vue'
import type { Category } from '../model/contracts'
import { categoryAncestors, categoryTotal, portalParams, type PortalObject } from '../model/portal'

const props = defineProps<{
  sourceId: string
  categories: Category[]
  selectedId: string | null
  categoryId: string | null
  selectedCategory: string | null
  selectedObject?: PortalObject
}>()
const emit = defineEmits<{ choose: [PortalObject]; category: [string | null] }>()
const { t } = useI18n()
interface Branch {
  rows: PortalObject[]
  total: number
  page: number
}
interface Node extends TreeOption {
  kind: 'category' | 'object' | 'more'
  branch?: string
  object?: PortalObject
}
const cache = ref<Record<string, Branch>>({}),
  expanded = ref<string[]>([])
const loading = ref(new Set<string>()),
  error = ref<unknown>(null)
let generation = 0
const classified = computed(() => props.categories.some((c) => c.id && c.objectCount > 0))
const roots = computed(() => props.categories.filter((c) => c.id && !c.parentId))
const pending = new Map<string, Promise<void>>()
function loadBranch(id: string, more = false): Promise<void> {
  const active = pending.get(id)
  if (active) return active
  if (!props.sourceId || (cache.value[id] && !more)) return Promise.resolve()
  const version = generation,
    source = props.sourceId
  const page = more ? (cache.value[id]?.page || 0) + 1 : 1
  const request = (async () => {
    loading.value.add(id)
    error.value = null
    try {
      const data = await api<Page<PortalObject>>(
        '/catalog/portal/search?' +
          portalParams({
            sourceId: source,
            categoryId: id === 'all' ? null : id,
            page,
            pageSize: 30,
          }),
      )
      if (version !== generation) return
      cache.value[id] = {
        rows: more ? [...(cache.value[id]?.rows || []), ...data.list] : data.list,
        total: data.total,
        page,
      }
    } catch (e) {
      if (version === generation) {
        error.value = e
        // Keep a failed expanded branch stable until the explicit retry action.
        if (!cache.value[id]) cache.value[id] = { rows: [], total: 0, page: 0 }
      }
    } finally {
      if (version === generation) {
        loading.value.delete(id)
        pending.delete(id)
      }
    }
  })()
  // NTree and automatic ancestor expansion must await the same in-flight load.
  pending.set(id, request)
  return request
}
function objects(id: string): Node[] {
  const branch = cache.value[id]
  if (!branch) return []
  const rows = [...branch.rows]
  const selected = props.selectedObject
  // A search result can be beyond the loaded directory page. Keep it reachable
  // without downloading every preceding page or changing pagination counts.
  if (
    selected &&
    selected.summary.sourceId === props.sourceId &&
    (id === 'all' || (selected.categoryId || 'other') === id) &&
    !rows.some((row) => row.summary.id === selected.summary.id)
  ) {
    rows.push(selected)
    rows.sort((a, b) => {
      const left = a.summary.objectName.toLowerCase(),
        right = b.summary.objectName.toLowerCase()
      return left < right ? -1 : left > right ? 1 : 0
    })
  }
  const result: Node[] = rows.map((object) => ({
    key: 'object:' + object.summary.id,
    label: object.summary.objectName,
    isLeaf: true,
    kind: 'object',
    object,
    prefix: () => h(AppIcon, { name: 'table' }),
  }))
  if (branch.rows.length < branch.total)
    result.push({
      key: 'more:' + id,
      label: t('portal.more'),
      isLeaf: true,
      kind: 'more',
      branch: id,
    })
  return result
}
function node(category: Category): Node {
  const id = category.id || 'other'
  return {
    key: 'category:' + id,
    label: category.name || t('portal.other'),
    kind: 'category',
    branch: id,
    isLeaf: false,
    children: cache.value[id]
      ? [
          ...(category.id
            ? props.categories.filter((c) => c.id && c.parentId === category.id).map(node)
            : []),
          ...objects(id),
        ]
      : undefined,
    suffix: () =>
      h('span', { class: 'portal-tree-count' }, categoryTotal(props.categories, category.id)),
  }
}
const data = computed<Node[]>(() => {
  if (!classified.value) return objects('all')
  const nodes = roots.value.map(node)
  const other = props.categories.find((c) => !c.id)
  if (other?.objectCount) nodes.push(node(other))
  return nodes
})
const selection = computed(() =>
  props.selectedId
    ? ['object:' + props.selectedId]
    : props.categoryId
      ? ['category:' + props.categoryId]
      : [],
)
function renderLabel({ option }: { option: TreeOption }) {
  const item = option as Node
  if (item.kind === 'object') {
    const object = item.object!.summary
    return h(
      'span',
      {
        class: 'portal-tree-label',
        title: [object.objectName, object.effectiveComment].filter(Boolean).join(' · '),
      },
      [
        h('span', object.objectName),
        object.effectiveComment ? h('small', object.effectiveComment) : null,
      ],
    )
  }
  if (item.kind === 'more')
    return h(
      NButton,
      {
        text: true,
        type: 'primary',
        size: 'small',
        loading: loading.value.has(item.branch!),
        onClick: (event: MouseEvent) => {
          event.stopPropagation()
          void loadBranch(item.branch!, true)
        },
      },
      { default: () => t('portal.more') },
    )
  const otherName =
    item.branch === 'other' && props.categories.some((c) => c.id && c.name === t('portal.other'))
  return h(
    'span',
    { class: 'portal-tree-label', title: String(item.label) },
    String(item.label) + (otherName ? ' (' + t('portal.unclassified') + ')' : ''),
  )
}
function select(_keys: Array<string | number>, options: Array<TreeOption | null>) {
  const option = options[0] as Node | null
  if (option?.kind === 'object') emit('choose', option.object!)
  else if (option?.kind === 'category') emit('category', option.branch!)
  else if (option?.kind === 'more') void loadBranch(option.branch!, true)
}
async function initialize() {
  if (!classified.value) await loadBranch('all')
  else if (!expanded.value.length && roots.value[0]) {
    const id = roots.value[0].id!
    expanded.value = ['category:' + id]
    await loadBranch(id)
  }
}
function reset() {
  generation++
  pending.clear()
  cache.value = {}
  expanded.value = []
  loading.value = new Set()
  error.value = null
  void initialize()
}
watch(() => props.sourceId, reset, { immediate: true })
watch(classified, () => void initialize())
watch(
  () => props.categories,
  () => void initialize(),
)
watch(
  () => [props.selectedObject, props.selectedId, props.categories] as const,
  async () => {
    if (
      !props.selectedId ||
      !props.selectedObject ||
      props.selectedObject.summary.sourceId !== props.sourceId ||
      !classified.value
    )
      return
    const version = generation,
      selected = props.selectedId
    const ids = props.selectedCategory
      ? categoryAncestors(props.categories, props.selectedCategory)
      : ['other']
    for (const id of ids) {
      if (version !== generation || props.selectedId !== selected) return
      if (!expanded.value.includes('category:' + id)) expanded.value.push('category:' + id)
      await loadBranch(id)
    }
  },
  { immediate: true },
)
window.addEventListener('idict:permissions-changed', reset)
onBeforeUnmount(() => {
  generation++
  window.removeEventListener('idict:permissions-changed', reset)
})
</script>
<template>
  <div class="portal-directory-tree">
    <button
      class="portal-directory-all"
      :class="{ selected: !selectedId && !categoryId }"
      @click="emit('category', null)"
    >
      {{ t('portal.allObjects')
      }}<span>{{ categories.reduce((n, c) => n + c.objectCount, 0) }}</span>
    </button>
    <ErrorNotice :error="error" />
    <NButton v-if="error" text type="primary" @click="reset">{{ t('portal.retry') }}</NButton>
    <NSpin :show="loading.size > 0 && !data.length">
      <NTree
        :key="sourceId + ':' + classified"
        :data="data"
        :expanded-keys="expanded"
        :selected-keys="selection"
        block-line
        :render-label="renderLabel"
        :on-load="(option: TreeOption) => loadBranch((option as Node).branch!)"
        @update:expanded-keys="(keys: Array<string | number>) => (expanded = keys.map(String))"
        @update:selected-keys="select"
      />
      <NEmpty
        v-if="!loading.size && !error && !data.length"
        size="small"
        :description="t('ui.noObjects')"
      />
    </NSpin>
  </div>
</template>
