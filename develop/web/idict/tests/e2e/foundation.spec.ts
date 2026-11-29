// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
import { test, expect, type Page } from '@playwright/test'
import fs from 'node:fs'
import path from 'node:path'
const credentials = process.env.IDICT_CREDENTIAL_FILE
if (!credentials)
  throw new Error('Set IDICT_CREDENTIAL_FILE to the environment bootstrap properties')
const properties = fs.readFileSync(credentials, 'utf8')
const password = properties.match(/^idict\.bootstrap\.password=(.+)$/m)![1].trim()
const username = properties.match(/^idict\.bootstrap\.username=(.+)$/m)![1].trim()
const reportRoot = process.env.IDICT_REPORT_ROOT!
async function signIn(page: Page, name = username, secret = password) {
  await page.goto('/login')
  await page.getByLabel('登录名', { exact: true }).fill(name)
  await page.getByLabel('密码', { exact: true }).fill(secret)
  await page.getByRole('button', { name: '登录', exact: true }).click()
  await expect(page).toHaveURL(name === username ? /\/admin$/ : /\/portal$/)
  if ((await page.getByTestId('locale').getAttribute('aria-label')) === 'Switch language')
    await page.getByTestId('locale').click()
}
test('administrator CRUD, bilingual drafts, navigation guard, and viewer boundary', async ({
  page,
}) => {
  const errors: string[] = []
  page.on('pageerror', (error) => errors.push(error.message))
  const suffix = Date.now().toString().slice(-9)
  const roleCode = 'REVIEW_' + suffix,
    member = 'member' + suffix
  await signIn(page)
  await expect(page.getByRole('heading', { name: '概览', exact: true })).toBeVisible()
  await page.screenshot({
    path: path.join(reportRoot, 'admin-overview.png'),
    fullPage: true,
    animations: 'disabled',
  })
  await page.getByRole('link', { name: '角色管理' }).click()
  await page.getByRole('button', { name: '新增角色' }).click()
  await page.getByLabel('角色代码', { exact: true }).fill(roleCode)
  await page.getByLabel('角色名称', { exact: true }).fill('审核角色')
  await page.getByTestId('locale').last().click()
  await expect(page.getByLabel('Role name', { exact: true })).toHaveValue('审核角色')
  await page.getByTestId('theme').last().click()
  await expect(page.getByLabel('Role code', { exact: true })).toHaveValue(roleCode)
  await page.getByRole('button', { name: 'Cancel', exact: true }).click()
  await page.getByRole('button', { name: 'Keep editing', exact: true }).click()
  await expect(page.getByLabel('Role name', { exact: true })).toHaveValue('审核角色')
  await page.getByRole('button', { name: 'Save', exact: true }).click()
  await expect(page.getByRole('cell', { name: roleCode, exact: true })).toBeVisible()
  await page.screenshot({
    path: path.join(reportRoot, 'roles-en-dark.png'),
    fullPage: true,
    animations: 'disabled',
  })
  const roleRow = page.getByRole('row').filter({ hasText: roleCode })
  await roleRow.getByRole('button', { name: 'Edit', exact: true }).click()
  await page.getByLabel('Role name', { exact: true }).fill('Reviewer')
  await page.getByRole('button', { name: 'Save', exact: true }).click()
  await expect(roleRow).toContainText('Reviewer')
  await roleRow.getByRole('button', { name: 'Delete', exact: true }).click()
  await page.getByRole('dialog').getByRole('button', { name: 'Delete', exact: true }).click()
  await expect(roleRow).toHaveCount(0)
  await page.getByTestId('locale').click()
  await page.getByTestId('theme').click()
  await page.getByRole('link', { name: '用户管理' }).click()
  await page.getByRole('button', { name: '新增用户' }).click()
  await page.getByLabel('登录名', { exact: true }).fill(member)
  await page.getByLabel('初始密码', { exact: true }).fill('Synthetic-only-' + suffix)
  await page.getByLabel('确认密码', { exact: true }).fill('Synthetic-only-' + suffix)
  await page.getByRole('button', { name: '保存', exact: true }).click()
  await expect(page.getByRole('cell', { name: member, exact: true }).first()).toBeVisible()
  await page.screenshot({
    path: path.join(reportRoot, 'users-zh-light.png'),
    fullPage: true,
    animations: 'disabled',
  })
  await page
    .getByRole('button', { name: '当前用户菜单', exact: true })
    .filter({ visible: true })
    .click()
  await page.getByRole('menuitem', { name: '退出登录', exact: true }).click()
  await expect(page).toHaveURL(/\/login(?:\?logout=1)?$/)
  await signIn(page, member, 'Synthetic-only-' + suffix)
  await expect(page.getByRole('heading', { name: '搜索数据字典', exact: true })).toBeVisible()
  expect(await page.evaluate(async () => (await fetch('/api/admin/users')).status)).toBe(403)
  expect(await page.evaluate(async () => (await fetch('/api/datasources')).status)).toBe(200)
  expect(await page.evaluate(async () => (await fetch('/api/catalog/objects/1')).status)).toBe(404)
  await page.goto('/admin/users')
  await expect(page).toHaveURL(/\/portal$/)
  await page.screenshot({
    path: path.join(reportRoot, 'portal-viewer.png'),
    fullPage: true,
    animations: 'disabled',
  })
  await page
    .getByRole('button', { name: '当前用户菜单', exact: true })
    .filter({ visible: true })
    .click()
  await page.getByRole('menuitem', { name: '退出登录', exact: true }).click()
  await signIn(page)
  await page.getByRole('link', { name: '用户管理' }).click()
  const memberRow = page.getByRole('row').filter({ hasText: member })
  await memberRow.getByRole('button', { name: '删除', exact: true }).click()
  await page.getByRole('dialog').getByRole('button', { name: '删除', exact: true }).click()
  await expect(memberRow).toHaveCount(0)
  expect(errors).toEqual([])
})
test('login renders in Chinese, English, and a narrow viewport', async ({ page }) => {
  await page.goto('/login')
  await page.screenshot({
    path: path.join(reportRoot, 'login-zh.png'),
    fullPage: true,
    animations: 'disabled',
  })
  await page.getByTestId('locale').click()
  await expect(page.getByRole('heading', { name: 'Sign in', exact: true })).toBeVisible()
  await page.setViewportSize({ width: 390, height: 844 })
  await page.screenshot({
    path: path.join(reportRoot, 'login-mobile-en.png'),
    fullPage: true,
    animations: 'disabled',
  })
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(
    true,
  )
})
