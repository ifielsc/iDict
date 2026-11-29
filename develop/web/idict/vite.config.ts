// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
export default defineConfig({
  plugins: [vue()],
  server: {
    port: Number(process.env.IDICT_WEB_PORT || 5173),
    strictPort: true,
    proxy: {
      '/api': { target: process.env.IDICT_API_URL || 'http://127.0.0.1:8080' },
    },
  },
  build: { chunkSizeWarningLimit: 800, license: { fileName: 'third-party-licenses.txt' } },
})
