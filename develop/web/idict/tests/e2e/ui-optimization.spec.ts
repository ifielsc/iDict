// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
import { test, expect, type Page } from '@playwright/test'
import fs from 'node:fs'
import path from 'node:path'
import type { ObjectDetail } from '../../src/modules/catalog/model/contracts'
const root = process.env.IDICT_UI_FIXTURE_ROOT
test.skip(!root, 'Requires registered UI optimization synthetic fixtures')
const fixture = root ? JSON.parse(fs.readFileSync(path.join(root, 'preview.json'), 'utf8')) : null
const credentials = fs.readFileSync(process.env.IDICT_CREDENTIAL_FILE!, 'utf8')
const admin = credentials.match(/^idict\.bootstrap\.username=(.+)$/m)![1].trim()
const secret = credentials.match(/^idict\.bootstrap\.password=(.+)$/m)![1].trim()
const reports = process.env.IDICT_REPORT_ROOT!
async function login(page: Page, reader = false) {
  const props = reader ? fs.readFileSync(path.join(root!, 'secrets/reader.properties'), 'utf8') : ''
  await page.goto('/login')
  await page.getByLabel('登录名', { exact: true }).fill(reader ? 'ui_reader' : admin)
  await page
    .getByLabel('密码', { exact: true })
    .fill(reader ? props.match(/^password=(.+)$/m)![1].trim() : secret)
  await page.getByRole('button', { name: '登录', exact: true }).click()
  await expect(page).toHaveURL(reader ? /\/portal$/ : /\/admin$/)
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
  return (await response.json()).data
}
async function openOrders(page: Page) {
  await page.goto('/admin/catalog/' + fixture.sources[0].id)
  await page.locator('.catalog-stage').getByRole('button', { name: 'orders', exact: true }).click()
  await expect(page.getByRole('heading', { name: 'orders', exact: true })).toBeVisible()
}
async function edit(page: Page, field: string, value: string) {
  const row = page
    .locator('.field-table tbody tr')
    .filter({ has: page.getByRole('cell', { name: field, exact: true }) })
  await row.locator('.cell-editor').first().click()
  await page.getByLabel(field + ' 字段中文名', { exact: true }).fill(value)
}
async function restore(page: Page, id: string, names: string[]) {
  const detail = await api<ObjectDetail>(page, '/catalog/objects/' + id)
  for (const name of names) {
    const note = detail.columnNotes[name]!
    await api(page, '/catalog/objects/' + id + '/columns/' + note.columnKey + '/note', 'PUT', {
      commentMode: 'INHERIT',
      commentOverride: null,
      description: note.description,
      updateFrequency: null,
      businessUpdatedAt: null,
      revision: note.revision,
    })
  }
}
test('field pairs preserve drafts, handle partial failure and real revision conflicts', async ({
  page,
}) => {
  test.setTimeout(60000)
  await login(page)
  const id = fixture.sources[0].objects[0].id
  await restore(page, id, ['currency', 'order_id', 'amount'])
  await openOrders(page)
  for (const [locale, theme] of [
    ['zh', 'light'],
    ['zh', 'dark'],
    ['en', 'dark'],
    ['en', 'light'],
  ] as const) {
    await page.setViewportSize({ width: theme === 'dark' ? 1366 : 1440, height: 900 })
    const en = (await page.getByTestId('locale').getAttribute('aria-label')) === 'Switch language'
    if (en !== (locale === 'en')) await page.getByTestId('locale').click()
    const dark = (await page.locator('html').getAttribute('data-theme')) === 'dark'
    if (dark !== (theme === 'dark')) await page.getByTestId('theme').click()
    await page.screenshot({
      path: path.join(reports, `admin-${locale}-${theme}.png`),
      fullPage: true,
      animations: 'disabled',
    })
  }
  await page.setViewportSize({ width: 390, height: 900 })
  await page.screenshot({
    path: path.join(reports, 'admin-en-light-390.png'),
    fullPage: true,
    animations: 'disabled',
  })
  await page.setViewportSize({ width: 1440, height: 900 })
  await page.getByTestId('locale').click()
  const detail = await api<ObjectDetail>(page, '/catalog/objects/' + id)
  await edit(page, 'currency', '结算币种')
  const input = page.getByLabel('currency 字段中文名', { exact: true })
  await input.focus()
  await page.getByTestId('locale').click()
  await expect(page.getByLabel('currency Chinese field name', { exact: true })).toBeFocused()
  await page.getByTestId('theme').click()
  await expect(page.getByLabel('currency Chinese field name', { exact: true })).toHaveValue(
    '结算币种',
  )
  await page.getByTestId('locale').click()
  await page.getByTestId('theme').click()
  await page.getByRole('button', { name: '← 返回列表', exact: true }).click()
  await page.getByRole('button', { name: '继续编辑', exact: true }).click()
  await edit(page, 'order_id', '订单编号草稿')
  await edit(page, 'amount', '金额草稿')
  const attempts: string[] = []
  let failed = false,
    conflicted = false
  await page.route('**/api/catalog/objects/' + id + '/columns/*/note', async (route) => {
    const key = route.request().url().split('/').at(-2)!
    attempts.push(key)
    if (key === detail.columnNotes.amount!.columnKey && !failed) {
      failed = true
      await route.fulfill({
        status: 400,
        contentType: 'application/json',
        body: JSON.stringify({ code: 'BAD_REQUEST' }),
      })
    } else {
      if (key === detail.columnNotes.order_id!.columnKey && !conflicted) {
        conflicted = true
        const body = route.request().postDataJSON()
        await api(page, '/catalog/objects/' + id + '/columns/' + key + '/note', 'PUT', {
          ...body,
          fieldLabel: '服务器当前编号',
        })
      }
      await route.continue()
    }
  })
  try {
    await page.getByRole('button', { name: '保存 3 项', exact: true }).click()
    await expect(page.getByRole('button', { name: '保存 2 项', exact: true })).toBeVisible()
    await expect(page.getByText('服务器当前值: 服务器当前编号', { exact: false })).toBeVisible()
    expect(attempts.filter((k) => k === detail.columnNotes.currency!.columnKey)).toHaveLength(1)
    await page.screenshot({
      path: path.join(reports, 'fields-partial-conflict.png'),
      fullPage: true,
    })
    await page.getByRole('button', { name: '保留草稿继续编辑', exact: true }).click()
    await page.getByRole('button', { name: '保存 2 项', exact: true }).click()
    await expect(page.locator('.field-save-bar')).toHaveCount(0)
    expect(attempts.filter((k) => k === detail.columnNotes.currency!.columnKey)).toHaveLength(1)
    const saved = await api<ObjectDetail>(page, '/catalog/objects/' + id)
    expect(saved.columnNotes.currency!.fieldLabel).toBe('结算币种')
    expect(saved.columnNotes.currency!.fieldRemark).toBe('USD;CNY;CAD')
    expect(saved.columnNotes.order_id!.fieldLabel).toBe('订单编号草稿')
    await edit(page, 'currency', '')
    await page.getByLabel('currency 备注', { exact: true }).fill('')
    await page.getByRole('button', { name: '保存 1 项', exact: true }).click()
    await expect(page.locator('.field-save-bar')).toHaveCount(0)
    const empty = await api<ObjectDetail>(page, '/catalog/objects/' + id)
    expect([
      empty.columnNotes.currency!.fieldLabel,
      empty.columnNotes.currency!.fieldRemark,
    ]).toEqual(['', ''])
  } finally {
    await page.unroute('**/api/catalog/objects/' + id + '/columns/*/note')
    await restore(page, id, ['currency', 'order_id', 'amount'])
  }
})
test('authorization failure clears restricted drafts and stops later saves', async ({ page }) => {
  await login(page)
  await openOrders(page)
  await edit(page, 'currency', '撤权草稿')
  await edit(page, 'amount', '不应提交')
  let requests = 0
  await page.route('**/api/catalog/objects/*/columns/*/note', async (route) => {
    requests++
    await route.fulfill({
      status: 403,
      contentType: 'application/json',
      body: JSON.stringify({ code: 'FORBIDDEN' }),
    })
  })
  await page.getByRole('button', { name: '保存 2 项', exact: true }).click()
  await expect(page.locator('.field-save-bar')).toHaveCount(0)
  expect(requests).toBe(1)
  await expect(page.getByText('撤权草稿', { exact: true })).toHaveCount(0)
})
test('reader sees split columns across language, theme and narrow layouts without editing', async ({
  page,
}) => {
  await login(page, true)
  await page.getByLabel('搜索', { exact: true }).fill('USD;CNY')
  await page.getByRole('button', { name: '搜索', exact: true }).click()
  await expect(page.getByText('共 12 条记录', { exact: true })).toBeVisible()
  const sourceRow = page
    .getByRole('row')
    .filter({ has: page.getByRole('button', { name: 'orders', exact: true }) })
    .filter({ hasText: fixture.sources[0].name })
  await sourceRow.getByRole('button', { name: 'orders', exact: true }).click()
  await expect(page.getByRole('columnheader', { name: '字段中文名', exact: true })).toBeVisible()
  await expect(page.getByRole('cell', { name: 'USD;CNY;CAD', exact: true })).toBeVisible()
  await expect(page.getByRole('button', { name: '编辑资料', exact: true })).toHaveCount(0)
  for (const [width, locale, theme] of [
    [1440, 'zh', 'light'],
    [1366, 'zh', 'dark'],
    [1366, 'en', 'dark'],
    [1440, 'en', 'light'],
    [390, 'en', 'light'],
  ] as const) {
    await page.setViewportSize({ width, height: 900 })
    const en = (await page.getByTestId('locale').getAttribute('aria-label')) === 'Switch language'
    if (en !== (locale === 'en')) await page.getByTestId('locale').click()
    const dark = (await page.locator('html').getAttribute('data-theme')) === 'dark'
    if (dark !== (theme === 'dark')) await page.getByTestId('theme').click()
    await expect(page.getByRole('heading', { name: 'orders', exact: true })).toBeVisible()
    await page.screenshot({
      path: path.join(reports, `reader-${locale}-${theme}-${width}.png`),
      fullPage: true,
      animations: 'disabled',
    })
  }
  expect((await page.request.get('/api/admin/users')).status()).toBe(403)
})
test('grouped workspaces retain rule drafts and typed query parameters', async ({ page }) => {
  await login(page)
  await page.goto('/admin/catalog/' + fixture.sources[0].id)
  await page.getByRole('button', { name: '更多操作' }).click()
  await page.getByRole('menuitem', { name: '备注解析规则', exact: true }).click()
  await page.getByRole('button', { name: '解析预览', exact: true }).click()
  await expect(page.getByText('USD;CNY;CAD', { exact: true })).toBeVisible()
  await page.getByRole('tab', { name: '分类规则', exact: true }).click()
  await page
    .getByRole('row')
    .filter({ hasText: '订单名称规则' })
    .getByRole('button', { name: '编辑', exact: true })
    .click()
  await page.getByLabel('值', { exact: true }).fill('payment')
  await page.getByRole('button', { name: '浏览字典', exact: true }).click()
  await page.getByRole('button', { name: '更多操作' }).click()
  await page.getByRole('menuitem', { name: '分类规则', exact: true }).click()
  await expect(page.getByLabel('值', { exact: true })).toHaveValue('payment')
  await page.getByRole('button', { name: '取消', exact: true }).click()
  await page.getByRole('button', { name: '放弃修改', exact: true }).click()
  await page.getByRole('button', { name: '更多操作' }).click()
  await page.getByRole('menuitem', { name: '简单调度', exact: true }).click()
  await page.getByRole('button', { name: '编辑', exact: true }).click()
  await page.getByRole('button', { name: '预览未来五次', exact: true }).click()
  await expect(page.locator('ol li')).toHaveCount(5)
  await page.getByRole('dialog').getByRole('button', { name: '取消', exact: true }).click()
  await page.getByRole('button', { name: '更多操作' }).click()
  await page.getByRole('menuitem', { name: '受控查询', exact: true }).click()
  await page.getByLabel('只读 SQL', { exact: true }).fill('SELECT ? AS currency')
  await page.getByRole('button', { name: '＋ 添加参数', exact: true }).click()
  await page.getByLabel('值 1', { exact: true }).fill('CNY')
  let payload: unknown
  await page.route('**/api/datasources/*/queries', async (route) => {
    payload = route.request().postDataJSON()
    await route.fulfill({
      contentType: 'application/json',
      body: JSON.stringify({
        data: {
          columns: [{ name: 'currency', type: 'STRING' }],
          rows: [],
          truncated: false,
          truncationReason: null,
          elapsedMillis: 2,
        },
      }),
    })
  })
  await page.getByRole('button', { name: '运行查询', exact: true }).click()
  await expect(page.getByText('查询成功，返回 0 行', { exact: true })).toBeVisible()
  expect(payload).toMatchObject({
    parameters: [{ type: 'STRING', value: 'CNY' }],
    maxRows: 100,
    timeoutSeconds: 10,
  })
  await page.screenshot({ path: path.join(reports, 'query-typed-parameters.png'), fullPage: true })
})

test('live permission revocation removes an open reader object', async ({ page, request }) => {
  await login(page, true)
  const row = page
    .getByRole('row')
    .filter({ has: page.getByRole('button', { name: 'orders', exact: true }) })
    .filter({ hasText: fixture.sources[0].name })
  await row.getByRole('button', { name: 'orders', exact: true }).click()
  await expect(page.getByRole('cell', { name: 'USD;CNY;CAD', exact: true })).toBeVisible()
  const anonymous = (await (await request.get('/api/auth/session')).json()).data
  const session = (
    await (
      await request.post('/api/auth/login', {
        data: { loginName: admin, password: secret },
        headers: { 'X-Idict-CSRF': anonymous.csrfToken },
      })
    ).json()
  ).data
  const endpoint = '/api/admin/roles/' + fixture.roleId + '/grants'
  const grants = (await (await request.get(endpoint)).json()).data as {
    id: string
    sourceId: string
    action: string
    revision: string
  }[]
  const grant = grants.find(
    (g) => g.sourceId === fixture.sources[0].id && g.action === 'RESOURCE_READ',
  )!
  const headers = { 'X-Idict-CSRF': session.csrfToken }
  let removed = false
  try {
    expect(
      (
        await request.delete(
          endpoint + '/' + grant.id + '?revision=' + encodeURIComponent(grant.revision),
          { headers },
        )
      ).ok(),
    ).toBeTruthy()
    removed = true
    await expect(page.locator('.field-table')).toHaveCount(0, { timeout: 10000 })
    await expect(page.getByRole('heading', { name: 'orders', exact: true })).toHaveCount(0)
    const objects = await api<{ total: number }>(
      page,
      '/catalog/search?sourceId=' + fixture.sources[0].id,
    )
    expect(objects.total).toBe(0)
  } finally {
    if (removed)
      expect(
        (
          await request.post(endpoint, {
            headers,
            data: {
              action: 'RESOURCE_READ',
              effect: 'ALLOW',
              scopeType: 'DATASOURCE',
              sourceId: fixture.sources[0].id,
              schemaKey: null,
              resourceKey: null,
            },
          })
        ).ok(),
      ).toBeTruthy()
  }
})

test('export creation exposes a positive task ID and a downloadable file', async ({ page }) => {
  await login(page)
  await page.goto('/admin/catalog/' + fixture.sources[0].id)
  await page.getByRole('button', { name: '更多操作' }).click()
  await page.getByRole('menuitem', { name: '导出', exact: true }).click()
  const created = page.waitForResponse(
    (r) => r.url().endsWith('/api/exports') && r.request().method() === 'POST',
  )
  await page.getByRole('button', { name: '生成文件', exact: true }).click()
  const response = await created
  expect(response.status()).toBe(201)
  const job = (await response.json()).data
  expect(Number(job.id)).toBeGreaterThan(0)
  const row = page
    .getByRole('row')
    .filter({ has: page.getByRole('button', { name: '下载', exact: true }) })
    .first()
  await expect(row).toContainText('已完成')
  const download = page.waitForEvent('download')
  await row.getByRole('button', { name: '下载', exact: true }).click()
  await (await download).saveAs(path.join(reports, 'browser-export.xlsx'))
  expect(fs.statSync(path.join(reports, 'browser-export.xlsx')).size).toBeGreaterThan(1000)
})
