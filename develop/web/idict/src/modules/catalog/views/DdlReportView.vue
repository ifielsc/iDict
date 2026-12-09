<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import { computed } from 'vue'
import { useI18n } from 'vue-i18n'
import { ddlGroups, type DdlReport, type DdlGroup } from '../model/exports'
const props = defineProps<{ report: DdlReport; expanded?: boolean }>()
const { t, te } = useI18n()
const groups = computed(() => ddlGroups(props.report))
const sections = computed(() =>
  ['ERROR', 'WARNING', 'INFO']
    .map((severity) => ({
      severity,
      title:
        severity === 'ERROR'
          ? 'export.ddlErrors'
          : severity === 'WARNING'
            ? 'export.ddlWarnings'
            : 'export.ddlNotes',
      groups: groups.value.filter((g) => g.severity === severity),
    }))
    .filter((s) => s.groups.length),
)
const warningGroups = computed(() => groups.value.filter((g) => g.severity === 'WARNING').length)
function affected(group: DdlGroup) {
  return {
    objects: new Set(group.issues.filter((i) => i.object).map((i) => i.object)).size,
    members: new Set(
      group.issues.filter((i) => i.member).map((i) => JSON.stringify([i.object, i.member])),
    ).size,
  }
}
</script>
<template>
  <section class="export-ddl-report" data-testid="ddl-report">
    <strong>{{ t('export.ddlCheck') }}</strong>
    <p>
      {{
        t('export.ddlGroupedCounts', {
          generated: report.exportedCount,
          total: report.objectCount,
          skipped: report.skippedCount,
          warnings: warningGroups,
        })
      }}
    </p>
    <p v-if="!report.exportedCount" role="status">{{ t('error.EXPORT_NO_SQL') }}</p>
    <details
      v-for="section in sections"
      :key="section.severity"
      :data-severity="section.severity"
      :open="expanded || section.severity !== 'INFO'"
      class="diagnostic-section"
    >
      <summary>
        {{ t(section.title) }} · {{ t('export.ddlGroupCount', { count: section.groups.length }) }}
      </summary>
      <div class="diagnostic-groups">
        <details
          v-for="(group, index) in section.groups"
          :key="index"
          :open="expanded"
          class="diagnostic-group"
        >
          <summary>
            {{
              te('export.ddlIssue.' + group.code)
                ? t('export.ddlIssue.' + group.code)
                : group.message
            }}
            <span v-if="group.sourceFamily" class="type-family"
              >{{ group.sourceFamily }} → {{ group.targetFamily }}</span
            >
            <span v-if="affected(group).objects" class="affected">{{
              t('export.ddlAffected', affected(group))
            }}</span>
          </summary>
          <ul>
            <li v-for="(issue, memberIndex) in group.issues" :key="memberIndex">
              <strong
                >{{ issue.object || t('export.ddlGlobal')
                }}{{ issue.member ? ' / ' + issue.member : '' }}</strong
              >
              <span v-if="issue.sourceType">{{ issue.sourceType }} → {{ issue.targetType }}</span>
            </li>
          </ul>
        </details>
      </div>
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
}
.diagnostic-section {
  margin-top: 8px;
}
.diagnostic-section > summary {
  color: var(--primary);
  font-weight: 600;
}
.diagnostic-groups {
  max-height: 240px;
  overflow-y: auto;
}
.diagnostic-group {
  margin: 8px 0;
}
.type-family,
.affected {
  display: block;
  margin-left: 14px;
  color: var(--muted);
}
ul {
  padding-left: 20px;
  margin: 8px 0;
}
li {
  margin-bottom: 6px;
}
li strong,
li span {
  display: block;
}
</style>
