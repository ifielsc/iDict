<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import type { HelpSection } from '../model/configuration-help'
defineProps<{ section: HelpSection }>()
</script>
<template>
  <section class="help-section">
    <h3>{{ section.title }}</h3>
    <p v-if="section.text">{{ section.text }}</p>
    <div v-if="section.rows" class="help-table-wrap">
      <table class="help-table">
        <thead v-if="section.headers">
          <tr>
            <th v-for="(header, index) in section.headers" :key="index" scope="col">
              {{ header }}
            </th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="(row, index) in section.rows" :key="index">
            <td v-for="(cell, column) in row" :key="column">{{ cell }}</td>
          </tr>
        </tbody>
      </table>
    </div>
    <ul v-if="section.items">
      <li v-for="(item, index) in section.items" :key="index">{{ item }}</li>
    </ul>
    <pre v-if="section.code">{{ section.code }}</pre>
  </section>
</template>
