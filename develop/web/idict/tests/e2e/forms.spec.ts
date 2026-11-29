// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
import { test, expect, chromium, type Page, type Locator } from '@playwright/test'
import fs from 'node:fs'
import path from 'node:path'
const demoFile = process.env.IDICT_DEMO_FILE
test.skip(!demoFile, 'Requires the registered independent demo environment')
const demo = demoFile ? JSON.parse(fs.readFileSync(demoFile, 'utf8')) : {}
const credentials = process.env.IDICT_CREDENTIAL_FILE
  ? fs.readFileSync(process.env.IDICT_CREDENTIAL_FILE, 'utf8')
  : ''
test.use({ actionTimeout: 10000 })
test.setTimeout(180000)
async function login(page: Page) {
  const session = (await (await page.request.get('/api/auth/session')).json()).data
  expect(
    (
      await page.request.post('/api/auth/login', {
        headers: { 'X-Idict-CSRF': session.csrfToken },
        data: {
          loginName: credentials.match(/^idict\.bootstrap\.username=(.+)$/m)![1].trim(),
          password: credentials.match(/^idict\.bootstrap\.password=(.+)$/m)![1].trim(),
        },
      })
    ).ok(),
  ).toBe(true)
  await page.goto('/admin/catalog/' + demo.sourceId)
  if ((await page.getByTestId('locale').getAttribute('aria-label')) === 'Switch language')
    await page.getByTestId('locale').click()
  // Deny unintended mutations. Specific test handlers registered later supersede this guard.
  await page.route('**/api/**', (route) => {
    if (route.request().method() === 'PUT' && route.request().url().endsWith('/auth/preferences'))
      return route.fulfill({ json: { data: null } })
    if (route.request().method() === 'GET' || route.request().url().endsWith('/preview'))
      return route.fallback()
    return route.fulfill({
      status: 409,
      json: { code: 'CONFLICT', message: 'Test blocks unregistered mutations' },
    })
  })
}
async function menu(page: Page, name: string) {
  await page.getByRole('button', { name: /更多操作/ }).click()
  await page.getByRole('menuitem', { name, exact: true }).click()
  await page.mouse.move(4, 4)
  await expect(page.getByRole('menuitem', { name, exact: true })).not.toBeVisible()
}
async function select(page: Page, locator: Locator, text: string) {
  await locator.click()
  await page.locator('.n-base-select-menu:visible').getByText(text, { exact: true }).click()
}
async function screenshot(page: Page, name: string) {
  await page.mouse.move(4, 4)
  await page.screenshot({
    path: path.join(process.env.IDICT_REPORT_ROOT!, name + '.png'),
    animations: 'disabled',
  })
}
async function topLabels(form: Locator) {
  const result = await form.locator('.n-form-item:not(.form-switch-field)').evaluateAll((items) =>
    items.every((item) => {
      const label = item.querySelector('.n-form-item-label')?.getBoundingClientRect()
      const content = item.querySelector('.n-form-item-blank')?.getBoundingClientRect()
      return !label || !content || !label.height || label.bottom <= content.top + 2
    }),
  )
  expect(result).toBe(true)
}
async function visibleRows(page: Page, selector = '.export-picker tbody tr') {
  return page.locator(selector).evaluateAll(
    (rows) =>
      rows.filter((row) => {
        const r = row.getBoundingClientRect()
        let top = 0,
          bottom = innerHeight
        for (let p = row.parentElement; p; p = p.parentElement) {
          if (/auto|scroll|hidden|clip/.test(getComputedStyle(p).overflowY)) {
            const b = p.getBoundingClientRect()
            top = Math.max(top, b.top)
            bottom = Math.min(bottom, b.bottom)
          }
        }
        return r.top >= top - 1 && r.bottom <= bottom + 1
      }).length,
  )
}
async function expectReachable(locator: Locator, horizontal = true) {
  await locator.scrollIntoViewIfNeeded()
  // Wide tables intentionally scroll horizontally. Native zoom can round clipping
  // edges by a fraction of a CSS pixel, so allow one pixel on each checked edge.
  await expect
    .poll(async () => {
      await locator.scrollIntoViewIfNeeded()
      return locator.evaluate((element, checkHorizontal) => {
        const r = element.getBoundingClientRect()
        let top = 0,
          bottom = innerHeight,
          left = 0,
          right = innerWidth
        for (let p = element.parentElement; p; p = p.parentElement) {
          const style = getComputedStyle(p)
          const bounds = p.getBoundingClientRect()
          if (/auto|scroll|hidden|clip/.test(style.overflowY)) {
            top = Math.max(top, bounds.top)
            bottom = Math.min(bottom, bounds.bottom)
          }
          if (/auto|scroll|hidden|clip/.test(style.overflowX)) {
            left = Math.max(left, bounds.left)
            right = Math.min(right, bounds.right)
          }
        }
        return Math.max(
          top - r.top,
          r.bottom - bottom,
          checkHorizontal ? left - r.left : 0,
          checkHorizontal ? r.right - right : 0,
        )
      }, horizontal)
    })
    .toBeLessThanOrEqual(1)
}
async function fixtureExports(page: Page) {
  await page.route('**/api/exports/objects?**', async (route) => {
    const response = await route.fetch(),
      payload = await response.json()
    const first = payload.data.list[0],
      number = Number(new URL(route.request().url()).searchParams.get('pageNo') || 1)
    payload.data.list = Array.from({ length: 20 }, (_, i) => ({
      ...first,
      id: String(7000 + (number - 1) * 20 + i),
      objectName: 'layout_object_' + ((number - 1) * 20 + i),
    }))
    payload.data.total = 40
    await route.fulfill({ response, json: payload })
  })
  await page.route('**/api/exports/preview', (route) =>
    route.fulfill({ json: { data: { objectCount: 1, packaged: true, sources: [] } } }),
  )
  await menu(page, '导出')
  await select(page, page.getByLabel('导出范围', { exact: true }), '指定表和视图')
  await expect(page.locator('.export-picker tbody tr')).toHaveCount(20)
  await page.locator('.export-picker tbody tr').first().getByRole('checkbox').check()
}
test('field editing ends after save/cancel; details and descriptions use top labels', async ({
  page,
}) => {
  await login(page)
  let saved = 0
  await page.route('**/api/catalog/objects/' + demo.objects.orders + '/columns/*/note', (route) => {
    saved++
    return route.fulfill({ json: { data: null } })
  })
  await page.locator('.directory-object').filter({ hasText: 'orders' }).click()
  const first = page.locator('.field-table tbody tr').first()
  await first.locator('.cell-editor').last().click()
  await first.locator('textarea').fill('UI-only draft')
  await page.locator('.field-save-bar button').last().click()
  await expect(first.locator('textarea')).toHaveCount(0)
  await expect(page.locator('.field-save-bar')).toHaveCount(0)
  expect(saved).toBe(1)
  await first.locator('.cell-editor').last().click()
  await first.locator('textarea').fill('Retained draft')
  await page.locator('.object-heading h2').click()
  await expect(first.locator('textarea')).toHaveCount(0)
  await expect(page.locator('.field-save-bar')).toBeVisible()
  await page.getByRole('button', { name: '取消修改', exact: true }).click()
  await page.getByRole('button', { name: '放弃修改', exact: true }).click()
  await first.getByRole('button', { name: '详情', exact: true }).click()
  await expect(page.locator('.field-descriptions')).toBeVisible()
  await page.locator('.n-drawer').getByRole('button', { name: '编辑资料', exact: true }).click()
  await expect(page.locator('.n-drawer')).toHaveCSS('width', '600px')
  await topLabels(page.locator('.notes-edit-form'))
  await screenshot(page, 'forms-field-drawer')
  await page.locator('.n-drawer').getByRole('button', { name: '取消', exact: true }).click()
  await page.getByRole('tab', { name: '资料与说明', exact: true }).click()
  await expect(page.locator('.note-source-settings')).toHaveJSProperty('tagName', 'SECTION')
  await expect(page.locator('.note-source-settings dd').first()).toBeVisible()
  await page.getByRole('button', { name: '编辑业务说明', exact: true }).click()
  expect((await page.locator('.notes-edit-form textarea').boundingBox())!.height).toBeGreaterThan(
    175,
  )
  await topLabels(page.locator('.notes-edit-form'))
  await screenshot(page, 'forms-description')
})
test('visual condition groups, advanced settings and bilingual configuration examples', async ({
  page,
}) => {
  await login(page)
  await menu(page, '规则管理')
  await page.getByTestId('help-categories').click()
  await page.locator('.configuration-help summary').click()
  await expect(page.locator('.configuration-help')).toContainText('最多 4 层')
  await page
    .locator('.configuration-help')
    .getByRole('button', { name: '关闭', exact: true })
    .click()
  await page.getByRole('button', { name: '分类规则', exact: true }).click()
  await page.getByRole('button', { name: '新增', exact: true }).click()
  const drawer = page.locator('.n-drawer')
  await topLabels(drawer.locator('form'))
  await select(page, drawer.getByLabel('包含条件关系', { exact: true }), '任一满足')
  await drawer.getByRole('button', { name: '添加包含条件', exact: true }).click()
  const included = drawer.locator('[data-group="include"] .category-condition-row')
  await included.nth(0).locator('input').fill('campus_building')
  await included.nth(1).locator('input').fill('campus_room')
  await expect(included).toHaveCount(2)
  await drawer.getByRole('button', { name: '高级 JSON', exact: true }).click()
  const json = JSON.parse(await drawer.locator('textarea').inputValue())
  expect(json.any).toHaveLength(2)
  expect(JSON.stringify(json)).toContain('campus_room')
  await screenshot(page, 'forms-rule-json')
  await drawer.getByRole('button', { name: '取消', exact: true }).click()
  await page.getByRole('button', { name: '放弃修改', exact: true }).click()
  await page.getByRole('button', { name: '样例采集', exact: true }).click()
  await page
    .locator('.sample-rule-list')
    .getByRole('row')
    .filter({ has: page.getByRole('button', { name: '编辑', exact: true }) })
    .first()
    .getByRole('button', { name: '编辑', exact: true })
    .click()
  await expect(drawer).toHaveCSS('width', '600px')
  await expect(drawer).toContainText('保存或删除规则后，本源现有样例失效')
  await topLabels(drawer.locator('form'))
  await drawer.getByTestId('help-samples').click()
  await expect(page.locator('.configuration-help')).toContainText('capacity 大于等于 40')
  await page.locator('.configuration-help summary').click()
  await expect(page.locator('.configuration-help')).toContainText('参数第 1 项')
  await screenshot(page, 'forms-sample-help')
  await page
    .locator('.configuration-help')
    .getByRole('button', { name: '关闭', exact: true })
    .click()
  await drawer.getByRole('button', { name: '取消', exact: true }).click()
  await expect(drawer).not.toBeVisible()
  await page.getByTestId('locale').click()
  await page.getByTestId('theme').click()
  await page.getByRole('heading').getByTestId('help-samples').click()
  await expect(page.locator('.configuration-help')).toContainText(
    'rooms with capacity of at least 40',
  )
  await screenshot(page, 'forms-help-english-dark')
})
test('two schedules preserve separate ids, custom Cron and guarded drafts without backend writes', async ({
  page,
}) => {
  await login(page)
  let rows = [
    {
      id: '901',
      taskType: 'METADATA_SYNC',
      cron: '0 0 2 * * *',
      enabled: false,
      nextRunAt: null,
      revision: '1',
    },
  ]
  const saved: { method: string; url: string; data: Record<string, unknown> }[] = []
  await page.route('**/api/datasources/' + demo.sourceId + '/schedules**', async (route) => {
    const req = route.request(),
      url = req.url()
    if (url.endsWith('/preview')) return route.fallback()
    if (req.method() === 'GET') return route.fulfill({ json: { data: rows } })
    const data = req.postDataJSON()
    saved.push({ method: req.method(), url, data })
    const id = url.endsWith('/901') ? '901' : '902'
    rows = [...rows.filter((r) => r.id !== id), { ...data, id, nextRunAt: null, revision: '2' }]
    return route.fulfill({ json: { data: { id } } })
  })
  await menu(page, '调度管理')
  await expect(page.locator('.schedule-workspace table')).toHaveCount(0)
  await page.getByRole('button', { name: '预览未来五次', exact: true }).click()
  await expect(page.locator('.execution-times li')).toHaveCount(5)
  await screenshot(page, 'forms-schedule-preview')
  await page.getByLabel('执行时间', { exact: true }).fill('03:15')
  await page.getByLabel('执行时间', { exact: true }).blur()
  await expect(page.locator('.execution-times li')).toHaveCount(0)
  await page.locator('.schedule-types [role=tab]').nth(1).click()
  await page.getByRole('button', { name: '继续编辑', exact: true }).click()
  await expect(page.getByLabel('执行时间', { exact: true })).toHaveValue('03:15')
  await page.getByRole('button', { name: '保存计划', exact: true }).click()
  await expect.poll(() => saved.length).toBe(1)
  expect(saved[0]!.method).toBe('PUT')
  expect(saved[0]!.data.cron).toBe('0 15 3 * * *')
  expect(saved[0]!.data.taskType).toBe('METADATA_SYNC')
  await page.locator('.schedule-types [role=tab]').nth(1).click()
  await select(page, page.getByLabel('执行频率', { exact: true }), '自定义 Cron')
  await page.getByLabel('Cron', { exact: true }).fill('0 0/20 * * * *')
  await page.getByRole('button', { name: '保存计划', exact: true }).click()
  await expect.poll(() => saved.length).toBe(2)
  expect(saved[1]!.method).toBe('POST')
  expect(saved[1]!.data.taskType).toBe('SAMPLE_SYNC')
  expect(saved[1]!.data.enabled).toBe(false)
  await expect(page.getByLabel('Cron', { exact: true })).toHaveValue('0 0/20 * * * *')
})
test('export tables remain usable at desktop, short and mobile sizes in both languages', async ({
  page,
}) => {
  await login(page)
  await fixtureExports(page)
  await page
    .locator('.export-selection-footer .n-pagination-item')
    .getByText('2', { exact: true })
    .click()
  await expect(page.locator('.export-picker tbody tr').first()).toContainText('layout_object_20')
  await page.locator('.export-picker tbody tr').first().getByRole('checkbox').check()
  await page
    .locator('.export-selection-footer .n-pagination-item')
    .getByText('1', { exact: true })
    .click()
  await expect(page.locator('.export-picker tbody tr').first()).toContainText('layout_object_0')
  await expect(page.locator('.export-picker tbody tr').first().getByRole('checkbox')).toBeChecked()
  await expect(page.locator('.export-submit')).toContainText('已选 2 个对象')
  const results = []
  for (const size of [
    { width: 1366, height: 768, min: 6 },
    { width: 1920, height: 1080, min: 10 },
    { width: 1024, height: 768, min: 0 },
    { width: 1280, height: 600, min: 2 },
    { width: 390, height: 844, min: 0 },
  ]) {
    await page.setViewportSize(size)
    await expect(page.locator('.export-picker tbody tr')).toHaveCount(20)
    await screenshot(page, 'before-export-' + size.width)
    fs.writeFileSync(
      path.join(process.env.IDICT_REPORT_ROOT!, 'export-geometry-' + size.width + '.json'),
      JSON.stringify(
        await page
          .locator('.export-picker tbody tr')
          .first()
          .evaluate((e) => {
            const result = []
            for (let p: Element | null = e; p; p = p.parentElement) {
              const r = p.getBoundingClientRect()
              const c = getComputedStyle(p)
              result.push({
                class: p.className,
                top: r.top,
                height: r.height,
                width: r.width,
                overflow: c.overflowY,
                display: c.display,
                flex: c.flex,
              })
            }
            return result
          }),
        null,
        2,
      ),
    )
    if (size.min) await expect.poll(() => visibleRows(page)).toBeGreaterThanOrEqual(size.min)
    const count = await visibleRows(page)
    results.push({ ...size, visibleRows: count })
    await expectReachable(page.locator('.export-picker tbody tr').last(), false)
    await page.locator('.export-selection-footer').scrollIntoViewIfNeeded()
    await expect(page.locator('.export-selection-footer')).toBeInViewport({ ratio: 1 })
    await page.locator('.export-submit button').last().scrollIntoViewIfNeeded()
    await expect(page.locator('.export-submit button').last()).toBeInViewport({ ratio: 1 })
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
    await screenshot(page, 'forms-export-' + size.width + 'x' + size.height)
  }
  await page.setViewportSize({ width: 1920, height: 1080 })
  await select(page, page.getByLabel('文件格式', { exact: true }), 'DDL 与转换报告')
  await select(page, page.getByLabel('DDL 模式', { exact: true }), '跨库转换')
  await expect.poll(() => visibleRows(page)).toBeGreaterThanOrEqual(10)
  await screenshot(page, 'forms-export-ddl')
  await page.getByTestId('locale').click()
  await page.getByTestId('theme').click()
  await page.setViewportSize({ width: 1024, height: 768 })
  await page.locator('.export-submit button').last().scrollIntoViewIfNeeded()
  await expect(page.locator('.export-submit button').last()).toBeInViewport({ ratio: 1 })
  await screenshot(page, 'forms-export-english-dark')
  fs.writeFileSync(
    path.join(process.env.IDICT_REPORT_ROOT!, 'viewport-matrix.json'),
    JSON.stringify(results, null, 2),
  )
})
test('native browser zoom 125 and 150 percent reflows export and schedule settings', async () => {
  const results = []
  for (const zoom of [1.25, 1.5]) {
    const profile = path.join(process.env.IDICT_REPORT_ROOT!, 'zoom-profile-' + zoom)
    fs.mkdirSync(path.join(profile, 'Default'), { recursive: true })

    const context = await chromium.launchPersistentContext(profile, {
      channel: 'msedge',
      headless: true,
      viewport: null,
      baseURL: process.env.IDICT_WEB_URL,
      args: ['--window-size=1366,768'],
      serviceWorkers: 'block',
    })
    try {
      const page = context.pages()[0] || (await context.newPage())
      await page.goto('edge://settings/appearance')
      await page.evaluate(async (value) => {
        const browserSettings = (
          globalThis as unknown as {
            chrome: {
              settingsPrivate: { setDefaultZoom: (value: number, callback: () => void) => void }
            }
          }
        ).chrome.settingsPrivate
        await new Promise<void>((resolve) => browserSettings.setDefaultZoom(value, resolve))
      }, zoom)
      async function nativeShot(name: string) {
        await page.mouse.move(4, 4)
        const cdp = await context.newCDPSession(page)
        const result = await cdp.send('Page.captureScreenshot', {
          format: 'png',
          captureBeyondViewport: false,
        })
        fs.writeFileSync(
          path.join(process.env.IDICT_REPORT_ROOT!, name + '.png'),
          Buffer.from(result.data, 'base64'),
        )
        await cdp.detach()
      }
      await login(page)
      const metrics = await page.evaluate(() => ({
        width: innerWidth,
        height: innerHeight,
        dpr: devicePixelRatio,
        outerWidth,
      }))
      expect(metrics.dpr).toBeCloseTo(zoom, 1)
      await fixtureExports(page)
      await expectReachable(page.locator('.export-picker tbody tr').last(), false)
      await expectReachable(page.locator('.export-submit button').last())
      await nativeShot('forms-native-zoom-' + zoom)
      await page.reload()
      await menu(page, '调度管理')
      await page.getByRole('button', { name: '预览未来五次', exact: true }).click()
      await expect(page.locator('.execution-times li')).toHaveCount(5)
      await page.locator('.execution-times li').last().scrollIntoViewIfNeeded()
      await nativeShot('before-native-schedule-' + zoom)
      fs.writeFileSync(
        path.join(process.env.IDICT_REPORT_ROOT!, 'native-schedule-geometry-' + zoom + '.json'),
        JSON.stringify(
          await page
            .locator('.execution-times li')
            .last()
            .evaluate((element) => {
              const result = []
              for (let p: Element | null = element; p; p = p.parentElement) {
                const r = p.getBoundingClientRect(),
                  c = getComputedStyle(p)
                result.push({
                  class: p.className,
                  top: r.top,
                  bottom: r.bottom,
                  left: r.left,
                  right: r.right,
                  height: r.height,
                  overflowX: c.overflowX,
                  overflowY: c.overflowY,
                  scrollTop: p.scrollTop,
                  scrollHeight: p.scrollHeight,
                  clientHeight: p.clientHeight,
                })
              }
              return result
            }),
          null,
          2,
        ),
      )
      await expectReachable(page.locator('.execution-times li').last())
      await expectReachable(page.getByRole('button', { name: '保存计划', exact: true }))
      await nativeShot('forms-native-schedule-' + zoom)
      await page.reload()
      const sample = (
        await (
          await page.request.get('/api/catalog/objects/' + demo.objects.orders + '/sample')
        ).json()
      ).data.result
      await page.route('**/api/datasources/' + demo.sourceId + '/queries', (route) =>
        route.fulfill({ json: { data: sample } }),
      )
      await menu(page, '受控查询')
      await page.getByLabel('只读 SQL', { exact: true }).fill('SELECT * FROM orders')
      await page.getByRole('button', { name: '运行查询', exact: true }).click()
      await expect(page.locator('.query-workspace tbody tr')).toHaveCount(8)
      await expectReachable(page.locator('.query-workspace tbody tr').last(), false)
      await nativeShot('forms-native-query-' + zoom)
      await page.getByRole('button', { name: '清空查询与结果', exact: true }).click()
      await page.reload()
      await menu(page, '规则管理')
      await page.getByRole('button', { name: '样例采集', exact: true }).click()
      await page
        .getByRole('row')
        .filter({ hasText: '订单样例 / Orders' })
        .getByRole('button', { name: '编辑', exact: true })
        .click()
      await topLabels(page.locator('.sample-rule-editor'))
      await expect(
        page.locator('.sample-rule-editor').getByText('有效期', { exact: true }),
      ).toHaveCount(0)
      await expectReachable(
        page.locator('.n-drawer').getByRole('button', { name: '保存', exact: true }),
      )
      await nativeShot('forms-native-drawer-' + zoom)
      await page.locator('.n-drawer').getByRole('button', { name: '取消', exact: true }).click()
      await page.getByRole('button', { name: '配置', exact: true }).click()
      await page.locator('.n-drawer').getByText('使用独立读取账号', { exact: true }).click()
      await expect(
        page.locator('.n-drawer').getByRole('radio', { name: '使用独立读取账号', exact: true }),
      ).toBeChecked()
      await expectReachable(page.locator('.n-drawer').getByLabel('密码', { exact: true }))
      await expectReachable(
        page.locator('.n-drawer').getByRole('button', { name: '保存', exact: true }),
      )
      await page.route('**/api/datasources/' + demo.sourceId + '/sample-config/test', (route) =>
        route.fulfill({ status: 400, json: { code: 'SOURCE_CONNECTION_FAILED' } }),
      )
      await page
        .locator('.n-drawer')
        .getByRole('button', { name: '测试读取权限', exact: true })
        .click()
      await expect(page.locator('.read-account-test [role=alert]')).toBeVisible()
      await expectReachable(page.locator('.read-account-test [role=alert]'))
      await nativeShot('read-account-native-zoom-' + zoom)

      results.push({
        zoom,
        ...metrics,
        method: 'Edge settingsPrivate.setDefaultZoom; verified devicePixelRatio',
      })
    } finally {
      await context.close()
    }
  }
  fs.writeFileSync(
    path.join(process.env.IDICT_REPORT_ROOT!, 'native-zoom-matrix.json'),
    JSON.stringify(results, null, 2),
  )
})

test('editing drawer footer and help remain reachable at phone and short viewports', async ({
  page,
}) => {
  await login(page)
  await menu(page, '规则管理')
  await page.getByRole('button', { name: '样例采集', exact: true }).click()
  await page
    .getByRole('row')
    .filter({ hasText: '订单样例 / Orders' })
    .getByRole('button', { name: '编辑', exact: true })
    .click()
  for (const size of [
    { width: 1366, height: 768 },
    { width: 1024, height: 600 },
    { width: 390, height: 844 },
  ]) {
    await page.setViewportSize(size)
    const drawer = page.locator('.n-drawer')
    await topLabels(drawer.locator('form'))
    expect((await drawer.boundingBox())!.width).toBeLessThanOrEqual(size.width)
    await expect(drawer.getByRole('button', { name: '保存', exact: true })).toBeInViewport({
      ratio: 1,
    })
    await drawer.locator('.cache-impact').scrollIntoViewIfNeeded()
    await expect(drawer.locator('.cache-impact')).toBeInViewport({ ratio: 1 })
    await screenshot(page, 'forms-responsive-drawer-' + size.width)
  }
  await page.locator('.n-drawer').getByRole('button', { name: '取消', exact: true }).click()
  await page.getByTestId('locale').click()
  await page.getByTestId('theme').click()
  await page.getByTestId('help-samples').filter({ visible: true }).click()
  await page.locator('.configuration-help summary').click()
  await page.locator('.configuration-help pre').scrollIntoViewIfNeeded()
  await expect(page.locator('.configuration-help pre')).toBeInViewport({ ratio: 1 })
  await expect(
    page.locator('.configuration-help').getByRole('button', { name: 'Close', exact: true }),
  ).toBeInViewport({ ratio: 1 })
  await screenshot(page, 'forms-mobile-help-english-dark')
})

test('compact sample, query, priority header and source switches reserve useful table space', async ({
  page,
}) => {
  await login(page)
  await page.setViewportSize({ width: 1366, height: 768 })
  await page.locator('.directory-object').filter({ hasText: 'orders' }).click()
  await page.getByRole('tab', { name: '当前样例', exact: true }).click()
  await expect(page.locator('.typed-result tbody tr')).toHaveCount(8)
  await expect(page.locator('.sample-workspace .result-summary')).toHaveCount(0)
  await screenshot(page, 'density-sample')
  const payload = (
    await (await page.request.get('/api/catalog/objects/' + demo.objects.orders + '/sample')).json()
  ).data.result
  payload.rows = Array.from({ length: 30 }, (_, index) => payload.rows[index % payload.rows.length])
  await page.route('**/api/datasources/' + demo.sourceId + '/queries', (route) =>
    route.fulfill({ json: { data: payload } }),
  )
  await menu(page, '受控查询')
  await page.getByLabel('只读 SQL', { exact: true }).fill('SELECT * FROM orders')
  await page.getByRole('button', { name: '运行查询', exact: true }).click()
  await expect(page.locator('.query-workspace tbody tr')).toHaveCount(30)
  const rows = []
  for (const size of [
    { width: 1366, height: 768, min: 6 },
    { width: 1920, height: 1080, min: 12 },
  ]) {
    await page.setViewportSize(size)
    await expect
      .poll(() => visibleRows(page, '.query-workspace tbody tr'))
      .toBeGreaterThanOrEqual(size.min)
    rows.push({ ...size, visibleRows: await visibleRows(page, '.query-workspace tbody tr') })
    await screenshot(page, 'density-query-' + size.width)
  }
  await page.getByRole('button', { name: /^参数/ }).click()
  await page.getByRole('button', { name: /添加参数/ }).click()
  await expect(page.locator('.parameter-editor.compact .n-input')).toHaveCSS('height', '28px')
  await page.setViewportSize({ width: 390, height: 844 })
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
  await expectReachable(page.locator('.parameter-editor.compact input').last())
  await screenshot(page, 'density-query-parameters-mobile')
  await page.getByRole('button', { name: '清空查询与结果', exact: true }).click()
  await page.setViewportSize({ width: 1366, height: 768 })
  await menu(page, '规则管理')
  await page.getByRole('button', { name: '分类规则', exact: true }).click()
  const priority = page.locator('.list-panel th').filter({ hasText: '优先级' })
  await expect(priority).toContainText('优先级')
  expect(await priority.evaluate((e) => e.scrollWidth <= e.clientWidth + 1)).toBe(true)
  await expect(
    page.locator('.list-panel').getByRole('button', { name: '新增', exact: true }),
  ).toHaveCSS('height', '28px')
  await screenshot(page, 'density-rules')
  await page.goto('/admin/datasources')
  await page.getByRole('button', { name: '＋ 新增数据源', exact: true }).click()
  await expect(page.locator('.n-drawer')).toHaveCSS('width', '600px')
  const switches = await page.locator('.form-switch-row .form-switch-field').evaluateAll((items) =>
    items.map((item) => {
      const label = item.querySelector('.n-form-item-label')!.getBoundingClientRect(),
        toggle = item.querySelector('[role=switch]')!.getBoundingClientRect()
      return {
        inline: label.right <= toggle.left + 1,
        aligned: Math.abs((label.top + label.bottom - toggle.top - toggle.bottom) / 2) < 3,
        leftAligned:
          getComputedStyle(item.querySelector('.n-form-item-label')!).textAlign === 'left',
        top: toggle.top,
      }
    }),
  )
  expect(switches).toHaveLength(2)
  expect(switches.every((item) => item.inline && item.aligned && item.leftAligned)).toBe(true)
  expect(Math.abs(switches[1]!.top - switches[0]!.top)).toBeLessThan(3)
  await page.locator('.form-switch-row').scrollIntoViewIfNeeded()
  await screenshot(page, 'density-source-switches')
  fs.writeFileSync(
    path.join(process.env.IDICT_REPORT_ROOT!, 'query-density.json'),
    JSON.stringify(rows, null, 2),
  )
})

test('export submission stays right aligned for all, source and selected scopes', async ({
  page,
}) => {
  await login(page)
  await menu(page, '导出')
  for (const width of [1366, 1024, 390]) {
    await page.setViewportSize({ width, height: 768 })
    if (width === 1366)
      await expect(page.locator('.export-workspace')).not.toHaveClass(/export-compact/)
    else await expect(page.locator('.export-workspace')).toHaveClass(/export-compact/)
    for (const scope of [
      '全部字典（所有有导出权限的表和视图）',
      '指定数据源全部表和视图',
      '指定表和视图',
    ]) {
      const toggle = page.getByRole('button', { name: '展开设置', exact: true })
      if (await toggle.isVisible()) await toggle.click()
      await select(page, page.getByLabel('导出范围', { exact: true }), scope)
      await expectReachable(page.locator('.export-submit button').last())
      expect(
        await page.locator('.export-submit').evaluate((e) => {
          const footer = e.getBoundingClientRect(),
            action = e.querySelector('.panel-actions')!.getBoundingClientRect()
          return Math.abs(footer.right - action.right)
        }),
      ).toBeLessThanOrEqual(2)
    }
    await screenshot(page, 'density-export-right-' + width)
  }
})

test('reading account has only credentials and tests before saving, including compact layouts', async ({
  page,
}) => {
  await login(page)
  const data = (
    await (await page.request.get('/api/datasources/' + demo.sourceId + '/sample-config')).json()
  ).data
  let current = { ...data }
  const writes: Record<string, unknown>[] = []
  await page.route('**/api/datasources/' + demo.sourceId + '/sample-config', (route) => {
    if (route.request().method() === 'GET') return route.fulfill({ json: { data: current } })
    const body = route.request().postDataJSON()
    writes.push(body)
    current = { ...current, ...body, revision: String(Number(current.revision) + 1) }
    return route.fulfill({ json: { data: { cleanupComplete: true, warningCode: '' } } })
  })
  await page.route('**/api/datasources/' + demo.sourceId + '/sample-config/test', (route) => {
    writes.push(route.request().postDataJSON())
    return route.fulfill({ json: { data: { checkedObjects: 3, totalObjects: 3 } } })
  })
  await menu(page, '规则管理')
  await page.getByRole('button', { name: '样例采集', exact: true }).click()
  await page.getByRole('button', { name: '配置', exact: true }).click()
  const drawer = page.locator('.n-drawer')
  await expect(drawer.locator('.read-source-summary')).toContainText('commerce')
  await expect(drawer.getByRole('textbox')).toHaveCount(0)
  await drawer.getByText('使用独立读取账号', { exact: true }).click()
  await drawer.getByLabel('连接账号', { exact: true }).fill('demo_read_account')
  await drawer.getByLabel('密码', { exact: true }).fill('synthetic-browser-only')
  await drawer.getByRole('button', { name: '测试读取权限', exact: true }).click()
  await expect(drawer.getByRole('status')).toContainText('3/3')
  expect(Object.keys(writes[0]!).sort()).toEqual(
    [
      'accountMode',
      'storeType',
      'revision',
      'sourceRevision',
      'username',
      'credentialAction',
      'password',
    ].sort(),
  )
  for (const size of [
    { width: 1440, height: 900 },
    { width: 1024, height: 640 },
    { width: 390, height: 844 },
  ]) {
    await page.setViewportSize(size)
    await expectReachable(drawer.getByRole('button', { name: '保存', exact: true }))
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
    await screenshot(page, 'read-account-' + size.width)
  }
  await page.setViewportSize({ width: 1440, height: 900 })
  await drawer.getByRole('button', { name: '保存', exact: true }).click()
  await expect.poll(() => writes.length).toBe(2)
  expect(writes[1]!.accountMode).toBe('SEPARATE')
  expect(writes[1]!.sourceRevision).toBe(data.sourceRevision)
})

test('notes show full category paths and admin visibility without retired fields', async ({
  page,
}) => {
  await login(page)
  await page.locator('.directory-object').filter({ hasText: 'orders' }).click()
  await expect(page.getByRole('tab', { name: '样例对象映射', exact: true })).toHaveCount(0)
  await page.getByRole('tab', { name: '资料与说明', exact: true }).click()
  await expect(page.locator('.category-path')).toContainText('交易管理 / 订单管理')
  await expect(page.getByText('负责人', { exact: true })).toHaveCount(0)
  await expect(page.getByText('业务领域', { exact: true })).toHaveCount(0)
  await expect(page.getByText('含敏感信息', { exact: true })).toHaveCount(0)
  await expect(page.locator('.category-leaf')).toHaveText('订单管理')
  expect(await page.locator('.category-leaf').evaluate((e) => getComputedStyle(e).color)).not.toBe(
    await page
      .locator('.category-ancestor')
      .first()
      .evaluate((e) => getComputedStyle(e).color),
  )
  await expect(page.getByText('普通用户可见', { exact: true })).toBeVisible()
  const strip = await page.locator('.directory-resizer').boundingBox()
  expect(strip!.width).toBe(6)
  await screenshot(page, 'visibility-notes')
  await page.getByRole('button', { name: /编辑资料/ }).click()
  const modal = page.locator('.compact-modal')
  await expect(modal.getByRole('switch', { name: '普通用户可见', exact: true })).toBeChecked()
  await expect(modal.getByRole('textbox')).toHaveCount(2)
  await screenshot(page, 'visibility-edit')
  await modal.getByRole('button', { name: '取消', exact: true }).click()
  await menu(page, '导出')
  await expect(page.getByRole('checkbox', { name: /包含对普通用户不可见/ })).not.toBeChecked()
  await page.getByRole('checkbox', { name: /包含对普通用户不可见/ }).check()
  await expect(page.getByText('将导出 1 个数据源中的 3 个对象')).toBeVisible()
  await screenshot(page, 'visibility-export')
})
