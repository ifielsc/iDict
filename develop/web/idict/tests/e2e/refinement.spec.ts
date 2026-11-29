// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
import { test, expect, type Page } from '@playwright/test'
import fs from 'node:fs'
import path from 'node:path'
const demoFile = process.env.IDICT_DEMO_FILE
test.use({ actionTimeout: 15000 })
test.skip(!demoFile, 'Requires the registered independent demonstration environment')
const demo = demoFile ? JSON.parse(fs.readFileSync(demoFile, 'utf8')) : {}
const credentials = process.env.IDICT_CREDENTIAL_FILE
  ? fs.readFileSync(process.env.IDICT_CREDENTIAL_FILE, 'utf8')
  : ''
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
async function login(page: Page) {
  await api(page, '/auth/login', 'POST', {
    loginName: credentials.match(/^idict\.bootstrap\.username=(.+)$/m)![1].trim(),
    password: credentials.match(/^idict\.bootstrap\.password=(.+)$/m)![1].trim(),
  })
  await page.goto('/admin/catalog/' + demo.sourceId)
  if ((await page.getByTestId('locale').getAttribute('aria-label')) === 'Switch language')
    await page.getByTestId('locale').click()
}
async function menu(page: Page, name: string) {
  await page.getByRole('button', { name: /更多操作/ }).click()
  await page.getByRole('menuitem', { name, exact: true }).click()
}
async function screenshot(page: Page, name: string) {
  await page.mouse.move(10, 990)
  await expect(page.locator('.n-spin-content--spinning')).toHaveCount(0)
  await page.screenshot({
    path: path.join(process.env.IDICT_REPORT_ROOT!, name + '.png'),
    fullPage: true,
    animations: 'disabled',
  })
}
test('compact dictionary, populated samples and unified rules preserve browsing context', async ({
  page,
}) => {
  test.setTimeout(120000)
  const errors: string[] = []
  page.on('pageerror', (error) => errors.push(error.message))
  await login(page)
  await expect(page.getByRole('heading', { name: '数据对象', exact: true })).toHaveCount(0)
  await expect(
    page.locator('.catalog-context-actions').getByRole('button', { name: '同步记录', exact: true }),
  ).toHaveCount(0)
  await expect(page.getByRole('checkbox')).toHaveCount(0)
  await page.locator('.directory-object').filter({ hasText: 'orders' }).click()
  await expect(page.locator('.object-heading h2')).toHaveText('orders')
  await expect(page.getByRole('button', { name: '更多结构列', exact: true })).toHaveCount(0)
  await expect(page.locator('.field-toolbar')).toHaveCount(0)
  await screenshot(page, 'fields')
  await page.getByRole('tab', { name: '资料与说明', exact: true }).click()
  await expect(page.getByRole('heading', { name: '业务资料' })).toBeVisible()
  await expect(page.getByRole('heading', { name: '业务说明', exact: true })).toBeVisible()
  await expect(page.locator('.note-source-settings')).toHaveJSProperty('tagName', 'SECTION')
  await screenshot(page, 'notes')
  await page.getByRole('tab', { name: '当前样例', exact: true }).click()
  await expect(page.locator('.typed-result .n-data-table-tbody tr')).toHaveCount(8)
  await expect(page.getByText('当前样例可用', { exact: true })).toBeVisible()
  await screenshot(page, 'samples')
  await expect(page.getByRole('tab', { name: '样例对象映射', exact: true })).toHaveCount(0)
  await menu(page, '规则管理')
  await expect(page.locator('.catalog-explorer')).toBeHidden()
  await page.getByRole('button', { name: '样例采集', exact: true }).click()
  await expect(page.getByText('使用结构读取账号', { exact: true }).first()).toBeVisible()
  await page
    .getByRole('row')
    .filter({ hasText: '订单样例 / Orders' })
    .getByRole('button', { name: '编辑', exact: true })
    .click()
  await expect(page.locator('.sample-action-editor')).toBeVisible()
  await expect(page.locator('.sample-rule-editor textarea')).toHaveCount(0)
  await screenshot(page, 'rules')
  await page.locator('.n-drawer').getByRole('button', { name: '取消', exact: true }).last().click()
  await page.getByRole('button', { name: '返回当前结构', exact: true }).click()
  await expect(page.locator('.object-heading h2')).toHaveText('orders')
  await page.getByTestId('locale').click()
  await page.getByTestId('theme').click()
  await expect(page.getByRole('button', { name: 'Back to sources', exact: true })).toBeVisible()
  await screenshot(page, 'english-dark')
  await page.setViewportSize({ width: 390, height: 844 })
  await page.getByRole('button', { name: 'Hide directory', exact: true }).click()
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(
    true,
  )
  await screenshot(page, 'mobile')
  await page.getByTestId('locale').click()
  await page.getByTestId('theme').click()
  expect(errors).toEqual([])
})

test('export selects only inside export page and downloads a complete source package', async ({
  page,
}) => {
  test.setTimeout(120000)
  await login(page)
  await menu(page, '导出')
  await expect(page.getByText('将导出 1 个数据源中的 3 个对象')).toBeVisible()
  await page.getByLabel('导出范围', { exact: true }).click()
  await page.locator('.n-base-select-menu').getByText('指定表和视图', { exact: true }).click()
  await expect(page.locator('.export-picker .n-data-table-tbody tr')).toHaveCount(3)
  const orderRow = page
    .locator('.export-picker')
    .getByRole('row')
    .filter({ hasText: /orders/ })
  await orderRow.getByRole('checkbox').check()
  await expect(page.getByText('已选 1 个对象（跨页保留）')).toBeVisible()
  await page.locator('.export-picker').getByLabel('搜索', { exact: true }).fill('customers')
  await expect(page.locator('.export-picker .n-data-table-tbody tr')).toHaveCount(1)
  await page.locator('.export-picker .n-data-table-tbody').getByRole('checkbox').check()
  await expect(page.getByText('已选 2 个对象（跨页保留）')).toBeVisible()
  await page.locator('.export-picker').getByLabel('搜索', { exact: true }).fill('orders')
  await expect(
    page.locator('.export-picker .n-data-table-tbody').getByRole('checkbox'),
  ).toBeChecked()
  await page.getByRole('button', { name: '清空选择', exact: true }).click()
  await expect(page.getByRole('button', { name: '生成文件', exact: true })).toBeDisabled()
  await page.getByLabel('导出范围', { exact: true }).click()
  await page
    .locator('.n-base-select-menu')
    .getByText('指定数据源全部表和视图', { exact: true })
    .click()
  await expect(page.getByText('将导出 1 个数据源中的 3 个对象')).toBeVisible()
  const response = page.waitForResponse(
    (r) => r.url().endsWith('/api/exports') && r.request().method() === 'POST',
  )
  await page.getByRole('button', { name: '生成文件', exact: true }).click()
  const job = (await (await response).json()).data
  await expect
    .poll(async () => (await api<{ status: string }>(page, '/exports/' + job.id)).status)
    .toBe('SUCCESS')
  const downloading = page.waitForEvent('download')
  await page.getByRole('button', { name: '下载', exact: true }).first().click()
  const download = await downloading
  expect(download.suggestedFilename()).toMatch(/\.zip$/)
  await download.saveAs(path.join(process.env.IDICT_REPORT_ROOT!, 'demo-export.zip'))
  await screenshot(page, 'export')
  await page.getByRole('tab', { name: '新建导出', exact: true }).click()
  await page.getByLabel('导出范围', { exact: true }).click()
  await page
    .locator('.n-base-select-menu')
    .getByText('全部字典（所有有导出权限的表和视图）', { exact: true })
    .click()
  await expect(page.locator('.export-preview strong')).toContainText('个数据源')
  await expect(page.locator('.export-preview span')).not.toHaveCount(1)
})
