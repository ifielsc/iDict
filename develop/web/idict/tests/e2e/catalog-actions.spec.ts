// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
import { test, expect, chromium, type Page } from '@playwright/test'
import fs from 'node:fs'
import path from 'node:path'
const credentials = fs.readFileSync(process.env.IDICT_CREDENTIAL_FILE!, 'utf8')
const demo = JSON.parse(fs.readFileSync(process.env.IDICT_DEMO_FILE!, 'utf8'))
const pg = JSON.parse(fs.readFileSync(process.env.IDICT_PG_DEMO_FILE!, 'utf8'))
test.setTimeout(120000)
test.use({ actionTimeout: 10000 })
async function login(page: Page, source = pg.sourceId) {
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
  await page.route('**/api/**', (route) => {
    if (route.request().method() === 'GET' || route.request().url().endsWith('/preview'))
      return route.fallback()
    if (route.request().url().endsWith('/auth/preferences'))
      return route.fulfill({ json: { data: null } })
    return route.fulfill({ status: 409, json: { code: 'CONFLICT' } })
  })
  await page.goto('/admin/catalog/' + source)
  if ((await page.getByTestId('locale').getAttribute('aria-label')) === 'Switch language')
    await page.getByTestId('locale').click()
  await expect(page.getByRole('button', { name: '采集样例', exact: true })).toBeEnabled()
}
async function menu(page: Page, name: string) {
  await page.getByRole('button', { name: /更多操作/ }).click()
  await page.getByRole('menuitem', { name, exact: true }).click()
}
async function switchSource(page: Page, id: string) {
  const sources = (await (await page.request.get('/api/catalog/sources')).json()).data
  await page.locator('.catalog-source-picker').click()
  await page
    .locator('.n-base-select-menu:visible')
    .getByText(sources.find((s: { id: string }) => s.id === id).name, { exact: true })
    .click()
  await expect(page).toHaveURL(new RegExp('/catalog/' + id + '$'))
}
async function shot(page: Page, name: string) {
  await page.mouse.move(3, 3)
  await page.screenshot({
    path: path.join(process.env.IDICT_REPORT_ROOT!, name + '.png'),
    animations: 'disabled',
  })
}
async function toolbar(page: Page) {
  const buttons = page.locator('.catalog-context-actions button')
  await expect(buttons).toHaveText(['刷新', '同步', '采集样例', '更多操作 ▾'])
  const boxes = await buttons.evaluateAll((elements) =>
    elements.map((e) => {
      const b = e.getBoundingClientRect()
      return { x: b.x, y: b.y, right: b.right, bottom: b.bottom, height: b.height }
    }),
  )
  for (let i = 1; i < boxes.length; i++) {
    const previous = boxes[i - 1]!,
      current = boxes[i]!
    expect(current.height).toBeCloseTo(previous.height, 0)
    expect(current.y >= previous.bottom + 7 || current.x >= previous.right + 7).toBe(true)
  }
  await expect
    .poll(() => page.evaluate(() => document.documentElement.scrollWidth <= innerWidth))
    .toBe(true)
}
async function openPreview(page: Page) {
  await menu(page, '规则管理')
  await page.getByRole('button', { name: '分类规则', exact: true }).click()
  await page.getByRole('button', { name: '预览', exact: true }).click()
  await expect(page.locator('.preview-actions button')).toHaveCount(2)
}
async function previewGap(page: Page) {
  // Read one frame after the modal's enter/resize transition has settled.
  await expect
    .poll(() =>
      page.locator('.preview-actions').evaluate((footer) => {
        const buttons = footer.querySelectorAll('button')
        const first = buttons[0]!.getBoundingClientRect(),
          last = buttons[1]!.getBoundingClientRect()
        const gap = Math.abs(last.y - first.y) < 0.5 ? last.x - first.right : last.y - first.bottom
        return (
          Math.abs(last.height - first.height) < 0.5 &&
          Math.abs(gap - 12) < 0.5 &&
          Math.abs(last.right - footer.getBoundingClientRect().right) < 0.5
        )
      }),
    )
    .toBe(true)
}

test('toolbar order and rule preview spacing remain usable across window sizes', async ({
  page,
}) => {
  await login(page)
  for (const size of [
    { width: 1920, height: 1080 },
    { width: 1366, height: 768 },
    { width: 1024, height: 600 },
    { width: 390, height: 844 },
  ]) {
    await page.setViewportSize(size)
    await toolbar(page)
    await shot(page, 'actions-toolbar-' + size.width)
  }
  await page.getByRole('button', { name: /更多操作/ }).click()
  await expect(page.getByRole('menuitem', { name: '采集样例', exact: true })).toHaveCount(0)
  await page.keyboard.press('Escape')
  await page.setViewportSize({ width: 1366, height: 768 })
  await openPreview(page)
  for (const width of [1366, 390]) {
    await page.setViewportSize({ width, height: 768 })
    await previewGap(page)
    await shot(page, 'actions-preview-' + width)
  }
})

test('directory tooltip closes on leave, click and scrolling and cannot capture pointer or selection', async ({
  page,
}) => {
  await login(page)
  const object = page.locator('.directory-object').filter({ hasText: /^orders/ })
  await object.hover()
  const tip = page.locator('.directory-tooltip').filter({ hasText: /^orders/ })
  await expect(tip).toBeVisible()
  expect(
    await tip.evaluate((e) => [getComputedStyle(e).pointerEvents, getComputedStyle(e).userSelect]),
  ).toEqual(['none', 'none'])
  const bounds = (await tip.boundingBox())!
  await page.mouse.move(bounds.x + bounds.width / 2, bounds.y + bounds.height / 2)
  await expect(tip).toHaveCount(0)
  await page.mouse.move(3, 3)
  await expect(page.locator('.directory-tooltip')).toHaveCount(0)
  await object.hover()
  await object.click()
  await expect(tip).toHaveCount(0)
  await page.mouse.move(3, 3)
  await object.hover()
  await expect(tip).toBeVisible()
  await page.locator('.catalog-explorer').dispatchEvent('scroll')
  await expect(tip).toHaveCount(0)
  await page.mouse.move(3, 3)
  await object.hover()
  await switchSource(page, demo.sourceId)
  await expect(tip).toHaveCount(0)
})

test('disabled sources prevent both submissions and explain the disabled state', async ({
  page,
}) => {
  await login(page)
  const payload = await (await page.request.get('/api/catalog/sources')).json()
  payload.data = payload.data.map((s: { id: string }) =>
    s.id === pg.sourceId ? { ...s, enabled: false } : s,
  )
  await page.route('**/api/catalog/sources', (route) => route.fulfill({ json: payload }))
  await page.getByRole('button', { name: '刷新', exact: true }).click()
  for (const name of ['同步', '采集样例'])
    await expect(page.getByRole('button', { name, exact: true })).toBeDisabled()
  await page.locator('.catalog-action-trigger').last().hover()
  await expect(page.getByText('数据源已停用。', { exact: true })).toBeVisible()
  await switchSource(page, demo.sourceId)
  await expect(page.getByRole('button', { name: '采集样例', exact: true })).toBeEnabled()
  await expect(page.locator('.error-notice')).toHaveCount(0)
})

test('submission errors float without shifting content, auto-dismiss, close manually and clear on source change', async ({
  page,
}) => {
  await login(page)
  await page.route('**/api/datasources/' + pg.sourceId + '/samples/sync', (route) =>
    route.fulfill({ status: 409, json: { code: 'SOURCE_DISABLED' } }),
  )
  const before = (await page.locator('.catalog-layout').boundingBox())!
  const collect = page.getByRole('button', { name: '采集样例', exact: true })
  await collect.click()
  const message = page.locator('.n-message')
  await expect(message).toContainText('数据源已停用。')
  expect((await page.locator('.catalog-layout').boundingBox())!.y).toBe(before.y)
  await expect(page.locator('.error-notice')).toHaveCount(0)
  await shot(page, 'actions-transient-error')
  await expect(message).toHaveCount(0, { timeout: 6000 })
  await collect.click()
  await message.locator('button').click()
  await expect(message).toHaveCount(0)
  await collect.click()
  await expect(message).toBeVisible()
  await switchSource(page, demo.sourceId)
  await expect(message).toHaveCount(0)
})

test('late old-source success and failure cannot change the new source or release its pending button', async ({
  page,
}) => {
  await login(page)
  let releaseOld: (() => void) | undefined, releaseNew: (() => void) | undefined
  let oldStatus = 200
  await page.route('**/api/datasources/' + pg.sourceId + '/samples/sync', async (route) => {
    await new Promise<void>((resolve) => {
      releaseOld = resolve
    })
    await route.fulfill({
      status: oldStatus,
      json: oldStatus === 200 ? { data: { id: 'synthetic-task' } } : { code: 'SOURCE_DISABLED' },
    })
  })
  await page.route('**/api/datasources/' + demo.sourceId + '/samples/sync', async (route) => {
    await new Promise<void>((resolve) => {
      releaseNew = resolve
    })
    await route.fulfill({ status: 409, json: { code: 'SOURCE_BUSY' } })
  })
  for (const status of [200, 409]) {
    oldStatus = status
    releaseOld = undefined
    releaseNew = undefined
    const button = page.getByRole('button', { name: /采集样例$/ })
    await button.click()
    await expect.poll(() => !!releaseOld).toBe(true)
    await switchSource(page, demo.sourceId)
    await button.click()
    await expect.poll(() => !!releaseNew).toBe(true)
    const oldResponse = page.waitForResponse((r) =>
      r.url().endsWith('/datasources/' + pg.sourceId + '/samples/sync'),
    )
    releaseOld!()
    await oldResponse
    await expect(button).toBeDisabled()
    await expect(page.locator('.catalog-panel-heading h2')).toHaveText('当前结构')
    await expect(page.locator('.n-message')).toHaveCount(0)
    const newResponse = page.waitForResponse((r) =>
      r.url().endsWith('/datasources/' + demo.sourceId + '/samples/sync'),
    )
    releaseNew!()
    await newResponse
    await expect(page.locator('.n-message')).toContainText('数据源正在执行操作')
    await switchSource(page, pg.sourceId)
    await expect(page.locator('.n-message')).toHaveCount(0)
  }
})

test('definitions are selectable without a copy action; compound keys and index expressions use ordered lines', async ({
  page,
}) => {
  await login(page)
  await page.route('**/api/catalog/objects/' + pg.objects.orders, async (route) => {
    const payload = await (await route.fetch()).json()
    payload.data.structure.constraints.push({
      name: 'fk_compound_example',
      kind: 'FOREIGN_KEY',
      columns: [
        { ordinal: 1, columnName: 'tenant_id', referencedColumnName: 'tenant_id' },
        { ordinal: 2, columnName: 'customer_id', referencedColumnName: 'id' },
      ],
      reference: { schema: 'commerce', objectName: 'customers' },
    })
    payload.data.structure.indexes.push({
      name: 'idx_expression_example',
      uniqueFlag: false,
      method: 'btree',
      columns: [
        {
          ordinal: 1,
          expression: "lower(coalesce(customer_name, 'long synthetic expression for wrapping'))",
          direction: 'DESC',
        },
        { ordinal: 2, columnName: 'order_id', direction: 'ASC' },
        { ordinal: 3, columnName: 'total_amount', includedFlag: true },
      ],
      properties: {},
    })
    await route.fulfill({ json: payload })
  })
  await page
    .locator('.directory-object')
    .filter({ hasText: /^orders/ })
    .click()
  await page.getByRole('tab', { name: '结构详情', exact: true }).click()
  await page.getByRole('tab', { name: '约束', exact: true }).click()
  const foreign = page
    .locator('tr')
    .filter({ hasText: 'fk_compound_example' })
    .locator('.structure-column-list > div')
  await expect(foreign).toHaveText(['tenant_id → tenant_id', 'customer_id → id'])
  expect((await foreign.nth(1).boundingBox())!.y).toBeGreaterThan(
    (await foreign.nth(0).boundingBox())!.y,
  )
  await shot(page, 'actions-foreign-key-lines')
  await page.getByRole('tab', { name: '索引', exact: true }).click()
  const index = page
    .locator('tr')
    .filter({ hasText: 'idx_expression_example' })
    .locator('.structure-column-list > div')
  await expect(index).toHaveText([
    "lower(coalesce(customer_name, 'long synthetic expression for wrapping')) DESC",
    'order_id ASC',
    'total_amount [包含列]',
  ])
  await shot(page, 'actions-index-lines')
  await page.getByRole('tab', { name: '原始定义', exact: true }).click()
  await expect(page.getByRole('button', { name: '复制定义', exact: true })).toHaveCount(0)
  await expect(page.locator('.definition-code')).toContainText('CREATE TABLE')
  expect(
    await page.locator('.definition-code').evaluate((e) => getComputedStyle(e).userSelect),
  ).not.toBe('none')
})

test('native zoom at 125 and 150 percent keeps the action toolbar and preview footer usable', async () => {
  const metrics = []
  for (const zoom of [1.25, 1.5]) {
    const profile = path.join(process.env.IDICT_REPORT_ROOT!, 'actions-zoom-profile-' + zoom)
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
        const settings = (
          globalThis as unknown as {
            chrome: {
              settingsPrivate: { setDefaultZoom: (value: number, callback: () => void) => void }
            }
          }
        ).chrome.settingsPrivate
        await new Promise<void>((resolve) => settings.setDefaultZoom(value, resolve))
      }, zoom)
      await login(page)
      const geometry = await page.evaluate(() => ({
        width: innerWidth,
        height: innerHeight,
        dpr: devicePixelRatio,
      }))
      expect(geometry.dpr).toBeCloseTo(zoom, 1)
      metrics.push({ zoom, ...geometry })
      await toolbar(page)
      await openPreview(page)
      await previewGap(page)
      await expect(page.locator('.preview-actions button').last()).toBeInViewport({ ratio: 1 })
      // Capture physical pixels: Playwright's regular screenshot clips native zoom viewports.
      const cdp = await context.newCDPSession(page)
      const capture = await cdp.send('Page.captureScreenshot', {
        format: 'png',
        captureBeyondViewport: false,
      })
      fs.writeFileSync(
        path.join(process.env.IDICT_REPORT_ROOT!, 'actions-native-zoom-' + zoom + '.png'),
        Buffer.from(capture.data, 'base64'),
      )
      await cdp.detach()
    } finally {
      await context.close()
    }
  }
  fs.writeFileSync(
    path.join(process.env.IDICT_REPORT_ROOT!, 'actions-zoom.json'),
    JSON.stringify(metrics, null, 2),
  )
})
