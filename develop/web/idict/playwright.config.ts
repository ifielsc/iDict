// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
import { defineConfig } from '@playwright/test'
import path from 'node:path'
const root = process.env.IDICT_REPORT_ROOT
if (!root || !path.isAbsolute(root))
  throw new Error('Set IDICT_REPORT_ROOT to the registered external report directory')
export default defineConfig({
  testDir: './tests/e2e',
  fullyParallel: false,
  workers: 1,
  retries: 0,
  outputDir: path.join(root, 'browser-artifacts'),
  reporter: [
    ['list'],
    ['html', { outputFolder: path.join(root, 'browser-report'), open: 'never' }],
  ],
  use: {
    baseURL: process.env.IDICT_WEB_URL || 'http://127.0.0.1:18643',
    channel: 'msedge',
    viewport: { width: 1440, height: 1000 },
    trace: 'off',
    screenshot: 'off',
    video: 'off',
  },
})
