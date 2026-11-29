// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
import { test, expect, type Page } from '@playwright/test'
import fs from 'node:fs'
import path from 'node:path'
const credentials = fs.readFileSync(process.env.IDICT_CREDENTIAL_FILE!, 'utf8')
const demo = JSON.parse(fs.readFileSync(process.env.IDICT_DEMO_FILE!, 'utf8'))
const pgFile = process.env.IDICT_PG_DEMO_FILE
const pg = pgFile ? JSON.parse(fs.readFileSync(pgFile, 'utf8')) : {}
test.setTimeout(120000)
async function login(page: Page, source = demo.sourceId) {
  const session = (await (await page.request.get('/api/auth/session')).json()).data
  const response = await page.request.post('/api/auth/login', {
    headers: { 'X-Idict-CSRF': session.csrfToken },
    data: {
      loginName: credentials.match(/^idict\.bootstrap\.username=(.+)$/m)![1].trim(),
      password: credentials.match(/^idict\.bootstrap\.password=(.+)$/m)![1].trim(),
    },
  })
  expect(response.ok()).toBe(true)
  await page.goto('/admin/catalog/' + source)
  if ((await page.getByTestId('locale').getAttribute('aria-label')) === 'Switch language')
    await page.getByTestId('locale').click()
}
async function menu(page: Page, name: string) {
  await page.getByRole('button', { name: /更多操作/ }).click()
  await page.getByRole('menuitem', { name, exact: true }).click()
}
async function shot(page: Page, name: string) {
  await page.mouse.move(3, 3)
  await page.screenshot({
    path: path.join(process.env.IDICT_REPORT_ROOT!, name + '.png'),
    animations: 'disabled',
  })
}
test('retired note fields and duplicate headings are removed; export flags stay compact', async ({
  page,
}) => {
  await login(page)
  await page.locator('.directory-object').filter({ hasText: 'orders' }).click()
  await page.getByRole('tab', { name: '资料与说明', exact: true }).click()
  await expect(page.getByText('含敏感信息', { exact: true })).toHaveCount(0)
  await page
    .locator('.note-source-settings')
    .getByRole('button', { name: '编辑', exact: true })
    .click()
  await expect(page.locator('.compact-modal h3.form-section-title')).toHaveCount(0)
  await shot(page, 'polish-note-modal')
  await page.locator('.compact-modal').getByRole('button', { name: '取消', exact: true }).click()
  await menu(page, '导出')
  await expect(page.locator('.export-settings h3')).toHaveCount(0)
  await page.getByLabel('导出范围', { exact: true }).click()
  await expect(
    page
      .locator('.n-base-select-menu:visible')
      .getByText('当前分类内可导出的对象', { exact: true }),
  ).toHaveCount(0)
  await page
    .locator('.n-base-select-menu:visible')
    .getByText('指定数据源全部表和视图', { exact: true })
    .click()
  for (const size of [
    { width: 1920, height: 1080 },
    { width: 1366, height: 768 },
    { width: 1024, height: 600 },
    { width: 390, height: 844 },
  ]) {
    await page.setViewportSize(size)
    const flags = page.locator('.export-flags .n-checkbox')
    await expect(flags).toHaveCount(2)
    await flags.last().scrollIntoViewIfNeeded()
    const first = (await flags.nth(0).boundingBox())!,
      second = (await flags.nth(1).boundingBox())!
    expect(second.y - first.y - first.height).toBeGreaterThanOrEqual(6)
    expect(second.y - first.y - first.height).toBeLessThanOrEqual(10)
    await expect
      .poll(() => page.evaluate(() => document.documentElement.scrollWidth <= innerWidth))
      .toBe(true)
    await page.getByRole('button', { name: '生成文件', exact: true }).scrollIntoViewIfNeeded()
    await expect(page.getByRole('button', { name: '生成文件', exact: true })).toBeInViewport({
      ratio: 1,
    })
    await shot(page, 'polish-export-' + size.width)
  }
})
test('reading permission errors are local to the test control and clear after edits', async ({
  page,
}) => {
  await login(page)
  await page.route('**/api/datasources/' + demo.sourceId + '/sample-config/test', (route) =>
    route.fulfill({ status: 400, json: { code: 'SOURCE_CONNECTION_FAILED' } }),
  )
  await menu(page, '规则管理')
  await page.getByRole('button', { name: '样例采集', exact: true }).click()
  await page.getByRole('button', { name: '配置', exact: true }).click()
  const drawer = page.locator('.n-drawer')
  await drawer.getByText('使用独立读取账号', { exact: true }).click()
  await drawer.getByLabel('连接账号', { exact: true }).fill('synthetic-invalid-reader')
  await drawer.getByRole('button', { name: '测试读取权限', exact: true }).click()
  await expect(drawer.getByRole('alert')).toHaveCount(1)
  await expect(drawer.locator('.read-account-test [role=alert]')).toBeVisible()
  const button = (await drawer
    .getByRole('button', { name: '测试读取权限', exact: true })
    .boundingBox())!
  const error = (await drawer.getByRole('alert').boundingBox())!
  expect(error.y).toBeGreaterThanOrEqual(button.y + button.height)
  await shot(page, 'polish-reading-error')
  await drawer.getByLabel('连接账号', { exact: true }).fill('synthetic-revised-reader')
  await expect(drawer.getByRole('alert')).toHaveCount(0)
})
test('real PostgreSQL objects show generated table DDL, foreign keys, routines, trigger and sequences', async ({
  page,
}) => {
  test.skip(!pgFile, 'Requires isolated PostgreSQL fixture')
  await login(page, pg.sourceId)
  for (const [kind, name, needle] of [
    ['表', 'orders', 'CREATE TABLE'],
    ['表', 'order_items', 'GENERATED ALWAYS AS'],
    ['函数', 'fn_order_total', 'CREATE OR REPLACE FUNCTION'],
    ['存储过程', 'sp_customer_order_summary', 'CREATE OR REPLACE PROCEDURE'],
    ['触发器', 'trg_orders_updated_at', 'CREATE TRIGGER'],
    ['序列', 'seq_order_no', 'CREATE SEQUENCE'],
  ]) {
    // Match the section label directly; it remains available when collapsed.
    const section = page.locator('.directory-group[aria-label="' + kind + '"]')
    if ((await section.locator('.directory-toggle').getAttribute('aria-expanded')) === 'false')
      await section.locator('.directory-toggle').click()
    await section.locator('.directory-object').filter({ hasText: name! }).click()
    await page.getByRole('tab', { name: '结构详情', exact: true }).click()
    await expect(page.locator('.definition-code')).toBeVisible()
    await expect(page.locator('.definition-code')).toContainText(needle!)
    if (name === 'orders') {
      await expect(page.locator('.definition-origin')).toContainText('根据当前结构生成')
      await expect(page.locator('.definition-code')).toContainText('fk_orders_customer')
      for (const size of [
        { width: 1920, height: 1080 },
        { width: 1366, height: 768 },
        { width: 1024, height: 600 },
      ]) {
        await page.setViewportSize(size)
        expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(
          true,
        )
        await shot(page, 'polish-pg-table-' + size.width)
        await page.locator('.definition-code').evaluate((e) => e.scrollIntoView({ block: 'end' }))
        const ending = await page.locator('.definition-code').evaluate((e) => {
          let bottom = innerHeight
          for (let p: Element | null = e.parentElement; p; p = p.parentElement) {
            if (/auto|scroll|hidden|clip/.test(getComputedStyle(p).overflowY))
              bottom = Math.min(bottom, p.getBoundingClientRect().bottom)
          }
          return { end: e.getBoundingClientRect().bottom, bottom }
        })
        expect(ending.end).toBeLessThanOrEqual(ending.bottom + 2)
        await page.locator('.definition-code').evaluate((e) => e.scrollIntoView({ block: 'start' }))
      }
      await page.setViewportSize({ width: 1440, height: 900 })
      await page.getByRole('tab', { name: '约束', exact: true }).click()
      await expect(page.getByRole('row').filter({ hasText: 'fk_orders_customer' })).toBeVisible()
      await shot(page, 'polish-pg-foreign-key')
    } else await shot(page, 'polish-pg-' + name)
  }
})
