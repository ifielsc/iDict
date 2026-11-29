// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
import { test, expect, type Page, type Locator } from '@playwright/test'
import fs from 'node:fs'
import path from 'node:path'
import type { ObjectDetail } from '../../src/modules/catalog/model/contracts'
import type { Sample } from '../../src/modules/catalog/model/samples'

const demoFile = process.env.IDICT_DEMO_FILE
test.skip(!demoFile, 'Requires the isolated demonstration environment')
const demo = demoFile ? JSON.parse(fs.readFileSync(demoFile, 'utf8')) : {}
const credentials = process.env.IDICT_CREDENTIAL_FILE
  ? fs.readFileSync(process.env.IDICT_CREDENTIAL_FILE, 'utf8')
  : ''
test.use({ actionTimeout: 10000 })
test.setTimeout(90000)
async function login(page: Page) {
  const session = (await (await page.request.get('/api/auth/session')).json()).data
  const response = await page.request.post('/api/auth/login', {
    headers: { 'X-Idict-CSRF': session.csrfToken },
    data: {
      loginName: credentials.match(/^idict\.bootstrap\.username=(.+)$/m)![1].trim(),
      password: credentials.match(/^idict\.bootstrap\.password=(.+)$/m)![1].trim(),
    },
  })
  expect(response.ok()).toBe(true)
  await page.goto('/admin/catalog/' + demo.sourceId)
  if ((await page.getByTestId('locale').getAttribute('aria-label')) === 'Switch language')
    await page.getByTestId('locale').click()
}
async function menu(page: Page, name: string) {
  await page.getByRole('button', { name: /更多操作/ }).click()
  await page.getByRole('menuitem', { name, exact: true }).click()
}
async function singleScroll(locator: Locator) {
  expect(
    await locator.evaluate((e) => {
      let count = 0
      for (let p: Element | null = e; p; p = p.parentElement) {
        if (
          /auto|scroll/.test(getComputedStyle(p).overflowY) &&
          p.scrollHeight > p.clientHeight + 2
        )
          count++
      }
      return count
    }),
  ).toBe(1)
}
async function fits(page: Page) {
  expect(
    await page.evaluate(() => ({
      width: document.documentElement.scrollWidth - innerWidth,
      height: document.documentElement.scrollHeight - innerHeight,
    })),
  ).toEqual({ width: 0, height: 0 })
}
async function shot(page: Page, name: string) {
  await expect(page.locator('.n-spin-content--spinning')).toHaveCount(0)
  await page.mouse.move(210, 70)
  await page.screenshot({
    path: path.join(process.env.IDICT_REPORT_ROOT!, name + '.png'),
    animations: 'disabled',
  })
}

test('long fields and samples have one scroll owner; editing and drawers stay in the viewport', async ({
  page,
}) => {
  const errors: string[] = []
  page.on('pageerror', (e) => errors.push(e.message))
  await login(page)
  // Expand a read response only to exercise overflow; these synthetic fields are never saved.
  await page.route('**/api/catalog/objects/' + demo.objects.orders, async (route) => {
    const response = await route.fetch()
    const payload = (await response.json()) as { data: ObjectDetail }
    const original = payload.data.structure.columns[0]!
    const note = payload.data.columnNotes[original.name]!
    payload.data.structure.columns = Array.from({ length: 80 }, (_, i) => ({
      ...original,
      name: 'fixture_' + i,
    }))
    payload.data.columnNotes = Object.fromEntries(
      payload.data.structure.columns.map((c) => [c.name, { ...note }]),
    )
    await route.fulfill({ response, json: payload })
  })
  await page.locator('.directory-object').filter({ hasText: 'orders' }).click()
  await expect(page.locator('.field-table tbody tr')).toHaveCount(80)
  await singleScroll(page.locator('.field-table tbody tr').first())
  await page.locator('.field-table tbody tr').first().locator('.cell-editor').last().click()
  await expect(page.getByText('源备注参考', { exact: true })).toHaveCount(0)
  await page.locator('.field-table textarea').fill('布局测试草稿')
  await expect(page.locator('.field-save-bar button').last()).toBeInViewport()
  await singleScroll(page.locator('.field-table tbody tr').first())
  await fits(page)
  await page.setViewportSize({ width: 1366, height: 768 })
  await singleScroll(page.locator('.field-table tbody tr').first())
  await fits(page)
  await shot(page, 'long-fields')
  await page.getByRole('button', { name: '取消修改', exact: true }).click()
  await page.getByRole('button', { name: '放弃修改', exact: true }).click()
  await page.unroute('**/api/catalog/objects/' + demo.objects.orders)
  await page.reload()
  await page.locator('.directory-object').filter({ hasText: 'orders' }).click()
  await page
    .locator('.field-table tbody tr')
    .first()
    .getByRole('button', { name: '详情', exact: true })
    .click()
  await expect(page.locator('.field-descriptions')).toBeVisible()
  await expect(page.locator('.field-descriptions .n-descriptions-table-header').first()).toHaveCSS(
    'width',
    '108px',
  )
  await page.locator('.n-drawer').getByRole('button', { name: '编辑资料', exact: true }).click()
  await expect(page.locator('.n-drawer .notes-edit-form')).toBeVisible()
  await shot(page, 'field-drawer')
  await page.locator('.n-drawer').getByRole('button', { name: '取消', exact: true }).click()
  await page.getByRole('tab', { name: '资料与说明', exact: true }).click()
  await page.getByRole('button', { name: '✎ 编辑资料', exact: true }).click()
  const modal = page.locator('.compact-modal')
  await expect(modal).toBeVisible()
  await modal.getByLabel('业务更新频率', { exact: true }).fill('临时草稿')
  await modal.getByRole('button', { name: '取消', exact: true }).click()
  await expect(page.locator('.n-dialog')).toHaveCount(1)
  await page.getByRole('button', { name: '继续编辑', exact: true }).click()
  await expect(modal.getByLabel('业务更新频率', { exact: true })).toHaveValue('临时草稿')
  await modal.getByRole('button', { name: '取消', exact: true }).click()
  await page.getByRole('button', { name: '放弃修改', exact: true }).click()
  await page.getByRole('button', { name: '编辑业务说明', exact: true }).click()
  await expect(page.locator('.n-drawer')).toHaveCSS('width', '680px')
  await page.locator('.n-drawer').getByRole('button', { name: '取消', exact: true }).click()
  await page.route('**/api/catalog/objects/' + demo.objects.orders + '/sample', async (route) => {
    const response = await route.fetch()
    const payload = (await response.json()) as { data: Sample }
    payload.data.result!.rows = Array.from({ length: 120 }, () => payload.data.result!.rows[0]!)
    await route.fulfill({ response, json: payload })
  })
  await page.getByRole('tab', { name: '当前样例', exact: true }).click()
  await expect(page.locator('.typed-result tbody tr')).toHaveCount(120)
  await singleScroll(page.locator('.typed-result tbody tr').first())
  expect((await page.locator('.typed-result th').first().boundingBox())!.width).toBeLessThan(46)
  await fits(page)
  await shot(page, 'long-samples')
  expect(errors).toEqual([])
})

test('rules, previews, schedules and history use bounded consistent editing surfaces', async ({
  page,
}) => {
  await login(page)
  await menu(page, '规则管理')
  await page.getByRole('button', { name: '新增', exact: true }).click()
  await expect(page.locator('.compact-modal')).toHaveCSS('width', '480px')
  await page.locator('.compact-modal').getByRole('button', { name: '取消', exact: true }).click()
  await page.getByRole('button', { name: '分类规则', exact: true }).click()
  await shot(page, 'category-rules')
  await page.getByRole('button', { name: '备注解析', exact: true }).click()
  await page.getByRole('button', { name: '解析预览', exact: true }).click()
  await expect(page.locator('.compact-modal')).toHaveCSS('width', '640px')
  await page.locator('.compact-modal').getByRole('button', { name: '关闭', exact: true }).click()
  await page.getByRole('button', { name: '样例采集', exact: true }).click()
  await expect(page.locator('.sample-rule-list tbody tr')).toHaveCount(3)
  await page.getByRole('button', { name: '预览规则命中', exact: true }).click()
  await expect(page.locator('.preview-modal tbody tr')).toHaveCount(3)
  await shot(page, 'sample-preview')
  await page.locator('.preview-modal').getByRole('button', { name: '关闭', exact: true }).click()
  await page
    .getByRole('row')
    .filter({ hasText: '订单样例 / Orders' })
    .getByRole('button', { name: '编辑', exact: true })
    .click()
  await expect(page.locator('.n-drawer')).toHaveCSS('width', '600px')
  expect((await page.locator('.n-drawer').boundingBox())!.height).toBe(944)
  await shot(page, 'sample-rule-drawer')
  await page.locator('.n-drawer').getByRole('button', { name: '取消', exact: true }).click()
  await page.getByRole('button', { name: '配置', exact: true }).click()
  await expect(page.locator('.n-drawer .form-grid')).toBeVisible()
  await shot(page, 'sample-config')
  await page.locator('.n-drawer').getByRole('button', { name: '取消', exact: true }).click()
  await menu(page, '调度管理')
  await expect(page.locator('.schedule-types [role=tab]')).toHaveCount(2)
  await page.getByRole('button', { name: '预览未来五次', exact: true }).click()
  await expect(page.locator('.execution-times li')).toHaveCount(5)
  await menu(page, '同步记录')
  await expect(page.locator('.catalog-panels-card th').last()).toHaveClass(/fixed-right/)
  await page
    .getByRole('button', { name: '差异日志', exact: true })
    .and(page.locator('button:enabled'))
    .first()
    .click()
  await expect(page.locator('.n-drawer')).toHaveCSS('width', '680px')
  await shot(page, 'sync-differences')
  await fits(page)
})

test('query results fill remaining height and export selections survive switching tabs', async ({
  page,
}) => {
  await login(page)
  await menu(page, '受控查询')
  await page.getByLabel('只读 SQL', { exact: true }).fill('SELECT order_id, amount FROM orders')
  await page.getByRole('button', { name: '运行查询', exact: true }).click()
  await expect(page.locator('.typed-result tbody tr')).toHaveCount(8)
  expect((await page.locator('.typed-result th').first().boundingBox())!.width).toBeLessThan(46)
  const editor = page.locator('.query-form')
  const height = (await editor.boundingBox())!.height
  await page.getByRole('separator', { name: '调整查询编辑区高度' }).press('ArrowUp')
  expect((await editor.boundingBox())!.height).toBe(height - 20)
  await shot(page, 'query')
  await page.getByRole('button', { name: '清空查询与结果', exact: true }).click()
  await menu(page, '导出')
  await page.getByLabel('导出范围', { exact: true }).click()
  await page.locator('.n-base-select-menu').getByText('指定表和视图', { exact: true }).click()
  await page
    .locator('.export-picker tbody tr')
    .filter({ hasText: 'orders' })
    .getByRole('checkbox')
    .check()
  await page.getByRole('tab', { name: '导出记录', exact: true }).click()
  await expect(page.locator('.export-tabs th').last()).toHaveClass(/fixed-right/)
  await page.getByRole('tab', { name: '新建导出', exact: true }).click()
  await expect(
    page.locator('.export-picker tbody tr').filter({ hasText: 'orders' }).getByRole('checkbox'),
  ).toBeChecked()
  await shot(page, 'export-selected')
  await page.getByTestId('theme').click()
  await page.getByTestId('locale').click()
  await page.setViewportSize({ width: 390, height: 844 })
  await expect(page.locator('.sidebar')).toHaveCSS('height', '48px')
  await fits(page)
  await page.locator('.export-picker tbody tr').first().scrollIntoViewIfNeeded()
  await expect(page.locator('.export-picker tbody tr').first()).toBeInViewport()
  await singleScroll(page.locator('.export-picker tbody tr').first())
  await page.locator('.export-submit button').last().scrollIntoViewIfNeeded()
  await expect(page.locator('.export-submit button').last()).toBeInViewport()
  await shot(page, 'export-mobile-dark')
})
