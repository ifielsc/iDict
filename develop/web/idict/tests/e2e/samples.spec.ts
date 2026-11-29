// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
import { test, expect, type Page } from '@playwright/test'
import fs from 'node:fs'
import path from 'node:path'
import type { ObjectSummary, Task } from '../../src/modules/catalog/model/contracts'
import type { Sample, Schedule, TypedResult } from '../../src/modules/catalog/model/samples'
const root = process.env.IDICT_FIXTURE_ROOT
test.skip(!root, 'Requires registered source and Redis fixtures')
const credentials = fs.readFileSync(process.env.IDICT_CREDENTIAL_FILE!, 'utf8')
const password = credentials.match(/^idict\.bootstrap\.password=(.+)$/m)![1].trim()
const secrets = root
  ? JSON.parse(fs.readFileSync(path.join(root, 'secrets/source-fixtures.json'), 'utf8'))
  : {}
async function login(page: Page, name = 'administrator', secret = password) {
  await page.goto('/login')
  await page.getByLabel('登录名', { exact: true }).fill(name)
  await page.getByLabel('密码', { exact: true }).fill(secret)
  await page.getByRole('button', { name: '登录', exact: true }).click()
  await expect(page).toHaveURL(name === 'administrator' ? /\/admin$/ : /\/portal$/)
  if ((await page.getByTestId('locale').getAttribute('aria-label')) === 'Switch language')
    await page.getByTestId('locale').click()
}
async function api<T>(page: Page, url: string, method = 'GET', body?: unknown): Promise<T> {
  const session = (await (await page.request.get('/api/auth/session')).json()).data
  const response = await page.request.fetch('/api' + url, {
    method,
    data: body,
    headers: { 'X-Idict-CSRF': session.csrfToken },
  })
  expect(response.status(), method + ' ' + url).toBeLessThan(300)
  return (await response.json()).data as T
}
async function collect(page: Page, source: string, sample: boolean) {
  const task = await api<{ taskId: string }>(
    page,
    '/datasources/' + source + (sample ? '/samples/sync' : '/sync'),
    'POST',
    {},
  )
  await expect
    .poll(async () => (await api<Task>(page, '/task-runs/' + task.taskId)).status, {
      timeout: 30000,
    })
    .toBe('SUCCESS')
  return task.taskId
}
async function source(page: Page) {
  const s = await api<{ id: string }>(page, '/datasources', 'POST', {
    name: 'P4 browser ' + Date.now(),
    enabled: true,
    databaseType: 'MYSQL',
    host: '127.0.0.1',
    port: 13362,
    databaseName: 'idict_fixture',
    schemaName: 'idict_fixture',
    username: 'idict_reader',
    credentialAction: 'REPLACE',
    password: secrets.mysqlReader,
    tls: false,
  })
  await collect(page, s.id, false)
  return s.id
}
async function remove(page: Page, source: string) {
  const preview = await api<{ confirmationToken: string }>(
    page,
    '/datasources/' + source + '/delete-summary',
  )
  await api(page, '/datasources/' + source, 'DELETE', {
    confirmationToken: preview.confirmationToken,
  })
}
const action = {
  rowLimit: 20,
  columns: [],
  filters: [],
  orderBy: [],
  method: 'FIRST',
  customSql: null,
  parameters: [],
  masks: {},
}

test('sample rules, zero rows, schedules, bilingual query drafts and typed results', async ({
  page,
}) => {
  test.setTimeout(120000)
  const errors: string[] = []
  page.on('pageerror', (e) => errors.push(e.message))
  await login(page)
  const id = await source(page)
  try {
    await page.goto('/admin/catalog/' + id)
    await page.getByText('样例规则', { exact: true }).click()
    await page.getByRole('button', { name: '新增样例规则', exact: true }).click()
    await page.getByLabel('规则名称', { exact: true }).fill('P4 default')
    await page.getByTestId('locale').click()
    await expect(page.getByLabel('Rule name', { exact: true })).toHaveValue('P4 default')
    await page.getByTestId('theme').click()
    await page.getByRole('button', { name: 'Save', exact: true }).click()
    await expect(page.getByRole('button', { name: 'Edit', exact: true })).toBeVisible()
    await page.getByRole('button', { name: 'Preview rule matches', exact: true }).click()
    await expect(
      page.getByText('Rule and reading account configured', { exact: true }).first(),
    ).toBeVisible()
    await page.getByRole('button', { name: 'Collect samples', exact: true }).click()
    await expect
      .poll(
        async () =>
          (await api<{ list: Task[] }>(page, '/datasources/' + id + '/tasks')).list[0]?.status,
      )
      .toBe('SUCCESS')
    await page.getByText('Current objects', { exact: true }).click()
    await page.getByRole('button', { name: 'parent', exact: true }).click()
    await page.getByText('Current sample', { exact: true }).click()
    await expect(page.getByText('Current sample available', { exact: true })).toBeVisible()
    await expect(page.getByText(/0 rows ·/)).toBeVisible()
    await expect(page.getByText('Sample mapping', { exact: true })).toHaveCount(0)
    await page.getByText('Schedules', { exact: true }).click()
    await page.getByRole('button', { name: 'Add schedule', exact: true }).click()
    await page.getByLabel('Cron', { exact: true }).fill('0 15 3 * * *')
    await page.getByRole('button', { name: 'Preview next five runs', exact: true }).click()
    await expect(page.locator('ol li')).toHaveCount(5)
    await page.getByRole('button', { name: 'Save', exact: true }).click()
    expect(await api<Schedule[]>(page, '/datasources/' + id + '/schedules')).toHaveLength(1)
    await page.getByText('Controlled query', { exact: true }).click()
    await page
      .getByLabel('Read-only SQL', { exact: true })
      .fill('SELECT COUNT(*) AS total, ? AS exact_value FROM parent')
    await page
      .getByLabel('Bound parameters (JSON array)', { exact: true })
      .fill('[{"type":"DECIMAL","value":"12345678901234567890.123456789"}]')
    await page.getByTestId('locale').click()
    await expect(page.getByLabel('只读 SQL', { exact: true })).toHaveValue(
      'SELECT COUNT(*) AS total, ? AS exact_value FROM parent',
    )
    await page.getByRole('button', { name: '运行查询', exact: true }).click()
    await expect(
      page.locator('.typed-cell').filter({ hasText: '12345678901234567890.123456789' }),
    ).toBeVisible()
    await expect(page.locator('.n-message')).toHaveCount(0)
    await page.screenshot({
      path: path.join(process.env.IDICT_REPORT_ROOT!, 'p4-query-zh.png'),
      fullPage: true,
      animations: 'disabled',
    })
    await page.getByTestId('locale').click()
    await page.getByTestId('theme').click()
    await page.screenshot({
      path: path.join(process.env.IDICT_REPORT_ROOT!, 'p4-query-en.png'),
      fullPage: true,
      animations: 'disabled',
    })
    await page.getByTestId('locale').click()
    await page.getByLabel('只读 SQL', { exact: true }).fill('SELECT * FROM parent FOR UPDATE')
    await page.getByLabel('绑定参数（JSON 数组）', { exact: true }).fill('[]')
    await page.getByRole('button', { name: '运行查询', exact: true }).click()
    await expect(page.locator('.error-notice')).toContainText(
      '查询不符合允许的只读语法、对象或字段策略，请检查后重试。',
    )
    await page.getByRole('button', { name: '返回数据源', exact: true }).click()
    await expect(page.getByRole('button', { name: '继续编辑', exact: true })).toBeVisible()
    await page.getByRole('button', { name: '继续编辑', exact: true }).click()
    await page.getByRole('button', { name: '清空查询与结果', exact: true }).click()
    expect(errors).toEqual([])
  } finally {
    await remove(page, id)
  }
})

test('separate same-source account and Redis sample replacement through the packaged API', async ({
  page,
}) => {
  test.setTimeout(90000)
  await login(page)
  const id = await source(page)
  try {
    const objects = await api<{ list: ObjectSummary[] }>(page, '/datasources/' + id + '/objects')
    const parent = objects.list.find((o) => o.objectName === 'parent')!
    await api(page, '/datasources/' + id + '/sample-config', 'PUT', {
      accountMode: 'SEPARATE',
      storeType: 'REDIS',
      username: 'idict_reader',
      credentialAction: 'REPLACE',
      password: secrets.mysqlReader,
      sourceRevision: '1',
      revision: null,
    })
    await api(page, '/datasources/' + id + '/sample-rules', 'POST', {
      name: 'P4 same-source parent',
      priority: 1,
      enabled: true,
      condition: { field: 'NAME', operator: 'EQUALS', value: 'parent' },
      action: { ...action, masks: { display_name: 'REDACT' } },
      revision: null,
    })
    await collect(page, id, true)
    const sample = await api<Sample>(page, '/catalog/objects/' + parent.id + '/sample')
    expect(sample.status).toBe('READY')
    expect(sample.result?.rows).toHaveLength(0)
    const result = await api<TypedResult>(page, '/datasources/' + id + '/queries', 'POST', {
      requestId: crypto.randomUUID(),
      sql: 'SELECT COUNT(*) AS total FROM parent',
      parameters: [],
      maxRows: 10,
      timeoutSeconds: 5,
    })
    expect(result.rows[0]?.[0]?.value).toBe('0')
    await api(page, '/datasources/' + id + '/sample-config', 'PUT', {
      accountMode: 'INHERIT',
      sourceRevision: '1',
      storeType: 'PLATFORM',
      revision: '1',
    })
    expect((await api<Sample>(page, '/catalog/objects/' + parent.id + '/sample')).status).toBe(
      'INVALID',
    )
    await collect(page, id, true)
    expect((await api<Sample>(page, '/catalog/objects/' + parent.id + '/sample')).status).toBe(
      'READY',
    )
  } finally {
    await remove(page, id)
  }
})

test('object-only query permission enables the portal and revocation clears results', async ({
  page,
  browser,
}) => {
  test.setTimeout(90000)
  await login(page)
  const id = await source(page)
  const suffix = Date.now().toString()
  const role = await api<{ id: string }>(page, '/admin/roles', 'POST', {
    code: 'P4_QUERY_' + suffix,
    name: 'P4 query reader',
    enabled: true,
    revision: null,
  })
  const objects = await api<{ list: ObjectSummary[] }>(page, '/datasources/' + id + '/objects')
  const parent = objects.list.find((o) => o.objectName === 'parent')!
  for (const name of ['RESOURCE_READ', 'QUERY_EXECUTE'])
    await api(page, '/admin/roles/' + role.id + '/grants', 'POST', {
      action: name,
      effect: 'ALLOW',
      scopeType: 'OBJECT',
      sourceId: id,
      schemaKey: null,
      resourceKey: parent.resourceKey,
      revision: null,
    })
  const user = await api<{ id: string }>(page, '/admin/users', 'POST', {
    loginName: 'p4_query_' + suffix,
    password: 'P4-only-' + suffix,
    enabled: true,
    locale: 'zh-CN',
    roleIds: [role.id],
    revision: null,
  })
  const context = await browser.newContext(),
    viewer = await context.newPage()
  try {
    await login(viewer, 'p4_query_' + suffix, 'P4-only-' + suffix)
    await viewer.locator('.portal-source-picker').click()
    await viewer.locator('.n-base-select-option').filter({ hasText: 'P4 browser' }).click()
    await viewer.getByText('受控查询', { exact: true }).click()
    await viewer
      .getByLabel('只读 SQL', { exact: true })
      .fill('SELECT COUNT(*) AS total FROM parent')
    await viewer.getByRole('button', { name: '运行查询', exact: true }).click()
    await expect(viewer.getByText(/1 行 ·/)).toBeVisible()
    const grants = await api<{ id: string; revision: string; action: string }[]>(
      page,
      '/admin/roles/' + role.id + '/grants',
    )
    const query = grants.find((g) => g.action === 'QUERY_EXECUTE')!
    await api(
      page,
      '/admin/roles/' + role.id + '/grants/' + query.id + '?revision=' + query.revision,
      'DELETE',
    )
    await expect(viewer.getByText('受控查询', { exact: true })).toHaveCount(0, { timeout: 10000 })
    await expect(viewer.locator('.typed-cell')).toHaveCount(0)
  } finally {
    await context.close()
    await remove(page, id)
    await api(page, '/admin/users/' + user.id, 'DELETE')
    await api(page, '/admin/roles/' + role.id, 'DELETE')
  }
})
