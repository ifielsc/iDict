// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
import { test, expect, type Page } from '@playwright/test'
import fs from 'node:fs'
import path from 'node:path'
import type { ObjectDetail } from '../../src/modules/catalog/model/contracts'
import type { PortalObject } from '../../src/modules/catalog/model/portal'

test.skip(process.env.IDICT_PRODUCT_PREVIEW !== '1', 'Requires an isolated campus preview copy')
test.use({ actionTimeout: 15000 })
const sourceId = process.env.IDICT_CAMPUS_SOURCE_ID || '8'
const properties = process.env.IDICT_CREDENTIAL_FILE
  ? fs.readFileSync(process.env.IDICT_CREDENTIAL_FILE, 'utf8')
  : ''
const username = properties.match(/^idict\.bootstrap\.username=(.+)$/m)?.[1]?.trim() || ''
const password = properties.match(/^idict\.bootstrap\.password=(.+)$/m)?.[1]?.trim() || ''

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
async function signIn(page: Page) {
  await api(page, '/auth/login', 'POST', { loginName: username, password })
  await page.goto('/portal?source=' + sourceId)
  if ((await page.getByTestId('locale').getAttribute('aria-label')) === 'Switch language')
    await page.getByTestId('locale').click()
  await expect(page.locator('.portal-object-link').first()).toBeVisible()
}
async function objects(page: Page) {
  const result = await api<{ list: PortalObject[] }>(
    page,
    '/catalog/portal/search?sourceId=' + sourceId + '&pageSize=100',
  )
  expect(result.list.length).toBeGreaterThanOrEqual(5)
  return result.list.slice(0, 5)
}
function objectUrl(entry: PortalObject) {
  return '/portal?source=' + entry.summary.sourceId + '&object=' + entry.summary.resourceKey
}
async function openBySearch(page: Page, entry: PortalObject) {
  await page.locator('.portal-search .n-input__input-el').fill(entry.summary.objectName)
  await page.locator('.portal-search .n-input__input-el').press('Enter')
  await page
    .locator('.portal-object-link')
    .getByText(entry.summary.objectName, { exact: true })
    .click()
  await expect(page.locator('.portal-object-heading h1')).toHaveText(entry.summary.objectName)
}
async function screenshot(page: Page, name: string) {
  await page.mouse.move(1, 1)
  await page.screenshot({
    path: path.join(process.env.IDICT_REPORT_ROOT!, name + '.png'),
    fullPage: true,
    animations: 'disabled',
  })
}

test('browser history, stable deep links, four recent objects and logout cleanup', async ({
  page,
}) => {
  test.setTimeout(120000)
  const errors: string[] = []
  page.on('pageerror', (e) => errors.push(e.message))
  await signIn(page)
  const entries = await objects(page)
  for (const entry of entries) await openBySearch(page, entry)
  await expect(page.locator('.portal-recent button')).toHaveCount(4)
  const last = entries[4]!,
    previous = entries[3]!
  await page
    .locator('.portal-recent button')
    .filter({ hasText: previous.summary.effectiveComment || previous.summary.objectName })
    .click()
  await expect(page.locator('.portal-object-heading h1')).toHaveText(previous.summary.objectName)
  const previousUrl = page.url()
  await page.goBack()
  await expect(page.locator('.portal-object-heading h1')).toHaveText(last.summary.objectName)
  await page.goForward()
  await expect(page).toHaveURL(previousUrl)
  await expect(page.locator('.portal-object-heading h1')).toHaveText(previous.summary.objectName)
  await page.reload()
  await expect(page.locator('.portal-object-heading h1')).toHaveText(previous.summary.objectName)
  await expect(page.locator('.portal-recent button')).toHaveCount(4)
  const stored = await page.evaluate(() =>
    Object.entries(sessionStorage)
      .filter(([k]) => k.startsWith('idict:portal-recent:'))
      .map(([, v]) => JSON.parse(v)),
  )
  expect(stored).toHaveLength(1)
  expect(stored[0]).toHaveLength(4)
  for (const item of stored[0])
    expect(Object.keys(item).sort()).toEqual(['resourceKey', 'sourceId'])
  await page.getByRole('tab', { name: '样例数据', exact: true }).click()
  await expect(page).toHaveURL(/tab=sample/)
  await page.reload()
  await expect(page.getByRole('tab', { name: '样例数据', exact: true })).toHaveAttribute(
    'aria-selected',
    'true',
  )
  await page.getByRole('tab', { name: '基本信息', exact: true }).click()
  await expect(page).toHaveURL(previousUrl)
  const aligned = await page.evaluate(() => {
    const search = document.querySelector('.portal-search')!.getBoundingClientRect()
    const actions = document.querySelector('.header-actions')!.getBoundingClientRect()
    const header = document.querySelector('.workspace-header')!.getBoundingClientRect()
    const recent = document.querySelector('.portal-recent')!.getBoundingClientRect()
    return {
      delta: Math.abs(search.y + search.height / 2 - actions.y - actions.height / 2),
      height: header.height,
      gap: header.bottom - recent.bottom,
    }
  })
  expect(aligned.delta).toBeLessThanOrEqual(1)
  expect(aligned.height).toBeLessThanOrEqual(84)
  expect(aligned.gap).toBeLessThanOrEqual(9)
  await screenshot(page, 'portal-desktop-zh-light')
  await page.getByTestId('locale').click()
  await page.getByTestId('theme').click()
  await expect(page).toHaveURL(previousUrl)
  await expect(page.locator('.portal-recent')).toContainText('Recently viewed')
  await screenshot(page, 'portal-desktop-en-dark')
  await page.setViewportSize({ width: 390, height: 844 })
  await screenshot(page, 'portal-mobile-en-dark')
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
  await page.getByTestId('locale').click()
  await page.getByTestId('theme').click()
  await screenshot(page, 'portal-mobile-zh-light')
  await page.setViewportSize({ width: 1440, height: 1000 })
  await page.locator('.account-menu-button').click()
  await page.getByRole('menuitem', { name: /退出|Sign out/ }).click()
  await expect(page).toHaveURL(/\/login/)
  expect(
    await page.evaluate(() =>
      Object.keys(sessionStorage).filter((k) => k.startsWith('idict:portal-recent:')),
    ),
  ).toEqual([])
  await page.goto(objectUrl(previous))
  await expect(page).toHaveURL(/\/login\?redirect=/)
  await page.getByLabel('登录名', { exact: true }).fill(username)
  await page.getByLabel('密码', { exact: true }).fill(password)
  await page.getByRole('button', { name: '登录', exact: true }).click()
  await expect(page.locator('.portal-object-heading h1')).toHaveText(previous.summary.objectName)
  await expect(page.locator('.portal-recent button')).toHaveCount(1)
  expect(errors).toEqual([])
})

test('browser back honors query drafts and unavailable objects do not restore stale detail', async ({
  page,
}) => {
  await signIn(page)
  const entries = await objects(page)
  await openBySearch(page, entries[0]!)
  const before = page.url()
  await page.getByRole('button', { name: '查询', exact: true }).click()
  const sql = page.locator('.query-workspace textarea').first()
  await sql.fill('SELECT campus_id FROM campus_room')
  await page.goBack()
  await expect(page.getByRole('dialog').filter({ hasText: '有未保存的修改' })).toBeVisible()
  await page.getByRole('button', { name: '继续编辑', exact: true }).click()
  await expect(page.locator('.n-dialog')).toHaveCount(0)
  await expect(page).toHaveURL(before)
  await expect(sql).toHaveValue('SELECT campus_id FROM campus_room')
  await page.goBack()
  await page.getByRole('button', { name: '放弃修改', exact: true }).click()
  await expect(page.locator('.portal-object-link').first()).toBeVisible()
  await page.goto('/portal?source=' + sourceId + '&object=' + 'f'.repeat(64))
  await expect(page.locator('.portal-error-actions')).toBeVisible()
  await expect(page.locator('.portal-object-heading')).toHaveCount(0)
  await page.reload()
  await expect(page.locator('.portal-error-actions')).toBeVisible()
  await expect(page.locator('.portal-object-heading')).toHaveCount(0)
})

test('descriptive business time edits round-trip and source types remain complete', async ({
  page,
}) => {
  test.setTimeout(120000)
  await signIn(page)
  const entry = (await objects(page))[0]!
  const detail = await api<ObjectDetail>(page, '/catalog/objects/' + entry.summary.id)
  await page.goto('/admin/catalog/' + sourceId)
  await page.locator('.directory-object').filter({ hasText: entry.summary.objectName }).click()
  await page.getByRole('tab', { name: '资料与说明', exact: true }).click()
  await page.getByRole('button', { name: /编辑资料/ }).click()
  await expect(page.getByLabel('业务更新时间', { exact: true })).toHaveAttribute('maxlength', '128')
  await page.getByLabel('业务更新时间', { exact: true }).fill('截至昨日 · 校园资源每月核对')
  await page.getByRole('button', { name: '保存', exact: true }).click()
  try {
    await expect(page.locator('.business-info-grid')).toContainText('截至昨日 · 校园资源每月核对')
    await screenshot(page, 'business-update-text')
    await page.goto(objectUrl(entry))
    await expect(page.locator('.portal-object-summary')).toContainText(
      '截至昨日 · 校园资源每月核对',
    )
    const fresh = await api<ObjectDetail>(
      page,
      '/catalog/portal/sources/' + sourceId + '/objects/' + entry.summary.resourceKey,
    )
    expect(fresh.note.businessUpdatedAt).toBe('截至昨日 · 校园资源每月核对')
    for (const column of fresh.structure.columns) {
      expect(column.displayType).toBeTruthy()
      if (/^(?:n?varchar2?|n?char)$/i.test(column.rawType) && column.length && column.length > 0)
        expect(column.displayType).toContain('(')
    }
  } finally {
    const current = await api<ObjectDetail>(page, '/catalog/objects/' + entry.summary.id)
    await api(page, '/catalog/objects/' + entry.summary.id + '/note', 'PUT', {
      commentMode: detail.note.commentMode,
      commentOverride: detail.note.commentOverride,
      description: detail.note.description,
      updateFrequency: detail.note.updateFrequency,
      businessUpdatedAt: detail.note.businessUpdatedAt,
      visibleToUsers: detail.note.visibleToUsers,
      revision: current.note.revision,
    })
  }
})

test('delayed detail responses cannot replace navigation and a failed recent entry is removed', async ({
  page,
}) => {
  await signIn(page)
  const entries = await objects(page),
    first = entries[0]!,
    second = entries[1]!
  await openBySearch(page, first)
  await openBySearch(page, second)
  const routePattern =
    '**/api/catalog/portal/sources/' + sourceId + '/objects/' + first.summary.resourceKey
  await page.route(routePattern, async (route) => {
    const response = await route.fetch()
    await new Promise((resolve) => setTimeout(resolve, 500))
    await route.fulfill({ response })
  })
  const firstRecent = page
    .locator('.portal-recent button')
    .filter({ hasText: first.summary.effectiveComment || first.summary.objectName })
  const secondRecent = page
    .locator('.portal-recent button')
    .filter({ hasText: second.summary.effectiveComment || second.summary.objectName })
  const started = page.waitForRequest((request) =>
    request.url().endsWith('/objects/' + first.summary.resourceKey),
  )
  const completed = page.waitForResponse((response) =>
    response.url().endsWith('/objects/' + first.summary.resourceKey),
  )
  await firstRecent.click()
  await started
  await secondRecent.click()
  await completed
  await expect(page.locator('.portal-object-heading h1')).toHaveText(second.summary.objectName)
  await page.unroute(routePattern)
  // Simulate removal between visits; real denial and deletion paths are integration-tested.
  await page.route(routePattern, (route) =>
    route.fulfill({
      status: 404,
      contentType: 'application/json',
      body: JSON.stringify({ code: 'NOT_FOUND' }),
    }),
  )
  await firstRecent.click()
  await expect(page.locator('.portal-error-actions')).toBeVisible()
  await expect(firstRecent).toHaveCount(0)
  await expect(page.locator('.portal-object-heading')).toHaveCount(0)
})

test('DDL preflight presents converted field types and their notices', async ({ page }) => {
  await signIn(page)
  await openBySearch(page, (await objects(page))[0]!)
  await page.locator('.portal-inline-actions').getByRole('button', { name: /导出/ }).click()
  await page.getByText('DDL（SQL）', { exact: true }).click()
  await page.getByLabel('DDL 模式', { exact: true }).click()
  await page.getByText('跨库转换', { exact: true }).click()
  await page.getByLabel('目标数据库', { exact: true }).click()
  await page.getByText('ORACLE', { exact: true }).click()
  await expect(page.getByTestId('ddl-report')).toContainText('生成 1')
  const report = page.getByTestId('ddl-report')
  await expect(report).toContainText('警告 1 类')
  await report.locator('[data-severity="WARNING"] .diagnostic-group > summary').first().click()
  await expect(report).toContainText('VARCHAR2(16 CHAR)')
  await expect(report.locator('[data-severity="INFO"]')).not.toHaveAttribute('open', '')
  await screenshot(page, 'ddl-compatible-preflight')
  await page.getByText('Oracle 字符设置（高级）', { exact: true }).click()
  await page.getByLabel('字符类型策略', { exact: true }).click()
  await page.getByText('Unicode 兼容 NVARCHAR2 / NCHAR / NCLOB', { exact: true }).click()
  await expect(report).toContainText('NVARCHAR2(32)')
  await screenshot(page, 'ddl-unicode-preflight')
  await page.setViewportSize({ width: 390, height: 844 })
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
  await screenshot(page, 'ddl-mobile-unicode')
})

test('DDL request defaults, Unicode export files and invalid policies stay consistent', async ({
  page,
}) => {
  await signIn(page)
  const chosen = (await objects(page))[0]!
  const base = {
    objectIds: [chosen.summary.id],
    sourceId,
    format: 'DDL',
    locale: 'zh-CN',
    includeSamples: false,
    ddlMode: 'CONVERT',
    targetType: 'ORACLE',
    targetSchema: '',
    packageFiles: false,
  }
  for (const policy of [undefined, 'UNICODE']) {
    const request = { ...base, ...(policy ? { oracleCharacterMode: policy } : {}) }
    const preview = await api<{ ddl: { groups: unknown[]; warningCount: number } }>(
      page,
      '/exports/preview',
      'POST',
      request,
    )
    expect(preview.ddl.groups.length).toBeGreaterThan(0)
    const job = await api<{ id: string }>(page, '/exports', 'POST', request)
    await expect
      .poll(
        async () => {
          const jobs = await api<{ id: string; status: string }[]>(page, '/exports')
          return jobs.find((j) => j.id === job.id)?.status
        },
        { timeout: 20000 },
      )
      .toMatch(/^SUCCESS/)
    const response = await page.request.get('/api/exports/' + job.id + '/download')
    expect(response.status()).toBe(200)
    const sql = await response.text()
    expect(sql).toContain(policy ? 'NVARCHAR2(32)' : 'VARCHAR2(16 CHAR)')
    expect(sql.split('[TYPE_EMPTY_STRING_NULL]')).toHaveLength(2)
    expect(sql).toContain('building_code')
    expect(sql).toContain('building_name')
    fs.writeFileSync(
      path.join(process.env.IDICT_REPORT_ROOT!, 'oracle-' + (policy || 'STANDARD') + '.sql'),
      sql,
    )
  }
  const session = (await (await page.request.get('/api/auth/session')).json()).data
  for (const request of [
    { ...base, oracleCharacterMode: 'INVALID' },
    { ...base, targetType: 'MYSQL', oracleCharacterMode: 'UNICODE' },
  ]) {
    const response = await page.request.post('/api/exports/preview', {
      data: request,
      headers: { 'X-Idict-CSRF': session.csrfToken },
    })
    expect(response.status()).toBe(400)
  }
})
