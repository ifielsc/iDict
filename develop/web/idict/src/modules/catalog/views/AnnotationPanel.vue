<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import { computed, reactive, ref, watch, onBeforeUnmount } from 'vue'
import { useI18n } from 'vue-i18n'
import { useQueryClient } from '@tanstack/vue-query'
import {
  NButton,
  NDescriptions,
  NDescriptionsItem,
  NForm,
  NFormItem,
  NInput,
  NSelect,
  NSpace,
  useMessage,
  useDialog,
} from 'naive-ui'
import { useAuth } from '../../auth/public/session'
import { api } from '../../../shared/api/http'
import HelpTip from '../../../shared/ui/HelpTip.vue'
import FormSwitch from '../../../shared/ui/FormSwitch.vue'
import ErrorNotice from '../../../shared/ui/ErrorNotice.vue'
import { useDraftGuard } from '../../../shared/forms/use-draft-guard'
import DescriptionView from './DescriptionView.vue'
import EditSurface from '../../../shared/ui/EditSurface.vue'
import AttachmentGallery from './AttachmentGallery.vue'
import type { ObjectDetail, Attachment } from '../model/contracts'
const props = withDefaults(
  defineProps<{
    detail: ObjectDetail
    readOnly: boolean
    field?: string | null
    inDrawer?: boolean
  }>(),
  { field: null, inDrawer: false },
)
const { t } = useI18n(),
  client = useQueryClient(),
  message = useMessage(),
  dialog = useDialog()
const auth = useAuth()
const column = ref<string | null>(props.field),
  editing = ref(false),
  error = ref<unknown>(null),
  busy = ref(false),
  initial = ref('')
const draft = reactive({
  commentMode: 'INHERIT',
  commentOverride: '',
  fieldLabel: '',
  fieldRemark: '',
  description: '',
  updateFrequency: '',
  businessUpdatedAt: '',
  visibleToUsers: true,
})
const current = computed(() =>
  column.value ? props.detail.columnNotes[column.value]! : props.detail.note,
)
const canEdit = computed(() => !props.readOnly && props.detail.actions.includes('SYSTEM_MANAGE'))
const guard = useDraftGuard(() => editing.value && JSON.stringify(draft) !== initial.value)
const editSection = ref<'all' | 'info' | 'description' | 'comment'>('all')
const editRevision = ref<string | null>(null)
defineExpose({
  confirmClose: async () => !busy.value && (await guard()),
  select,
  begin,
  save,
  editing,
  busy,
})
function begin(section: 'all' | 'info' | 'description' | 'comment' = 'all') {
  editSection.value = section
  const n = current.value
  editRevision.value = n.revision
  Object.assign(draft, {
    commentMode: n.commentMode,
    commentOverride: n.commentOverride || '',
    fieldLabel: n.fieldLabel || '',
    fieldRemark: n.fieldRemark || '',
    description: n.description || '',
    updateFrequency: n.updateFrequency || '',
    businessUpdatedAt: n.businessUpdatedAt || '',
    visibleToUsers: n.visibleToUsers !== false,
  })
  initial.value = JSON.stringify(draft)
  editing.value = true
  error.value = null
}
async function select(value: string | null) {
  if (!busy.value && (await guard())) {
    editing.value = false
    column.value = value
  }
}
async function cancel() {
  if (!busy.value && (await guard())) editing.value = false
}
async function refresh() {
  await Promise.all([
    client.invalidateQueries({ queryKey: ['object'] }),
    client.invalidateQueries({ queryKey: ['catalog'] }),
    client.invalidateQueries({ queryKey: ['categories'] }),
  ])
}
async function save() {
  if (busy.value || !canEdit.value) return
  busy.value = true
  error.value = null
  try {
    const path =
      '/catalog/objects/' +
      props.detail.summary.id +
      (column.value ? '/columns/' + current.value.columnKey : '') +
      '/note'
    await api(path, 'PUT', {
      commentMode: draft.commentMode,
      commentOverride:
        !column.value && draft.commentMode === 'OVERRIDE' ? draft.commentOverride : null,
      fieldLabel: column.value && draft.commentMode === 'OVERRIDE' ? draft.fieldLabel : null,
      fieldRemark: column.value && draft.commentMode === 'OVERRIDE' ? draft.fieldRemark : null,
      description: draft.description,
      updateFrequency: column.value ? null : draft.updateFrequency || null,
      businessUpdatedAt: column.value ? null : draft.businessUpdatedAt || null,
      ...(auth.user?.systemAdmin && !column.value ? { visibleToUsers: draft.visibleToUsers } : {}),
      revision: editRevision.value,
    })
    editing.value = false
    await refresh()
    message.success(() => t('knowledge.saved'))
  } catch (e) {
    error.value = e
  } finally {
    busy.value = false
  }
}
async function upload(event: Event) {
  const input = event.target as HTMLInputElement,
    file = input.files?.[0]
  if (!file) return
  busy.value = true
  error.value = null
  try {
    const form = new FormData()
    form.append('file', file)
    await api<Attachment>(
      '/catalog/objects/' + props.detail.summary.id + '/attachments',
      'POST',
      form,
    )
    await refresh()
  } catch (e) {
    error.value = e
  } finally {
    busy.value = false
    input.value = ''
  }
}
function remove(id: string) {
  dialog.warning({
    title: t('delete'),
    content: t('knowledge.deleteImage'),
    positiveText: t('delete'),
    negativeText: t('cancel'),
    onPositiveClick: async () => {
      try {
        const result = await api<{ cleanupComplete: boolean }>('/attachments/' + id, 'DELETE')
        await refresh()
        if (!result.cleanupComplete) message.warning(() => t('knowledge.cleanupFailed'))
      } catch (e) {
        error.value = e
      }
    },
  })
}
function insert(id: string) {
  if (!editing.value) begin('description')
  draft.description += '\n![](' + 'attachment:' + id + ')\n'
}
function revoked() {
  editing.value = false
  error.value = null
}
window.addEventListener('idict:permissions-changed', revoked)
onBeforeUnmount(() => window.removeEventListener('idict:permissions-changed', revoked))
watch(
  () => props.detail.summary.id,
  () => {
    editing.value = false
    column.value = props.field
  },
)
watch(
  () => props.field,
  (value) => {
    editing.value = false
    column.value = value
  },
)
</script>
<template>
  <section class="annotation-panel">
    <div class="annotation-content">
      <ErrorNotice :error="error" />
      <div v-if="column" class="field-reference">
        <strong class="physical-name">{{ column }}</strong
        ><span class="physical-name">{{
          detail.structure.columns.find((c) => c.name === column)?.displayType ||
          detail.structure.columns.find((c) => c.name === column)?.rawType
        }}</span>
      </div>
      <template v-if="!editing || !inDrawer">
        <template v-if="!column">
          <section class="notes-section">
            <div class="notes-section-heading">
              <h3>{{ t('refine.businessInfo') }}</h3>
              <NButton v-if="canEdit && !inDrawer" text type="primary" @click="begin('info')"
                >✎ {{ t('compact.editInfo') }}</NButton
              >
            </div>
            <div class="business-info-grid">
              <div class="business-category"><slot name="category" /></div>
              <div v-if="auth.user?.systemAdmin">
                <span>{{ t('readAccount.visibility') }}</span>
                <strong :class="{ 'status-hidden': current.visibleToUsers === false }">{{
                  t(current.visibleToUsers === false ? 'readAccount.hidden' : 'readAccount.visible')
                }}</strong>
              </div>
              <div>
                <span>{{ t('knowledge.frequency') }}</span
                ><strong>{{ current.updateFrequency || '—' }}</strong>
              </div>
              <div>
                <span>{{ t('knowledge.businessTime') }}</span
                ><strong>{{ current.businessUpdatedAt || '—' }}</strong>
              </div>
            </div>
          </section>
          <section class="notes-section">
            <div class="notes-section-heading">
              <h3>{{ t('refine.businessDescription') }}</h3>
              <NButton v-if="canEdit" text type="primary" @click="begin('description')">{{
                t('compact.editDescription')
              }}</NButton>
            </div>
            <DescriptionView v-if="current.description" :text="current.description" />
            <p v-else class="muted compact-empty">{{ t('compact.noDescription') }}</p>
          </section>
          <section class="note-source-settings">
            <div class="notes-section-heading">
              {{ t('refine.sourceSettings') }}
              <span class="muted">{{
                t(current.commentMode === 'INHERIT' ? 'knowledge.inherit' : 'knowledge.override')
              }}</span>
            </div>
            <dl>
              <dt>{{ t('knowledge.sourceComment') }}</dt>
              <dd>{{ detail.summary.sourceComment || '—' }}</dd>
              <dt>{{ t('knowledge.effectiveComment') }}</dt>
              <dd>{{ current.effectiveComment ?? '—' }}</dd>
            </dl>
            <NButton v-if="canEdit" text type="primary" @click="begin('comment')">{{
              t('edit')
            }}</NButton>
          </section>
          <small class="muted">{{ t('knowledge.editedAt') }}: {{ current.editedAt || '—' }}</small>
        </template>
        <NDescriptions
          v-else
          class="field-descriptions"
          label-placement="left"
          size="small"
          bordered
          :column="1"
          ><NDescriptionsItem :label="t('knowledge.sourceComment')">{{
            column
              ? detail.structure.columns.find((c) => c.name === column)?.comment
              : detail.summary.sourceComment
          }}</NDescriptionsItem
          ><NDescriptionsItem v-if="column" :label="t('ui.fieldLabel')">{{
            current.fieldLabel || '—'
          }}</NDescriptionsItem>
          <NDescriptionsItem v-if="column" :label="t('ui.fieldRemark')">{{
            current.fieldRemark || '—'
          }}</NDescriptionsItem>
          <NDescriptionsItem v-if="!column" :label="t('knowledge.effectiveComment')"
            >{{ current.effectiveComment ?? '—' }}
            <small v-if="current.commentMode === 'OVERRIDE' && current.effectiveComment === ''"
              >({{ t('knowledge.emptyOverride') }})</small
            ></NDescriptionsItem
          ><NDescriptionsItem v-if="!column" :label="t('knowledge.frequency')">{{
            current.updateFrequency || '—'
          }}</NDescriptionsItem
          ><NDescriptionsItem v-if="!column" :label="t('knowledge.businessTime')">{{
            current.businessUpdatedAt || '—'
          }}</NDescriptionsItem
          ><NDescriptionsItem :label="t('knowledge.editedAt')">{{
            current.editedAt || '—'
          }}</NDescriptionsItem></NDescriptions
        >
        <DescriptionView v-if="column && current.description" :text="current.description" />
      </template>
      <EditSurface
        v-if="editing"
        :inline="inDrawer"
        :drawer="editSection === 'description'"
        :width="editSection === 'description' ? 680 : 600"
        :busy="busy"
        :title="
          t(
            editSection === 'description'
              ? 'compact.editDescription'
              : editSection === 'comment'
                ? 'compact.editComment'
                : 'compact.editInfo',
          )
        "
        @close="cancel"
      >
        <ErrorNotice :error="error" />
        <NForm
          label-placement="top"
          class="notes-edit-form compact-form"
          :disabled="busy"
          @submit.prevent="save"
        >
          <h3 v-if="column" class="form-section-title">
            {{ t('compact.editComment') }}
          </h3>
          <NFormItem
            v-if="column || ['all', 'comment'].includes(editSection)"
            :label="t('visual.annotationSource')"
            ><NSelect
              v-model:value="draft.commentMode"
              data-testid="note-mode"
              :options="[
                { value: 'INHERIT', label: t('knowledge.inherit') },
                { value: 'OVERRIDE', label: t('knowledge.override') },
              ]"
          /></NFormItem>
          <NFormItem
            v-if="
              !column &&
              ['all', 'comment'].includes(editSection) &&
              draft.commentMode === 'OVERRIDE'
            "
            :label="t('knowledge.override')"
            ><NInput
              v-model:value="draft.commentOverride"
              type="textarea"
              :maxlength="4000"
              :input-props="{ 'aria-label': t('knowledge.override') }"
          /></NFormItem>
          <template v-if="column">
            <NFormItem :label="t('ui.fieldLabel')"
              ><NInput
                :value="
                  draft.commentMode === 'INHERIT'
                    ? current.sourceFieldLabel || ''
                    : draft.fieldLabel
                "
                :readonly="draft.commentMode === 'INHERIT'"
                :maxlength="4000"
                :input-props="{ 'aria-label': t('ui.fieldLabel') }"
                @update:value="draft.fieldLabel = $event"
            /></NFormItem>
            <NFormItem :label="t('ui.fieldRemark')"
              ><NInput
                :value="
                  draft.commentMode === 'INHERIT'
                    ? current.sourceFieldRemark || ''
                    : draft.fieldRemark
                "
                :readonly="draft.commentMode === 'INHERIT'"
                type="textarea"
                :maxlength="4000"
                :input-props="{ 'aria-label': t('ui.fieldRemark') }"
                @update:value="draft.fieldRemark = $event"
            /></NFormItem>
          </template>
          <div v-if="column || editSection === 'comment'" class="source-comment-reference">
            <span class="muted">{{ t('knowledge.sourceComment') }}</span>
            <p>
              {{
                column
                  ? detail.structure.columns.find((c) => c.name === column)?.comment || '—'
                  : detail.summary.sourceComment || '—'
              }}
            </p>
          </div>
          <h3 v-if="column" class="form-section-title">{{ t('refine.businessDescription') }}</h3>
          <NFormItem v-if="column || ['all', 'description'].includes(editSection)">
            <template #label
              ><span class="label-with-help"
                >{{ t('knowledge.description')
                }}<HelpTip :text="t('knowledge.descriptionHint')" /></span
            ></template>
            <NInput
              v-model:value="draft.description"
              type="textarea"
              :autosize="{ minRows: 10, maxRows: 22 }"
              :maxlength="64000"
              :input-props="{ 'aria-label': t('knowledge.description') }"
          /></NFormItem>
          <NSpace v-if="!column && ['all', 'info'].includes(editSection)"
            ><NFormItem :label="t('knowledge.frequency')"
              ><NInput
                v-model:value="draft.updateFrequency"
                :maxlength="128"
                :input-props="{ 'aria-label': t('knowledge.frequency') }" /></NFormItem
            ><NFormItem :label="t('knowledge.businessTime')"
              ><NInput
                v-model:value="draft.businessUpdatedAt"
                :maxlength="128"
                :placeholder="t('knowledge.businessTimeHint')"
                :input-props="{ 'aria-label': t('knowledge.businessTime') }" /></NFormItem
          ></NSpace>
          <template
            v-if="auth.user?.systemAdmin && !column && ['all', 'info'].includes(editSection)"
          >
            <FormSwitch
              v-model:value="draft.visibleToUsers"
              :label="t('readAccount.visibility')"
              :disabled="busy"
            />
            <p class="form-hint">{{ t('readAccount.visibilityHint') }}</p>
          </template>
        </NForm>
        <AttachmentGallery
          v-if="column || ['all', 'description'].includes(editSection)"
          :images="detail.attachments"
          :editable="canEdit"
          :busy="busy"
          @upload="upload"
          @remove="remove"
          @insert="insert"
        />
        <template #footer
          ><NSpace
            ><NButton :disabled="busy" @click="cancel">{{ t('cancel') }}</NButton
            ><NButton type="primary" :loading="busy" @click="save">{{ t('save') }}</NButton></NSpace
          ></template
        >
      </EditSurface>
      <AttachmentGallery v-if="!column" :images="detail.attachments" />
    </div>
  </section>
</template>
