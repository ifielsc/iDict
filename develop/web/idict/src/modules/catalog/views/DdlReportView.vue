<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import { useI18n } from 'vue-i18n'
import type { DdlReport } from '../model/exports'
defineProps<{ report: DdlReport; expanded?: boolean }>()
const { t, te } = useI18n()
</script>
<template>
  <section class="export-ddl-report" data-testid="ddl-report">
    <strong>{{ t('export.ddlCheck') }}</strong>
    <p>
      {{
        t('export.ddlCounts', {
          generated: report.exportedCount,
          total: report.objectCount,
          skipped: report.skippedCount,
          warnings: report.warningCount,
        })
      }}
    </p>
    <p v-if="!report.exportedCount" role="status">{{ t('error.EXPORT_NO_SQL') }}</p>
    <details v-if="report.issues.length" :open="expanded">
      <summary>{{ t('export.ddlDetails') }}</summary>
      <ul>
        <li v-for="(issue, index) in report.issues" :key="index">
          <strong
            >{{ issue.object || t('export.ddlGlobal')
            }}{{ issue.member ? ' / ' + issue.member : '' }}</strong
          >
          <span>{{
            te('export.ddlIssue.' + issue.code) ? t('export.ddlIssue.' + issue.code) : issue.message
          }}</span>
        </li>
      </ul>
    </details>
  </section>
</template>
<style scoped>
.export-ddl-report {
  margin-top: 12px;
  font-size: 12px;
  overflow-wrap: anywhere;
}
p {
  margin: 6px 0;
}
summary {
  cursor: pointer;
  color: var(--primary);
}
ul {
  padding-left: 16px;
  margin: 8px 0;
  max-height: 200px;
  overflow-y: auto;
}
li {
  margin-bottom: 8px;
}
li strong,
li span {
  display: block;
}
</style>
