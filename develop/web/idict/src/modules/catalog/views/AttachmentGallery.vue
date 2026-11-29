<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import { ref } from 'vue'
import { NButton, NSpace } from 'naive-ui'
import { useI18n } from 'vue-i18n'
import HelpTip from '../../../shared/ui/HelpTip.vue'
import ProtectedImage from './ProtectedImage.vue'
import type { Attachment } from '../model/contracts'
defineProps<{ images: Attachment[]; editable?: boolean; busy?: boolean }>()
const emit = defineEmits<{ upload: [Event]; remove: [string]; insert: [string] }>()
const fileInput = ref<HTMLInputElement | null>(null)
const { t } = useI18n()
</script>
<template>
  <section class="attachments-section">
    <div class="panel-toolbar">
      <h3 class="label-with-help">
        {{ t('knowledge.attachments') }}<HelpTip :text="t('knowledge.uploadHint')" />
      </h3>
      <NButton v-if="editable" text type="primary" :disabled="busy" @click="fileInput?.click()">{{
        t('knowledge.upload')
      }}</NButton>
    </div>
    <input
      v-if="editable"
      ref="fileInput"
      hidden
      type="file"
      accept="image/png,image/jpeg"
      :disabled="busy"
      :aria-label="t('knowledge.upload')"
      @change="emit('upload', $event)"
    />
    <div v-if="images.length" class="attachment-gallery">
      <div v-for="image in images" :key="image.id" class="attachment-item">
        <ProtectedImage :id="image.id" :alt="image.originalName" /><strong>{{
          image.originalName
        }}</strong>
        <NSpace v-if="editable"
          ><NButton text type="primary" :disabled="busy" @click="emit('insert', image.id)">{{
            t('knowledge.insertImage')
          }}</NButton
          ><NButton text type="error" :disabled="busy" @click="emit('remove', image.id)">{{
            t('delete')
          }}</NButton></NSpace
        >
      </div>
    </div>
    <p v-else class="muted compact-empty">{{ t('compact.noAttachments') }}</p>
  </section>
</template>
