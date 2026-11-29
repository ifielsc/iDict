// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
import {
  test,
  expect,
  chromium,
  type APIRequestContext,
  type Page,
  type Locator,
} from '@playwright/test'
import fs from 'node:fs'
import { execFileSync } from 'node:child_process'
import path from 'node:path'
import { randomUUID } from 'node:crypto'

test.skip(
  process.env.IDICT_IDENTITY_FIXTURE !== 'isolated',
  'Requires the registered isolated identity test environment',
)
test.setTimeout(180000)
test.use({ actionTimeout: 10000 })
const properties = fs.readFileSync(process.env.IDICT_CREDENTIAL_FILE!, 'utf8')
const adminName = properties.match(/^idict\.bootstrap\.username=(.+)$/m)![1].trim()
const adminPassword = properties.match(/^idict\.bootstrap\.password=(.+)$/m)![1].trim()
const reports = process.env.IDICT_REPORT_ROOT!
const suffix = Date.now().toString().slice(-9)
const memberLogin = 'identity_' + suffix
const fixturePassword = randomUUID()
const sourceName = '权限演示库 · 研发数据集成与业务分析平台 ' + suffix
let control: APIRequestContext,
  roleId: string,
  sourceId: string,
  memberId: string,
  previewObjectId: string
const userIds: string[] = []

async function loginRequest(
  request: APIRequestContext,
  name = adminName,
  password = adminPassword,
) {
  const init = (await (await request.get('/api/auth/session')).json()).data
  const result = await request.post('/api/auth/login', {
    headers: { 'X-Idict-CSRF': init.csrfToken },
    data: { loginName: name, password },
  })
  expect(result.status()).toBe(200)
}
async function api<T>(
  request: APIRequestContext,
  url: string,
  method = 'GET',
  data?: unknown,
): Promise<T> {
  const init = (await (await request.get('/api/auth/session')).json()).data
  const result = await request.fetch('/api' + url, {
    method,
    data,
    headers: { 'X-Idict-CSRF': init.csrfToken },
  })
  expect(result.status(), method + ' ' + url).toBeLessThan(300)
  return (await result.json()).data as T
}
async function login(
  page: Page,
  route = '/admin/users',
  name = adminName,
  password = adminPassword,
) {
  await loginRequest(page.request, name, password)
  await page.goto(route)
  if ((await page.getByTestId('locale').getAttribute('aria-label')) === 'Switch language')
    await page.getByTestId('locale').click()
  await expect(page.locator('.workspace')).toBeVisible()
}
async function select(page: Page, locator: Locator, text: string) {
  await locator.click()
  await page.locator('.n-base-select-menu:visible').getByText(text, { exact: true }).click()
}
async function shot(page: Page, name: string) {
  await page.mouse.move(3, 3)
  await page.screenshot({ path: path.join(reports, name + '.png'), animations: 'disabled' })
}
async function reachable(locator: Locator) {
  await locator.scrollIntoViewIfNeeded()
  await expect
    .poll(async () =>
      locator.evaluate((element) => {
        const r = element.getBoundingClientRect()
        let top = 0,
          bottom = innerHeight,
          left = 0,
          right = innerWidth
        for (let p = element.parentElement; p; p = p.parentElement) {
          const c = getComputedStyle(p),
            b = p.getBoundingClientRect()
          if (/auto|scroll|hidden|clip/.test(c.overflowY)) {
            top = Math.max(top, b.top)
            bottom = Math.min(bottom, b.bottom)
          }
          if (/auto|scroll|hidden|clip/.test(c.overflowX)) {
            left = Math.max(left, b.left)
            right = Math.min(right, b.right)
          }
        }
        return Math.max(top - r.top, r.bottom - bottom, left - r.left, r.right - right)
      }),
    )
    .toBeLessThanOrEqual(1)
}
async function openMember(page: Page) {
  await page
    .getByRole('row')
    .filter({ has: page.getByRole('button', { name: memberLogin, exact: true }) })
    .getByRole('button', { name: '编辑', exact: true })
    .click()
  await expect(page.getByLabel('显示名称', { exact: true })).toBeVisible()
}
async function openGrants(page: Page) {
  await page.goto('/admin/roles')
  await page
    .getByRole('row')
    .filter({ hasText: 'IDENTITY_' + suffix })
    .getByRole('button', { name: '资源权限', exact: true })
    .click()
  await expect(page.getByRole('tab', { name: '授权规则', exact: true })).toBeVisible()
}

test.beforeAll(async ({ playwright }) => {
  control = await playwright.request.newContext({ baseURL: process.env.IDICT_WEB_URL })
  await loginRequest(control)
  roleId = (
    await api<{ id: string }>(control, '/admin/roles', 'POST', {
      code: 'IDENTITY_' + suffix,
      name: '研发只读',
      enabled: true,
    })
  ).id
  sourceId = (
    await api<{ id: string }>(control, '/datasources', 'POST', {
      name: sourceName,
      enabled: false,
      databaseType: 'POSTGRESQL',
      host: '127.0.0.1',
      port: 9,
      databaseName: 'identity_fixture',
      schemaName: 'public',
      username: 'fixture_reader',
      credentialAction: 'REPLACE',
      password: randomUUID(),
      tls: false,
    })
  ).id
  if (process.env.IDICT_IDENTITY_PLATFORM_DB) {
    previewObjectId = JSON.parse(
      execFileSync(
        'python',
        ['tests/fixtures/seed-identity.py', process.env.IDICT_IDENTITY_PLATFORM_DB, sourceId],
        { encoding: 'utf8' },
      ),
    ).objectId
  }
  for (const [index, displayName] of ['林晓', '陈语', '周宁'].entries()) {
    const user = await api<{ id: string }>(control, '/admin/users', 'POST', {
      loginName: index === 0 ? memberLogin : memberLogin + '_' + index,
      password: fixturePassword,
      enabled: true,
      locale: 'zh-CN',
      roleIds: [roleId],
      displayName,
      department: index ? '研发部' : '数据平台部',
      phone: '010-5550-010' + index,
      email: 'demo' + index + '.' + suffix + '@example.com',
      remark: '管理员备注',
    })
    userIds.push(user.id)
  }
  memberId = userIds[0]!
  fs.writeFileSync(
    path.join(reports, 'fixture-identities.json'),
    JSON.stringify({ sourceId, roleId, userIds, memberLogin }, null, 2),
  )
})
test.afterAll(async () => {
  if (!control) return
  for (const id of userIds) await api(control, '/admin/users/' + id, 'DELETE')
  if (roleId) await api(control, '/admin/roles/' + roleId, 'DELETE')
  if (sourceId) {
    const preview = await api<{ confirmationToken: string }>(
      control,
      '/datasources/' + sourceId + '/delete-summary',
    )
    await api(control, '/datasources/' + sourceId, 'DELETE', {
      confirmationToken: preview.confirmationToken,
    })
  }
  await control.dispose()
})

test('profiles, filters and password commands work through the real browser and server', async ({
  page,
  browser,
}) => {
  const errors: string[] = []
  page.on('pageerror', (e) => errors.push(e.message))
  await login(page)
  await expect(page.getByRole('columnheader', { name: '更新时间', exact: true })).toHaveCount(0)
  await expect(page.getByRole('button', { name: '重置', exact: true })).toHaveCount(0)
  await expect(page.getByRole('columnheader', { name: '联系方式', exact: true })).toHaveCount(0)
  for (const term of ['demo0.' + suffix + '@example.com', '010-5550-0100']) {
    await page.getByLabel('搜索', { exact: true }).fill(term)
    await page.getByRole('button', { name: '搜索', exact: true }).click()
    await expect(page.locator('tbody tr')).toHaveCount(0)
  }
  await page.getByLabel('搜索', { exact: true }).fill('数据平台部')
  await page.getByRole('button', { name: '搜索', exact: true }).click()
  await expect(page.locator('tbody tr')).toHaveCount(1)
  await openMember(page)
  const drawer = page.locator('.n-drawer')
  await drawer.getByLabel('显示名称', { exact: true }).fill('林晓（更新）')
  await drawer.getByLabel('部门', { exact: true }).fill('数据平台部（更新）')
  await drawer.getByRole('button', { name: '保存', exact: true }).click()
  await expect(drawer).toHaveCount(0)
  await expect(
    page
      .getByRole('row')
      .filter({ has: page.getByRole('button', { name: memberLogin, exact: true }) }),
  ).toContainText('林晓（更新）')
  await openMember(page)
  await page.getByRole('tab', { name: '设置密码', exact: true }).click()
  const changed = randomUUID()
  await page.getByLabel('新密码', { exact: true }).fill(changed)
  await page.getByLabel('确认密码', { exact: true }).fill('does-not-match')
  await page.getByRole('button', { name: '保存密码', exact: true }).click()
  await expect(page.getByText('两次输入的新密码不一致。', { exact: true })).toBeVisible()
  await page.getByLabel('确认密码', { exact: true }).fill(changed)
  await page.getByRole('button', { name: '保存密码', exact: true }).click()
  await expect(drawer).toHaveCount(0)
  const context = await browser.newContext()
  const self = await context.newPage()
  try {
    await login(self, '/portal', memberLogin, changed)
    await self.locator('.account-menu-button:visible').click()
    await expect(self.getByRole('menuitem')).toHaveCount(2)
    await expect(self.getByRole('menuitem', { name: '个人资料', exact: true })).toHaveCount(0)
    await expect(self.locator('.account-menu-name')).toHaveText('林晓（更新）')
    await self.getByRole('menuitem', { name: '修改密码', exact: true }).click()
    await self.getByLabel('原密码', { exact: true }).fill('incorrect')
    const ownPassword = randomUUID()
    await self.getByLabel('新密码', { exact: true }).fill(ownPassword)
    await self.getByLabel('确认密码', { exact: true }).fill(ownPassword)
    await self.getByRole('button', { name: '保存密码', exact: true }).click()
    await expect(self.getByRole('alert')).toContainText('原密码不正确')
    await expect(self.getByLabel('原密码', { exact: true })).toHaveValue('')
    await self.getByLabel('原密码', { exact: true }).fill(changed)
    await self.getByLabel('新密码', { exact: true }).fill(ownPassword)
    await self.getByLabel('确认密码', { exact: true }).fill(ownPassword)
    await self.getByRole('button', { name: '保存密码', exact: true }).click()
    await expect(self).toHaveURL(/\/login$/)
    await loginRequest(self.request, memberLogin, ownPassword)
    expect((await self.request.get('/api/admin/users')).status()).toBe(403)
  } finally {
    await context.close()
  }
  expect(errors).toEqual([])
})

test('batch grants group actions, retain denies and show compact prerequisite previews', async ({
  page,
}) => {
  test.skip(!process.env.IDICT_IDENTITY_PLATFORM_DB, 'Requires isolated synthetic metadata fixture')
  await login(page)
  await openGrants(page)
  const drawer = page.locator('.n-drawer')
  await expect(drawer.locator('.identity-subtitle')).toHaveText('研发只读 · IDENTITY_' + suffix)
  expect((await drawer.boundingBox())!.width).toBe(600)
  await drawer.getByRole('button', { name: /添加授权/ }).click()
  await expect(drawer.locator('.permission-rules')).toBeHidden()
  await expect(drawer.getByRole('checkbox')).toHaveCount(6)
  await select(page, page.getByTestId('grant-source'), sourceName)
  await drawer.getByRole('checkbox', { name: '全选', exact: true }).click()
  await expect(drawer.getByText('已选 5 项')).toBeVisible()
  await shot(page, 'permission-batch-editor')
  await drawer.getByRole('button', { name: '保存权限', exact: true }).click()
  await expect(drawer.locator('.permission-editor')).toHaveCount(0)
  await expect(drawer.locator('tbody tr')).toHaveCount(1)
  await expect(drawer.locator('tbody .n-tag')).toHaveCount(6)
  const grants = await api<{ id: string; revision: string; action: string }[]>(
    control,
    '/admin/roles/' + roleId + '/grants',
  )
  expect(grants).toHaveLength(5)
  const duplicate = await api<{ skipped: number }>(
    control,
    '/admin/roles/' + roleId + '/grants/batch',
    'POST',
    {
      actions: ['RESOURCE_READ', 'QUERY_EXECUTE'],
      effect: 'ALLOW',
      scopeType: 'DATASOURCE',
      sourceId,
    },
  )
  expect(duplicate.skipped).toBe(2)
  await drawer.getByRole('tab', { name: '权限预览', exact: true }).click()
  await page.getByTestId('preview-user').click()
  await page
    .locator('.n-base-select-menu:visible')
    .getByText(new RegExp(memberLogin + '$'))
    .click()
  await select(page, drawer.getByLabel('动作', { exact: true }), '执行查询')
  await select(page, drawer.getByLabel('数据源', { exact: true }), sourceName)
  await select(page, page.getByTestId('preview-object'), 'public.preview_table')
  await drawer.getByRole('button', { name: '预览', exact: true }).click()
  await expect(drawer.getByText('允许 · 匹配允许', { exact: true })).toBeVisible()
  await expect(drawer.locator('.permission-match-resource > span')).toHaveText([
    '数据源：' + sourceName,
    '数据源：' + sourceName,
  ])
  await expect(drawer.locator('.permission-matches').last()).toContainText('研发只读')
  await shot(page, 'identity-permission-preview')
  await drawer.getByRole('tab', { name: '授权规则', exact: true }).click()
  await drawer.getByRole('button', { name: '编辑', exact: true }).click()
  await expect(drawer.getByLabel('范围', { exact: true }).locator('.n-base-selection')).toHaveClass(
    /n-base-selection--disabled/,
  )
  await drawer.getByRole('checkbox', { name: '全选', exact: true }).click()
  await drawer.getByRole('checkbox', { name: '执行查询', exact: true }).click()
  await expect(drawer.getByRole('button', { name: '补选查看结构' })).toBeVisible()
  await drawer.getByRole('button', { name: '补选查看结构' }).click()
  await expect(drawer.getByRole('checkbox', { name: '查看结构', exact: true })).toBeChecked()
  await drawer.getByRole('button', { name: '保存权限', exact: true }).click()
  await expect(drawer.locator('tbody tr')).toHaveCount(1)
  await drawer.getByRole('button', { name: /添加授权/ }).click()
  await select(page, page.getByTestId('grant-source'), sourceName)
  await drawer.locator('.permission-editor').getByText('拒绝', { exact: true }).click()
  await drawer.getByRole('checkbox', { name: '查看结构', exact: true }).click()
  await drawer.getByRole('checkbox', { name: '执行查询', exact: true }).click()
  await drawer.getByRole('button', { name: '保存权限', exact: true }).click()
  await expect(drawer.locator('tbody tr')).toHaveCount(2)
  await drawer.getByRole('tab', { name: '权限预览', exact: true }).click()
  await drawer.getByRole('button', { name: '预览', exact: true }).click()
  await expect(
    drawer.locator('.permission-preview').getByText('拒绝 · 显式拒绝优先', { exact: true }),
  ).toBeVisible()
  await select(page, drawer.getByLabel('动作', { exact: true }), '系统管理')
  await drawer.getByRole('button', { name: '预览', exact: true }).click()
  await expect(drawer.getByText(/此操作仅限系统管理员/)).toBeVisible()
  await drawer.getByRole('tab', { name: '授权规则', exact: true }).click()
  for (const _ of [1, 2]) {
    await drawer.getByRole('button', { name: '撤销授权', exact: true }).first().click()
    await page.locator('.n-dialog').getByRole('button', { name: '撤销授权', exact: true }).click()
    await expect(drawer.locator('tbody tr')).toHaveCount(2 - _)
  }
  expect(previewObjectId).toBeTruthy()
})

test('built-in role names stay localized while user language is changed only from the header', async ({
  page,
}) => {
  await login(page, '/admin/roles')
  const row = page.getByRole('row').filter({ hasText: 'VIEWER' })
  await expect(row).toContainText('查看者')
  await row.getByRole('button', { name: '编辑', exact: true }).click()
  await expect(page.getByLabel('角色名称', { exact: true })).toHaveValue('查看者')
  await page.getByTestId('locale').click()
  await expect(page.getByLabel('Role name', { exact: true })).toHaveValue('Viewer')
  await page.getByTestId('locale').click()
  await page.getByRole('button', { name: '保存', exact: true }).click()
  expect((await api<{ name: string }>(control, '/admin/roles/2')).name).toBe('Viewer')
  await page.goto('/admin/users')
  await openMember(page)
  const drawer = page.locator('.n-drawer')
  await expect(drawer.getByText('默认语言', { exact: true })).toHaveCount(0)
  await expect(drawer.getByLabel('语言', { exact: true })).toHaveCount(0)
  const profile = await api<{ revision: string }>(control, '/admin/users/' + memberId)
  await drawer.getByLabel('部门', { exact: true }).fill('语言偏好保留验证')
  await drawer.getByRole('button', { name: '保存', exact: true }).click()
  await expect(drawer).toHaveCount(0)
  expect((await api<{ revision: string }>(control, '/admin/users/' + memberId)).revision).not.toBe(
    profile.revision,
  )
  await page.getByTestId('locale').click()
  await expect
    .poll(async () => (await api<{ locale: string }>(page.request, '/auth/me')).locale)
    .toBe('en')
  await page.getByTestId('locale').click()
  await expect
    .poll(async () => (await api<{ locale: string }>(page.request, '/auth/me')).locale)
    .toBe('zh-CN')
})

test('lists and drawers fit phone, short and wide windows with both themes and languages', async ({
  page,
}) => {
  await login(page)
  for (const viewport of [
    { width: 390, height: 844 },
    { width: 768, height: 600 },
    { width: 1024, height: 640 },
    { width: 1366, height: 768 },
    { width: 1920, height: 1080 },
  ]) {
    await page.setViewportSize(viewport)
    await page.goto('/admin/users')
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
    await shot(page, 'identity-users-' + viewport.width)
    await openMember(page)
    const drawer = page.locator('.n-drawer')
    await reachable(drawer.getByRole('button', { name: '保存', exact: true }))
    await reachable(drawer.getByLabel('邮箱', { exact: true }))
    await shot(page, 'identity-editor-' + viewport.width)
    await drawer.getByRole('button', { name: '取消', exact: true }).click()
    await openGrants(page)
    await page
      .locator('.n-drawer')
      .getByRole('button', { name: /添加授权/ })
      .click()
    await reachable(page.getByTestId('grant-source'))
    await reachable(page.getByRole('button', { name: '保存权限', exact: true }))
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
    await shot(page, 'identity-grants-' + viewport.width)
    await page.getByTestId('locale').click()
    await page.getByTestId('theme').click()
    await reachable(page.getByRole('button', { name: 'Save permission', exact: true }))
    await shot(page, 'identity-grants-en-dark-' + viewport.width)
    await page.getByTestId('locale').click()
    await page.getByTestId('theme').click()
    await page.locator('.n-drawer').getByRole('button', { name: '取消', exact: true }).click()
    await page.locator('.n-drawer').getByRole('button', { name: '关闭', exact: true }).click()
    await expect(page.getByRole('columnheader', { name: '更新时间', exact: true })).toHaveCount(0)
    const inline = await page.locator('.identity-row-actions').evaluateAll((elements) =>
      elements.every((e) => {
        const tops = Array.from(e.children).map((c) => c.getBoundingClientRect().top)
        return Math.max(...tops) - Math.min(...tops) < 2
      }),
    )
    expect(inline).toBe(true)
  }
})

test('account logout protects password drafts and old list detail responses cannot open the new page', async ({
  page,
}) => {
  await login(page)
  await page.setViewportSize({ width: 390, height: 844 })
  await page.locator('.account-menu-button:visible').click()
  await page.getByRole('menuitem', { name: '修改密码', exact: true }).click()
  await page.getByLabel('原密码', { exact: true }).fill('unsaved-password')
  await page.locator('.account-menu-button:visible').click()
  await page.getByRole('menuitem', { name: '退出登录', exact: true }).click()
  await page.getByRole('button', { name: '继续编辑', exact: true }).click()
  await expect(page.getByLabel('原密码', { exact: true })).toHaveValue('unsaved-password')
  expect((await page.request.get('/api/auth/me')).status()).toBe(200)
  await page.locator('.n-drawer').getByRole('button', { name: '取消', exact: true }).click()
  await page.getByRole('button', { name: '放弃修改', exact: true }).click()
  await page.setViewportSize({ width: 1366, height: 768 })
  let release: (() => void) | undefined
  const wait = new Promise<void>((resolve) => {
    release = resolve
  })
  await page.route('**/api/admin/users/' + memberId, async (route) => {
    const response = await route.fetch()
    await wait
    await route.fulfill({ response })
  })
  await page
    .getByRole('row')
    .filter({ has: page.getByRole('button', { name: memberLogin, exact: true }) })
    .getByRole('button', { name: '编辑', exact: true })
    .click()
  await page.getByRole('link', { name: '角色管理', exact: true }).click()
  release!()
  await expect(page.getByRole('heading', { name: '角色管理', exact: true })).toBeVisible()
  await expect(page.locator('.n-drawer')).toHaveCount(0)
})

test('shell reserves the logo, collapses from the footer and supports hover and keyboard menus', async ({
  page,
}) => {
  await login(page, '/admin')
  await expect(page.getByText('管理工作空间', { exact: true })).toHaveCount(0)
  await expect(page.locator('.brand-copy small')).toHaveText('数据字典管理平台')
  await expect(page.locator('.brand-logo-slot')).toBeEmpty()
  await expect(page.locator('.sidebar-user button, .sidebar-user a')).toHaveCount(0)
  expect((await page.locator('.sidebar').boundingBox())!.width).toBe(240)
  await page.getByRole('button', { name: '收起导航', exact: true }).click()
  expect((await page.locator('.sidebar').boundingBox())!.width).toBe(64)
  await page.getByRole('button', { name: '展开导航', exact: true }).click()
  expect((await page.locator('.sidebar').boundingBox())!.width).toBe(240)
  const menu = page.locator('.account-menu-button')
  await expect(menu.locator('.account-menu-name')).toHaveText(adminName)
  await menu.hover()
  await expect(page.getByRole('menuitem')).toHaveCount(2)
  await page.getByRole('menuitem', { name: '修改密码', exact: true }).hover()
  await expect(page.getByRole('menuitem', { name: '退出登录', exact: true })).toBeVisible()
  await shot(page, 'layout-overview-menu')
  await page.locator('h1').hover()
  await expect(page.getByRole('menuitem')).toHaveCount(0)
  await menu.focus()
  await page.keyboard.press('Enter')
  await expect(page.getByRole('menuitem')).toHaveCount(2)
  await page.keyboard.press('ArrowDown')
  await page.keyboard.press('Enter')
  await expect(page.getByLabel('原密码', { exact: true })).toBeVisible()
  await page.locator('.n-drawer').getByRole('button', { name: '取消', exact: true }).click()
  await page.setViewportSize({ width: 390, height: 844 })
  await page.getByRole('button', { name: '切换导航', exact: true }).click()
  await expect(page.locator('.sidebar')).toBeVisible()
  await page.getByRole('link', { name: '用户管理', exact: true }).click()
  await expect(page.locator('.sidebar')).toBeHidden()
  await expect(page.getByRole('heading', { name: '用户管理', exact: true })).toBeVisible()
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
})

test('native Edge zoom 125 and 150 percent keeps user and permission footer controls reachable', async () => {
  const metrics = []
  for (const zoom of [1.25, 1.5]) {
    const profile = path.join(reports, 'identity-zoom-' + zoom)
    const context = await chromium.launchPersistentContext(profile, {
      channel: 'msedge',
      headless: true,
      viewport: null,
      baseURL: process.env.IDICT_WEB_URL,
      args: ['--window-size=1366,768'],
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
      const measurement = await page.evaluate(() => ({
        width: innerWidth,
        height: innerHeight,
        dpr: devicePixelRatio,
      }))
      expect(measurement.dpr).toBeCloseTo(zoom, 1)
      metrics.push({ zoom, ...measurement })
      await openMember(page)
      await reachable(page.getByLabel('邮箱', { exact: true }))
      await reachable(page.getByRole('button', { name: '保存', exact: true }))
      await shot(page, 'identity-native-user-' + zoom)
      await page.locator('.n-drawer').getByRole('button', { name: '取消', exact: true }).click()
      await openGrants(page)
      await page
        .locator('.n-drawer')
        .getByRole('button', { name: /添加授权/ })
        .click()
      await reachable(page.getByTestId('grant-source'))
      await reachable(page.getByRole('button', { name: '保存权限', exact: true }))
      await shot(page, 'identity-native-grants-' + zoom)
    } finally {
      await context.close()
    }
  }
  fs.writeFileSync(
    path.join(reports, 'identity-native-zoom.json'),
    JSON.stringify(metrics, null, 2),
  )
})
