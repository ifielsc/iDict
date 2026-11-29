<!-- Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT -->
<script setup lang="ts">
import { shellIcons } from './shell-icons'
defineProps<{
  name:
    | 'back'
    | 'home'
    | 'database'
    | 'search'
    | 'users'
    | 'shield'
    | 'audit'
    | 'external'
    | 'menu'
    | 'help'
    | 'book'
    | 'book-open-text'
    | 'chevron'
    | 'table'
    | 'sun'
    | 'moon'
    | 'globe'
    | 'user-circle'
    | 'collapse'
    | 'expand'
    | 'key'
    | 'logout'
    | 'refresh'
    | 'refresh-cw'
    | 'download'
    | 'panel'
    | 'settings'
    | 'chevron-down'
}>()
const paths: Record<string, string | undefined> = {
  audit: 'M8 4H5v17h14V4h-3 M8 2h8v4H8z M8 10h8 M8 14h8 M8 18h5',
  'refresh-cw': 'M20 4v6h-6 M4 20v-6h6 M5.1 8a8 8 0 0 1 13.4-2L20 10 M4 14l1.5 4A8 8 0 0 0 18.9 16',
  download: 'M12 3v12 M7 10l5 5 5-5 M4 15v5h16v-5',
  panel: 'M3 3h18v18H3z M3 9h18 M9 9v12',
  settings:
    'M18.65 9.24 L19.04 10.50 L21.41 10.68 L21.41 13.32 L19.04 13.50 L18.65 14.76 L18.04 15.92 L19.59 17.72 L17.72 19.59 L15.92 18.04 L14.76 18.65 L13.50 19.04 L13.32 21.41 L10.68 21.41 L10.50 19.04 L9.24 18.65 L8.08 18.04 L6.28 19.59 L4.41 17.72 L5.96 15.92 L5.35 14.76 L4.96 13.50 L2.59 13.32 L2.59 10.68 L4.96 10.50 L5.35 9.24 L5.96 8.08 L4.41 6.28 L6.28 4.41 L8.08 5.96 L9.24 5.35 L10.50 4.96 L10.68 2.59 L13.32 2.59 L13.50 4.96 L14.76 5.35 L15.92 5.96 L17.72 4.41 L19.59 6.28 L18.04 8.08 Z M15.2 12a3.2 3.2 0 1 1-6.4 0 3.2 3.2 0 0 1 6.4 0',
  'chevron-down': 'M6 9l6 6 6-6',
  refresh: 'M20 7v5h-5 M4 17v-5h5 M5 8a8 8 0 0 1 13-3l2 3 M4 16l2 3a8 8 0 0 0 13-3',
  key: 'M21 7a5 5 0 0 1-7 4.6L6 20H3v-3l8.4-8A5 5 0 1 1 21 7 M17 6h.01',
  logout: 'M9 3H4v18h5 M10 12h12 M17 7l5 5-5 5',
  back: 'M20 12H4 M10 6l-6 6 6 6',
  book: 'M12 5c-3-2-6-2-10-1v16c4-1 7-1 10 1 3-2 6-2 10-1V4c-4-1-7-1-10 1v16',
  chevron: 'M9 5l7 7-7 7',
  table: 'M3 3h18v18H3z M3 9h18 M9 9v12',
  home: 'M3 10 12 3l9 7v10H3z M9 20v-7h6v7',
  database: 'M3 6c0-4 18-4 18 0s-18 4-18 0v12c0 4 18 4 18 0V6 M3 12c0 4 18 4 18 0',
  search: 'M21 21l-6-6 M17 9a8 8 0 1 1-16 0 8 8 0 0 1 16 0',
  users:
    'M16 21v-2a5 5 0 0 0-5-5H6a5 5 0 0 0-5 5v2 M17 3a4 4 0 0 1 0 8 M23 21v-2a5 5 0 0 0-4-5 M12 6a4 4 0 1 1-8 0 4 4 0 0 1 8 0',
  shield: 'M12 2 3 6v6c0 5 9 10 9 10s9-5 9-10V6z M8 12l3 3 5-6',
  external: 'M14 3h7v7 M21 3 10 14 M10 3H3v18h18v-7',
  menu: 'M4 6h16 M4 12h16 M4 18h16',
  help: 'M21 12a9 9 0 1 1-18 0 9 9 0 0 1 18 0 M9.5 9a2.5 2.5 0 0 1 5 .3c0 1.7-2.5 2-2.5 3.7 M12 16.5h.01',
}
</script>
<template>
  <svg
    class="app-icon"
    viewBox="0 0 24 24"
    fill="none"
    stroke="currentColor"
    :stroke-width="shellIcons[name] ? 2 : 1.7"
    stroke-linecap="round"
    stroke-linejoin="round"
    aria-hidden="true"
  >
    <template v-if="shellIcons[name]">
      <component
        :is="shape[0]"
        v-for="(shape, index) in shellIcons[name]"
        :key="index"
        v-bind="shape[1]"
      />
    </template>
    <path v-else :d="paths[name]" />
  </svg>
</template>
