<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import { computed, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { NButton } from 'naive-ui'
import CompactModal from '../../../shared/ui/CompactModal.vue'
import ConfigurationHelpSection from './ConfigurationHelpSection.vue'
import { configurationHelp, type HelpTopic } from '../model/configuration-help'
const props = defineProps<{ topic: HelpTopic }>()
const { t, locale } = useI18n()
const open = ref(false)
const guide = computed(() => configurationHelp[locale.value === 'en' ? 'en' : 'zh-CN'][props.topic])
const title = computed(() => `${guide.value.title} · ${t('formUi.help')}`)
</script>
<template>
  <NButton
    text
    type="primary"
    size="small"
    :aria-label="title"
    :data-testid="'help-' + topic"
    @click="open = true"
    >{{ t('formUi.help') }}</NButton
  >
  <CompactModal
    :show="open"
    :title="title"
    :width="720"
    class="configuration-help"
    @close="open = false"
  >
    <p class="help-intro">{{ guide.intro }}</p>
    <ol class="help-steps" :aria-label="t('formUi.helpSteps')">
      <li v-for="(step, index) in guide.steps" :key="index">
        <span>{{ index + 1 }}</span
        >{{ step }}
      </li>
    </ol>
    <ConfigurationHelpSection
      :section="{
        id: 'fields',
        title: t('formUi.helpFields'),
        headers: [t('formUi.helpField'), t('formUi.helpValue')],
        rows: guide.fields,
      }"
    />
    <ConfigurationHelpSection
      v-for="section in guide.examples"
      :key="section.id"
      :section="section"
    />
    <div class="help-notices">
      <ul>
        <li v-for="(notice, index) in guide.notices" :key="index">{{ notice }}</li>
      </ul>
    </div>
    <details class="help-advanced">
      <summary>{{ t('formUi.helpAdvanced') }}</summary>
      <ConfigurationHelpSection
        v-for="section in guide.details"
        :key="section.id"
        :section="section"
      />
    </details>
    <template #footer
      ><span class="help-example-note">{{ t('formUi.exampleOnly') }}</span
      ><NButton @click="open = false">{{ t('compact.close') }}</NButton></template
    >
  </CompactModal>
</template>
<style>
.configuration-help .help-intro {
  color: var(--muted);
  margin: 0 0 16px;
}
.configuration-help .help-steps {
  display: flex;
  gap: 8px;
  padding: 0;
  margin: 0 0 18px;
  list-style: none;
}
.configuration-help .help-steps li {
  flex: 1;
  padding: 9px 10px;
  border-radius: 6px;
  background: var(--tint);
  text-align: center;
  font-size: 13px;
}
.configuration-help .help-steps span {
  color: var(--accent);
  font-weight: 600;
  margin-right: 6px;
}
.configuration-help .help-section {
  margin-bottom: 18px;
}
.configuration-help .help-table-wrap {
  width: 100%;
  overflow-x: auto;
  border: 1px solid var(--line);
  border-radius: 6px;
}
.configuration-help .help-table {
  width: 100%;
  border-collapse: collapse;
  table-layout: fixed;
  font-size: 13px;
}
.configuration-help .help-table th,
.configuration-help .help-table td {
  padding: 9px 12px;
  text-align: left;
  border-bottom: 1px solid var(--line);
  vertical-align: top;
  overflow-wrap: anywhere;
  white-space: pre-line;
}
.configuration-help .help-table th {
  background: var(--page);
  font-weight: 600;
}
.configuration-help .help-table tr:last-child td {
  border-bottom: 0;
}
.configuration-help .help-table th:first-child,
.configuration-help .help-table td:first-child {
  width: 28%;
}
.configuration-help .help-notices {
  background: var(--page);
  border-left: 3px solid var(--accent);
  padding: 8px 12px;
  margin: 8px 0 16px;
}
.configuration-help ul {
  margin: 4px 0;
  padding-left: 18px;
}
.configuration-help li + li {
  margin-top: 4px;
}
.configuration-help .help-steps li + li {
  margin-top: 0;
}
.configuration-help .help-advanced {
  border-top: 1px solid var(--line);
  padding-top: 12px;
}
.configuration-help .help-advanced summary {
  color: var(--accent);
  cursor: pointer;
  font-weight: 600;
  margin-bottom: 12px;
}
.configuration-help .help-example-note {
  color: var(--muted);
  font-size: 12px;
  margin-right: auto;
}
.configuration-help > .n-card__footer {
  display: flex;
  gap: 12px;
  align-items: center;
}
@media (max-width: 480px) {
  .configuration-help .help-steps {
    flex-direction: column;
  }
  .configuration-help .help-steps li {
    text-align: left;
  }
  .configuration-help .help-table th,
  .configuration-help .help-table td {
    padding: 8px;
  }
}
</style>
