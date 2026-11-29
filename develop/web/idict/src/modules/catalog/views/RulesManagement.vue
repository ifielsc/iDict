<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import { computed, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { useQuery } from '@tanstack/vue-query'
import { NButton, NTabPane, NTabs } from 'naive-ui'
import { api } from '../../../shared/api/http'
import CompactDrawer from '../../../shared/ui/CompactDrawer.vue'
import ErrorNotice from '../../../shared/ui/ErrorNotice.vue'
import CategoryPanel from './CategoryPanel.vue'
import CommentPolicyPanel from './CommentPolicyPanel.vue'
import SampleRulesPanel from './SampleRulesPanel.vue'
import SampleConfigPanel from './SampleConfigPanel.vue'
import type { SampleConfig } from '../model/samples'
const props = defineProps<{ sourceId: string; actions: string[] }>()
const { t } = useI18n()
const category = computed(() => props.actions.includes('SYSTEM_MANAGE'))
const rules = computed(() => props.actions.includes('SYSTEM_MANAGE'))
const settings = computed(() => props.actions.includes('SYSTEM_MANAGE'))
const tab = ref(category.value ? 'categories' : rules.value ? 'rules' : 'comments')
const configOpen = ref(false)
type Guard = { confirmClose: () => Promise<boolean> }
const categoriesPanel = ref<Guard | null>(null),
  categoryRulesPanel = ref<Guard | null>(null),
  commentsPanel = ref<Guard | null>(null),
  sampleRulesPanel = ref<Guard | null>(null),
  configPanel = ref<InstanceType<typeof SampleConfigPanel> | null>(null)
async function confirmClose() {
  for (const panel of [
    categoriesPanel,
    categoryRulesPanel,
    commentsPanel,
    sampleRulesPanel,
    configPanel,
  ])
    if (panel.value && !(await panel.value.confirmClose())) return false
  return true
}
defineExpose({
  confirmClose,
  showSamples: () => {
    tab.value = 'samples'
  },
})
const config = useQuery({
  queryKey: computed(() => ['sample-config', props.sourceId]),
  queryFn: () => api<SampleConfig>('/datasources/' + props.sourceId + '/sample-config'),
  enabled: settings,
})
async function closeConfig() {
  if (configPanel.value && !(await configPanel.value.confirmClose())) return
  configOpen.value = false
  await config.refetch()
}
</script>
<template>
  <div class="rule-layout">
    <nav class="rule-nav" :aria-label="t('compact.rulesNavigation')">
      <small v-if="category || rules">{{ t('refine.businessCategories') }}</small>
      <button
        v-if="category"
        class="subitem"
        :class="{ active: tab === 'categories' }"
        :aria-current="tab === 'categories' ? 'page' : undefined"
        @click="tab = 'categories'"
      >
        {{ t('knowledge.categories') }}
      </button>
      <button
        v-if="rules"
        class="subitem"
        :class="{ active: tab === 'rules' }"
        :aria-current="tab === 'rules' ? 'page' : undefined"
        @click="tab = 'rules'"
      >
        {{ t('knowledge.rules') }}
      </button>
      <button
        v-if="settings"
        :class="{ active: tab === 'comments' }"
        :aria-current="tab === 'comments' ? 'page' : undefined"
        @click="tab = 'comments'"
      >
        {{ t('refine.commentParsing') }}
      </button>
      <button
        v-if="settings || rules"
        :class="{ active: tab === 'samples' }"
        :aria-current="tab === 'samples' ? 'page' : undefined"
        @click="tab = 'samples'"
      >
        {{ t('refine.sampleCollection') }}
      </button>
    </nav>
    <NTabs v-model:value="tab" class="workspace-panels rule-content" type="line">
      <NTabPane v-if="category" name="categories" display-directive="show:lazy"
        ><CategoryPanel
          ref="categoriesPanel"
          :source-id="sourceId"
          :actions="actions"
          view="categories"
      /></NTabPane>
      <NTabPane v-if="rules" name="rules" display-directive="show:lazy"
        ><CategoryPanel
          ref="categoryRulesPanel"
          :source-id="sourceId"
          :actions="actions"
          view="rules"
      /></NTabPane>
      <NTabPane v-if="settings" name="comments" display-directive="show:lazy"
        ><CommentPolicyPanel ref="commentsPanel" :source-id="sourceId"
      /></NTabPane>
      <NTabPane v-if="settings || rules" name="samples" display-directive="show:lazy">
        <ErrorNotice :error="config.error.value" />
        <div v-if="settings" class="sample-config-summary">
          <span
            >{{ t('readAccount.account') }}
            <strong>{{
              t(
                config.data.value?.accountMode === 'RECONFIGURE'
                  ? 'error.READ_ACCOUNT_REQUIRED'
                  : config.data.value?.accountMode === 'SEPARATE'
                    ? 'readAccount.separate'
                    : 'readAccount.inherit',
              )
            }}</strong></span
          >
          <span
            >{{ t('sample.storage') }}
            <strong>{{ t('sample.' + (config.data.value?.storeType || 'PLATFORM')) }}</strong></span
          >
          <NButton text type="primary" @click="configOpen = true">{{
            t('refine.configure')
          }}</NButton>
        </div>
        <SampleRulesPanel v-if="rules" ref="sampleRulesPanel" :source-id="sourceId" />
      </NTabPane>
    </NTabs>
  </div>
  <CompactDrawer
    :show="configOpen"
    :width="600"
    :busy="configPanel?.busy"
    :title="t('sample.config')"
    @close="closeConfig"
  >
    <SampleConfigPanel
      v-if="configOpen"
      ref="configPanel"
      :source-id="sourceId"
      @saved="config.refetch()"
    />
    <template #footer
      ><NButton :disabled="configPanel?.busy" @click="closeConfig">{{ t('cancel') }}</NButton
      ><NButton :disabled="configPanel?.busy" @click="configPanel?.reset()">{{
        t('ui.reset')
      }}</NButton
      ><NButton
        type="primary"
        :disabled="!configPanel?.ready"
        :loading="configPanel?.busy"
        @click="configPanel?.save()"
        >{{ t('save') }}</NButton
      ></template
    >
  </CompactDrawer>
</template>
