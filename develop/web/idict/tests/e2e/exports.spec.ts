// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
import { test, expect, type Page } from '@playwright/test'
import fs from 'node:fs'
import path from 'node:path'
import type { ExportJob } from '../../src/modules/catalog/model/exports'
const root = process.env.IDICT_FIXTURE_ROOT
test.skip(!root, 'Requires registered synthetic source fixtures')
const props = fs.readFileSync(process.env.IDICT_CREDENTIAL_FILE!, 'utf8')
const password = props.match(/^idict\.bootstrap\.password=(.+)$/m)![1].trim()
const secret = root
  ? JSON.parse(fs.readFileSync(path.join(root, 'secrets/source-fixtures.json'), 'utf8'))
  : {}
async function login(page: Page, name = 'administrator', value = password) {
  await page.goto('/login')
  await page.getByLabel('登录名', { exact: true }).fill(name)
  await page.getByLabel('密码', { exact: true }).fill(value)
  await page.getByRole('button', { name: '登录', exact: true }).click()
  await expect(page).toHaveURL(name === 'administrator' ? /\/admin$/ : /\/portal$/)
  if ((await page.getByTestId('locale').getAttribute('aria-label')) === 'Switch language')
    await page.getByTestId('locale').click()
}
async function api<T>(page: Page, url: string, method = 'GET', data?: unknown): Promise<T> {
  const session = (await (await page.request.get('/api/auth/session')).json()).data
  const response = await page.request.fetch('/api' + url, {
    method,
    data,
    headers: { 'X-Idict-CSRF': session.csrfToken },
  })
  expect(response.status(), method + ' ' + url).toBeLessThan(300)
  return (await response.json()).data as T
}
async function source(page: Page) {
  const row = await api<{ id: string }>(page, '/datasources', 'POST', {
    name: 'P5 browser ' + Date.now(),
    enabled: true,
    databaseType: 'MYSQL',
    host: '127.0.0.1',
    port: 13362,
    databaseName: 'idict_fixture',
    schemaName: 'idict_fixture',
    username: 'idict_reader',
    credentialAction: 'REPLACE',
    password: secret.mysqlReader,
    tls: false,
  })
  const task = await api<{ taskId: string }>(page, '/datasources/' + row.id + '/sync', 'POST', {})
  await expect
    .poll(async () => (await api<{ status: string }>(page, '/task-runs/' + task.taskId)).status)
    .toBe('SUCCESS')
  return row.id
}
async function remove(page: Page, id: string) {
  await expect
    .poll(
      async () => (await api<ExportJob[]>(page, '/exports')).every((r) => r.status !== 'RUNNING'),
      { timeout: 30000 },
    )
    .toBe(true)
  const preview = await api<{ confirmationToken: string }>(
    page,
    '/datasources/' + id + '/delete-summary',
  )
  await api(page, '/datasources/' + id, 'DELETE', { confirmationToken: preview.confirmationToken })
}
async function generated(page: Page, button: string) {
  const response = page.waitForResponse(
    (r) => r.url().endsWith('/api/exports') && r.request().method() === 'POST',
  )
  await page.getByRole('button', { name: button, exact: true }).click()
  const row = (await (await response).json()).data as ExportJob
  expect(row.id).toBeTruthy()
  await expect
    .poll(async () => (await api<ExportJob>(page, '/exports/' + row.id)).status, { timeout: 30000 })
    .not.toBe('RUNNING')
  return await api<ExportJob>(page, '/exports/' + row.id)
}
test('selected document exports retain language, download and show DDL reports', async ({
  page,
}) => {
  test.setTimeout(90000)
  const errors: string[] = []
  page.on('pageerror', (e) => errors.push(e.message))
  await login(page)
  const id = await source(page)
  try {
    await page.goto('/admin/catalog/' + id)
    await page
      .getByRole('row')
      .filter({ has: page.getByRole('button', { name: 'order_view', exact: true }) })
      .getByRole('checkbox')
      .click()
    await page.getByText('导出', { exact: true }).click()
    const first = await generated(page, '生成文件')
    expect(first.status).toBe('SUCCESS')
    expect(first.objectCount).toBe(1)
    expect(first.locale).toBe('zh-CN')
    await page.screenshot({
      path: path.join(process.env.IDICT_REPORT_ROOT!, 'p5-export-zh.png'),
      fullPage: true,
    })
    const downloading = page.waitForEvent('download')
    await page.getByRole('button', { name: '下载', exact: true }).first().click()
    const download = await downloading
    expect(download.suggestedFilename()).toMatch(/_数据字典_\d{8}\.xlsx$/)
    const bytes = fs.readFileSync((await download.path())!)
    expect(bytes.subarray(0, 2).toString()).toBe('PK')
    await page.getByTestId('locale').click()
    await expect(page.getByRole('button', { name: 'Generate file', exact: true })).toBeVisible()
    await page.getByLabel('File format', { exact: true }).click()
    await page.locator('.n-base-select-option').filter({ hasText: /^PDF$/ }).click()
    const pdf = await generated(page, 'Generate file')
    expect(pdf.status).toBe('SUCCESS')
    expect(pdf.locale).toBe('zh-CN')
    expect(
      (await page.request.get('/api/exports/' + pdf.id + '/download')).headers()['content-type'],
    ).toContain('application/pdf')
    await page.getByLabel('File format', { exact: true }).click()
    await page
      .locator('.n-base-select-option')
      .filter({ hasText: 'DDL and conversion report' })
      .click()
    await page.getByLabel('DDL mode', { exact: true }).click()
    await page
      .locator('.n-base-select-option')
      .filter({ hasText: 'Cross database conversion' })
      .click()
    await page.getByLabel('Target database or schema', { exact: true }).fill('p5_target')
    const ddl = await generated(page, 'Generate file')
    expect(ddl.status).toBe('PARTIAL_SUCCESS')
    expect(
      (await page.request.get('/api/exports/' + ddl.id + '/download')).headers()['content-type'],
    ).toContain('application/zip')
    await page.screenshot({
      path: path.join(process.env.IDICT_REPORT_ROOT!, 'p5-export-en.png'),
      fullPage: true,
    })
    expect(errors).toEqual([])
  } finally {
    await remove(page, id)
  }
})
test('portal export permission is independent and revoked files cannot be downloaded', async ({
  page,
  browser,
}) => {
  test.setTimeout(90000)
  await login(page)
  const sourceId = await source(page),
    suffix = String(Date.now())
  const role = await api<{ id: string }>(page, '/admin/roles', 'POST', {
    code: 'P5_' + suffix,
    name: 'P5 export viewer',
    enabled: true,
  })
  for (const action of ['RESOURCE_READ', 'DOCUMENT_EXPORT'])
    await api(page, '/admin/roles/' + role.id + '/grants', 'POST', {
      action,
      effect: 'ALLOW',
      scopeType: 'DATASOURCE',
      sourceId,
      schemaKey: null,
      resourceKey: null,
    })
  const user = await api<{ id: string }>(page, '/admin/users', 'POST', {
    loginName: 'p5_' + suffix,
    password: 'P5-local-' + suffix,
    enabled: true,
    locale: 'zh-CN',
    roleIds: [role.id],
  })
  const context = await browser.newContext(),
    viewer = await context.newPage()
  try {
    await login(viewer, 'p5_' + suffix, 'P5-local-' + suffix)
    await viewer.locator('.portal-source-picker').click()
    await viewer.locator('.n-base-select-option').filter({ hasText: 'P5 browser' }).click()
    await viewer.getByText('导出', { exact: true }).click()
    const job = await generated(viewer, '生成文件')
    expect(job.status).toBe('SUCCESS')
    const denied = await viewer.request.get('/api/exports/' + job.id + '/download')
    expect(denied.ok()).toBeTruthy()
    const grants = await api<{ id: string; revision: string; action: string }[]>(
      page,
      '/admin/roles/' + role.id + '/grants',
    )
    const grant = grants.find((g) => g.action === 'DOCUMENT_EXPORT')!
    await api(
      page,
      '/admin/roles/' + role.id + '/grants/' + grant.id + '?revision=' + grant.revision,
      'DELETE',
    )
    await expect(viewer.getByText('导出', { exact: true })).toHaveCount(0, { timeout: 10000 })
    expect((await viewer.request.get('/api/exports/' + job.id + '/download')).status()).toBe(409)
  } finally {
    await context.close()
    await remove(page, sourceId)
    await api(page, '/admin/users/' + user.id, 'DELETE')
    await api(page, '/admin/roles/' + role.id, 'DELETE')
  }
})
