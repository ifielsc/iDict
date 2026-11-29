// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
import { test, expect, type Page, type Locator } from '@playwright/test'
import fs from 'node:fs'
import path from 'node:path'
import type { ObjectDetail, ObjectSummary } from '../../src/modules/catalog/model/contracts'
import type { Page as PageResult } from '../../src/shared/api/http'
const fixtureRoot = process.env.IDICT_FIXTURE_ROOT
test.skip(!fixtureRoot, 'Requires registered synthetic source fixtures')
const reports = process.env.IDICT_REPORT_ROOT!
const properties = fs.readFileSync(process.env.IDICT_CREDENTIAL_FILE!, 'utf8')
const password = properties.match(/^idict\.bootstrap\.password=(.+)$/m)![1].trim()
const sourceSecrets = fixtureRoot
  ? JSON.parse(fs.readFileSync(path.join(fixtureRoot, 'secrets/source-fixtures.json'), 'utf8'))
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
async function source(page: Page, name: string) {
  const s = await api<{ id: string }>(page, '/datasources', 'POST', {
    name,
    enabled: true,
    databaseType: 'MYSQL',
    host: '127.0.0.1',
    port: 13362,
    databaseName: 'idict_fixture',
    schemaName: 'idict_fixture',
    username: 'idict_reader',
    credentialAction: 'REPLACE',
    password: sourceSecrets.mysqlReader,
    tls: false,
  })
  const task = await api<{ taskId: string }>(page, '/datasources/' + s.id + '/sync', 'POST', {})
  await expect
    .poll(async () => (await api<{ status: string }>(page, '/task-runs/' + task.taskId)).status, {
      timeout: 30000,
    })
    .toBe('SUCCESS')
  await expect
    .poll(
      async () =>
        (await api<{ warningCode: string | null }>(page, '/task-runs/' + task.taskId)).warningCode,
      { timeout: 10000 },
    )
    .toBeNull()
  return s.id
}
async function remove(page: Page, id: string) {
  const preview = await api<{ confirmationToken: string }>(
    page,
    '/datasources/' + id + '/delete-summary',
  )
  await api(page, '/datasources/' + id, 'DELETE', { confirmationToken: preview.confirmationToken })
}
async function select(page: Page, locator: Locator, label: string) {
  await locator.click()
  await page.locator('.n-base-select-option').filter({ hasText: label }).last().click()
}
async function png(page: Page) {
  return Buffer.from(
    await page.evaluate(() => {
      const c = document.createElement('canvas')
      c.width = 320
      c.height = 160
      const context = c.getContext('2d')!
      context.fillStyle = '#087f8c'
      context.fillRect(0, 0, 320, 160)
      context.fillStyle = '#ffffff'
      context.font = '20px sans-serif'
      context.fillText('iDict · synthetic fixture', 30, 70)
      context.font = '14px sans-serif'
      context.fillText('Protected business illustration', 30, 105)
      return c.toDataURL('image/png').split(',')[1]!
    }),
    'base64',
  )
}

test('annotations, protected image, bilingual draft, categories and rule preview/apply', async ({
  page,
}) => {
  test.setTimeout(120000)
  const errors: string[] = []
  page.on('pageerror', (e) => errors.push(e.message))
  await login(page)
  const id = await source(page, 'P3 notes ' + Date.now())
  try {
    await page.goto('/admin/catalog/' + id)
    await page.getByRole('button', { name: 'orders', exact: true }).click()
    await page.getByText('人工资料', { exact: true }).click()
    await page.getByRole('button', { name: '编辑说明', exact: true }).click()
    await select(page, page.getByTestId('note-mode'), '使用人工备注')
    await page.getByLabel('使用人工备注（可留空）', { exact: true }).fill('业务检索 P3')
    await page.getByLabel('说明', { exact: true }).fill('# 订单说明\n- 合成验证资料')
    await page.getByLabel('业务更新时间', { exact: true }).fill('2026-11-06 09:10:11')
    await page.getByTestId('locale').last().click()
    await expect(page.getByLabel('Use manual remark (may be empty)', { exact: true })).toHaveValue(
      '业务检索 P3',
    )
    await page.getByTestId('theme').last().click()
    await expect(page.getByLabel('Description', { exact: true })).toHaveValue(
      '# 订单说明\n- 合成验证资料',
    )
    await page.keyboard.press('Escape')
    await expect(page.getByRole('button', { name: 'Keep editing', exact: true })).toBeVisible()
    await page.getByRole('button', { name: 'Keep editing', exact: true }).click()
    await page.getByRole('button', { name: 'Save', exact: true }).click()
    await expect(page.getByRole('button', { name: 'Edit annotation', exact: true })).toBeVisible()
    await page
      .getByLabel('Upload image', { exact: true })
      .setInputFiles({ name: 'business.png', mimeType: 'image/png', buffer: await png(page) })
    await expect(page.getByAltText('business.png')).toBeVisible()
    await page.getByRole('button', { name: 'Insert image reference', exact: true }).click()
    await page.getByRole('button', { name: 'Save', exact: true }).click()
    await expect(page.getByRole('button', { name: 'Edit annotation', exact: true })).toBeVisible()
    await expect(page.locator('.n-message')).toHaveCount(0)
    await page.screenshot({
      path: path.join(reports, 'p3-annotations-en-dark.png'),
      fullPage: true,
      animations: 'disabled',
    })
    await page.keyboard.press('Escape')
    await expect(page.getByTestId('locale')).toHaveCount(1)
    await page.getByTestId('locale').click()
    await page.getByTestId('theme').click()
    await page.getByRole('button', { name: '更多操作' }).click()
    await page.getByRole('menuitem', { name: '分类管理', exact: true }).click()
    await page.getByRole('button', { name: '新增', exact: true }).click()
    await page.getByLabel('分类名称', { exact: true }).fill('业务分类')
    await page.getByRole('button', { name: '保存', exact: true }).click()
    await expect(page.getByRole('cell', { name: '业务分类', exact: true })).toBeVisible()
    await page.getByText('分类规则', { exact: true }).click()
    await page.getByRole('button', { name: '新增', exact: true }).click()
    await page.getByLabel('规则名称', { exact: true }).fill('订单规则')
    await select(page, page.getByTestId('rule-category'), '业务分类')
    await page.getByLabel('结构化条件', { exact: true }).fill(
      JSON.stringify({
        all: [
          { field: 'NAME', operator: 'EQUALS', value: 'orders' },
          { field: 'COMMENT', operator: 'CONTAINS', value: '业务检索' },
        ],
      }),
    )
    await page.getByRole('button', { name: '保存', exact: true }).click()
    await page.getByRole('button', { name: '预览', exact: true }).click()
    await expect(page.getByRole('button', { name: '应用预览结果', exact: true })).toBeVisible()
    await expect(page.locator('.n-message')).toHaveCount(0)
    await page.screenshot({
      path: path.join(reports, 'p3-rule-preview-zh.png'),
      fullPage: true,
      animations: 'disabled',
    })
    await page.getByRole('button', { name: '应用预览结果', exact: true }).click()
    const objects = await api<PageResult<ObjectSummary>>(
      page,
      '/catalog/search?sourceId=' + id + '&keywords=' + encodeURIComponent('业务检索'),
    )
    expect(objects.total).toBe(1)
    const detail = await api<ObjectDetail>(page, '/catalog/objects/' + objects.list[0]!.id)
    expect(detail.note.businessUpdatedAt).toBe('2026-11-06 09:10:11')
    expect(detail.category.categoryId).not.toBeNull()
    expect(detail.attachments).toHaveLength(1)
    expect(errors).toEqual([])
  } finally {
    await remove(page, id)
  }
})

test('role grant UI, effective permission explanation, reader search and live revocation', async ({
  page,
  browser,
}) => {
  test.setTimeout(120000)
  await login(page)
  const suffix = Date.now().toString(),
    id = await source(page, 'P3 permissions ' + suffix)
  const role = await api<{ id: string }>(page, '/admin/roles', 'POST', {
    code: 'P3_' + suffix,
    name: 'P3 Reader ' + suffix,
    enabled: true,
  })
  const user = await api<{ id: string }>(page, '/admin/users', 'POST', {
    loginName: 'p3_' + suffix,
    password: 'Synthetic-reader-' + suffix,
    enabled: true,
    locale: 'zh-CN',
    roleIds: [role.id],
  })
  const viewer = await browser.newContext()
  const reader = await viewer.newPage()
  try {
    const objects = await api<PageResult<ObjectSummary>>(
      page,
      '/catalog/search?sourceId=' + id + '&keywords=orders',
    )
    const object = objects.list.find((o) => o.objectType === 'TABLE')!
    await api(page, '/catalog/objects/' + object.id + '/note', 'PUT', {
      commentMode: 'OVERRIDE',
      commentOverride: '只读检索 ' + suffix,
      description: '受控说明',
      updateFrequency: null,
      businessUpdatedAt: null,
      revision: null,
    })
    const session = (await (await page.request.get('/api/auth/session')).json()).data
    const upload = await page.request.post('/api/catalog/objects/' + object.id + '/attachments', {
      headers: { 'X-Idict-CSRF': session.csrfToken },
      multipart: { file: { name: 'reader.png', mimeType: 'image/png', buffer: await png(page) } },
    })
    expect(upload.status()).toBe(201)
    const attachment = (await upload.json()).data
    await page.goto('/admin/roles')
    await page
      .getByRole('row')
      .filter({ hasText: 'P3 Reader ' + suffix })
      .getByRole('button', { name: '资源权限', exact: true })
      .click()
    await page
      .locator('.n-drawer')
      .getByRole('button', { name: /添加授权/ })
      .click()
    await select(page, page.getByTestId('grant-source'), 'P3 permissions ' + suffix)
    await page.getByRole('button', { name: '保存权限', exact: true }).click()
    await expect(
      page.getByRole('cell', { name: 'P3 permissions ' + suffix + ' / 数据源', exact: true }),
    ).toBeVisible()
    await page.getByRole('tab', { name: '权限预览', exact: true }).click()
    await select(page, page.getByTestId('preview-user'), 'p3_' + suffix)
    await select(
      page,
      page.locator('.n-drawer').getByLabel('数据源', { exact: true }),
      'P3 permissions ' + suffix,
    )
    await select(page, page.getByTestId('preview-object'), 'orders')
    await page.getByRole('button', { name: '预览', exact: true }).click()
    await expect(page.getByText('允许 · 匹配允许', { exact: true })).toBeVisible()
    await expect(page.locator('.n-message')).toHaveCount(0)
    await page.screenshot({
      path: path.join(reports, 'p3-permission-preview-zh.png'),
      fullPage: true,
      animations: 'disabled',
    })
    await login(reader, 'p3_' + suffix, 'Synthetic-reader-' + suffix)
    await reader.getByLabel('搜索', { exact: true }).fill('只读检索 ' + suffix)
    await reader.getByRole('button', { name: '搜索', exact: true }).click()
    await expect(reader.getByRole('button', { name: 'orders', exact: true })).toBeVisible()
    await expect(reader.getByRole('button', { name: 'parent', exact: true })).toHaveCount(0)
    await reader.getByRole('button', { name: 'orders', exact: true }).click()
    await reader.getByText('原始定义', { exact: true }).click()
    await expect(
      reader.getByText('查看完整定义需要额外的 DDL 权限。', { exact: true }),
    ).toBeVisible()
    await reader.getByText('人工资料', { exact: true }).click()
    await expect(reader.getByAltText('reader.png')).toBeVisible()
    await expect(reader.getByRole('button', { name: '编辑说明', exact: true })).toHaveCount(0)
    await expect(reader.locator('.n-message')).toHaveCount(0)
    await reader.screenshot({
      path: path.join(reports, 'p3-reader-zh-light.png'),
      fullPage: true,
      animations: 'disabled',
    })
    const granted = await api<{ id: string; revision: string }[]>(
      page,
      '/admin/roles/' + role.id + '/grants',
    )
    await api(
      page,
      '/admin/roles/' + role.id + '/grants/' + granted[0]!.id + '?revision=' + granted[0]!.revision,
      'DELETE',
    )
    await expect(reader.getByAltText('reader.png')).toHaveCount(0, { timeout: 10000 })
    await expect(reader.getByRole('button', { name: 'orders', exact: true })).toHaveCount(0, {
      timeout: 10000,
    })
    expect((await reader.request.get('/api/attachments/' + attachment.id)).status()).toBe(404)
    expect((await reader.request.get('/api/catalog/objects/' + object.id)).status()).toBe(404)
  } finally {
    await viewer.close()
    await remove(page, id)
    await api(page, '/admin/users/' + user.id, 'DELETE')
    await api(page, '/admin/roles/' + role.id, 'DELETE')
  }
})
