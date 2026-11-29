// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
import { test, expect, type Page } from '@playwright/test'
import fs from 'node:fs'
import path from 'node:path'
import { execFileSync } from 'node:child_process'
import type { SourceDTO } from '../../src/modules/datasource/public/contracts'
import type { Task, ObjectSummary, Difference } from '../../src/modules/catalog/model/contracts'
import type { Page as PageResult } from '../../src/shared/api/http'

const fixtureRoot = process.env.IDICT_FIXTURE_ROOT
const reports = process.env.IDICT_REPORT_ROOT!
test.skip(!fixtureRoot, 'Requires registered independent source fixtures')
const properties = fs.readFileSync(process.env.IDICT_CREDENTIAL_FILE!, 'utf8')
const password = properties.match(/^idict\.bootstrap\.password=(.+)$/m)![1].trim()
const username = properties.match(/^idict\.bootstrap\.username=(.+)$/m)![1].trim()
const secrets = fixtureRoot
  ? JSON.parse(fs.readFileSync(path.join(fixtureRoot, 'secrets/source-fixtures.json'), 'utf8'))
  : {}
async function login(page: Page) {
  await page.goto('/login')
  await page.getByLabel('登录名', { exact: true }).fill(username)
  await page.getByLabel('密码', { exact: true }).fill(password)
  await page.getByRole('button', { name: '登录', exact: true }).click()
  await expect(page).toHaveURL(/\/admin$/)
  if ((await page.getByTestId('locale').getAttribute('aria-label')) === 'Switch language')
    await page.getByTestId('locale').click()
}
async function request<T>(page: Page, url: string, method = 'GET', data?: unknown): Promise<T> {
  const session = (await (await page.request.get('/api/auth/session')).json()).data
  const response = await page.request.fetch('/api' + url, {
    method,
    data,
    headers: { 'X-Idict-CSRF': session.csrfToken },
  })
  // Avoid serializing submitted credentials into assertion reports.
  expect(response.status(), method + ' ' + url).toBeLessThan(300)
  return (await response.json()).data as T
}
async function sync(page: Page, source: string) {
  const { taskId } = await request<{ taskId: string }>(
    page,
    '/datasources/' + source + '/sync',
    'POST',
    {},
  )
  await expect
    .poll(async () => (await request<Task>(page, '/task-runs/' + taskId)).status, {
      timeout: 30000,
    })
    .not.toBe('RUNNING')
  await expect
    .poll(async () => (await request<Task>(page, '/task-runs/' + taskId)).warningCode, {
      timeout: 10000,
    })
    .toBeNull()
  return request<Task>(page, '/task-runs/' + taskId)
}
async function remove(page: Page, id: string) {
  const preview = await request<{ confirmationToken: string }>(
    page,
    '/datasources/' + id + '/delete-summary',
  )
  await request(page, '/datasources/' + id, 'DELETE', {
    confirmationToken: preview.confirmationToken,
  })
}

test('MySQL source form, bilingual draft, metadata details, difference log and deletion', async ({
  page,
}) => {
  test.setTimeout(90000)
  const errors: string[] = []
  page.on('pageerror', (e) => errors.push(e.message))
  const name = 'MySQL 演示 ' + Date.now()
  await login(page)
  await page.getByRole('link', { name: '数据源' }).click()
  await page.getByRole('button', { name: '新增数据源' }).click()
  await page.getByLabel('数据源名称', { exact: true }).fill(name)
  await page.getByLabel('主机', { exact: true }).fill('127.0.0.1')
  await page.getByLabel('端口', { exact: true }).fill('13362')
  await page.getByLabel('数据库 / 服务名', { exact: true }).fill('idict_fixture')
  await page.getByLabel('连接账号', { exact: true }).fill('idict_reader')
  await page.getByLabel('密码', { exact: true }).fill(secrets.mysqlReader)
  await page.getByRole('switch', { name: '校验证书的 TLS 连接' }).click()
  await page.getByTestId('locale').last().click()
  await expect(page.getByLabel('Source name', { exact: true })).toHaveValue(name)
  await page.getByTestId('theme').last().click()
  await page.getByRole('button', { name: 'Save', exact: true }).click()
  const row = page.getByRole('row').filter({ hasText: name })
  await expect(row).toBeVisible()
  await row.getByRole('button', { name: 'Synchronize', exact: true }).click()
  await expect(page.getByText('Succeeded', { exact: true })).toBeVisible({ timeout: 30000 })
  await page.getByRole('button', { name: 'Difference log', exact: true }).first().click()
  await expect(page.getByRole('cell', { name: 'Added', exact: true }).first()).toBeVisible()
  await page.keyboard.press('Escape')
  await page.getByText('Current objects', { exact: true }).click()
  await page.getByRole('button', { name: 'orders', exact: true }).click()
  await expect(page.getByRole('cell', { name: 'decimal(15,3)', exact: true })).toBeVisible()
  await page.screenshot({
    path: path.join(reports, 'mysql-columns-en-dark.png'),
    fullPage: true,
    animations: 'disabled',
  })
  await page.getByText('Constraints', { exact: true }).click()
  await expect(
    page.getByText('1. tenant_id → tenant_id; 2. parent_id → id', { exact: true }),
  ).toBeVisible()
  await page.keyboard.press('Escape')
  await expect(page.getByTestId('locale')).toHaveCount(1)
  await page.getByTestId('locale').click()
  await page.getByTestId('theme').click()
  await page.getByRole('button', { name: '返回数据源', exact: true }).click()
  await row.getByRole('button', { name: '删除', exact: true }).click()
  await expect(page.getByText('删除整个数据源', { exact: true }).first()).toBeVisible()
  await page.screenshot({
    path: path.join(reports, 'source-delete-preview-zh.png'),
    fullPage: true,
    animations: 'disabled',
  })
  await page.getByRole('button', { name: '删除整个数据源', exact: true }).click()
  await expect(row).toHaveCount(0)
  expect(errors).toEqual([])
})

test('PostgreSQL real incremental add/change/delete and failed connection preserves metadata', async ({
  page,
}) => {
  test.setTimeout(120000)
  test.skip(!process.env.IDICT_PSQL, 'Requires the fixture owner CLI for synthetic DDL')
  await login(page)
  const table = 'e2e_' + Date.now()
  const ddl = (sql: string) =>
    execFileSync(
      process.env.IDICT_PSQL!,
      [
        '-h',
        '127.0.0.1',
        '-p',
        '15442',
        '-U',
        'idict_owner',
        '-d',
        'idict_fixture',
        '-v',
        'ON_ERROR_STOP=1',
        '-f',
        '-',
      ],
      {
        env: { ...process.env, PGPASSWORD: secrets.postgresOwner, PGCLIENTENCODING: 'UTF8' },
        input: Buffer.from(sql, 'utf8'),
        windowsHide: true,
        stdio: 'pipe',
      },
    )
  const form = {
    name: 'PG incremental ' + table,
    enabled: true,
    databaseType: 'POSTGRESQL',
    host: '127.0.0.1',
    port: 15442,
    databaseName: 'idict_fixture',
    schemaName: 'idict_fixture',
    username: 'idict_reader',
    credentialAction: 'REPLACE',
    password: secrets.postgresReader,
    tls: false,
  }
  const { id } = await request<{ id: string }>(page, '/datasources', 'POST', form)
  try {
    const first = await sync(page, id)
    expect(first.status).toBe('SUCCESS')
    const unchanged = await sync(page, id)
    expect([unchanged.addedCount, unchanged.changedCount, unchanged.deletedCount]).toEqual([
      0, 0, 0,
    ])
    ddl('CREATE TABLE idict_fixture.' + table + '(id integer PRIMARY KEY, amount numeric(17,4));')
    expect((await sync(page, id)).addedCount).toBe(1)
    const find = async () =>
      (
        await request<PageResult<ObjectSummary>>(
          page,
          '/datasources/' + id + '/objects?keywords=' + table,
        )
      ).list[0]
    const original = await find()
    ddl('ALTER TABLE idict_fixture.' + table + ' ADD COLUMN "中文" text;')
    const changed = await sync(page, id)
    expect(changed.changedCount).toBe(1)
    expect((await find()).id).toBe(original.id)
    expect(
      (await request<Difference[]>(page, '/task-runs/' + changed.id + '/differences'))[0]
        .changedParts,
    ).toContain('COLUMNS')
    const source = await request<SourceDTO>(page, '/datasources/' + id)
    await request(page, '/datasources/' + id, 'PUT', {
      ...form,
      port: 1,
      credentialAction: 'KEEP',
      password: null,
      revision: source.revision,
    })
    expect((await sync(page, id)).status).toBe('FAILED')
    expect((await find()).id).toBe(original.id)
    const failed = await request<SourceDTO>(page, '/datasources/' + id)
    await request(page, '/datasources/' + id, 'PUT', {
      ...form,
      credentialAction: 'KEEP',
      password: null,
      revision: failed.revision,
    })
    ddl('DROP TABLE idict_fixture.' + table)
    expect((await sync(page, id)).deletedCount).toBe(1)
    await page.goto('/admin/catalog/' + id)
    await page.getByRole('button', { name: 'Quoted表', exact: true }).click()
    await expect(page.getByRole('cell', { name: 'UserID', exact: true })).toBeVisible()
    await page.screenshot({
      path: path.join(reports, 'postgres-columns-zh.png'),
      fullPage: true,
      animations: 'disabled',
    })
    await page.goto('/portal')
    await page.locator('.portal-source-picker').click()
    await page.getByText(form.name, { exact: true }).click()
    await expect(page.getByRole('button', { name: 'Quoted表', exact: true })).toBeVisible()
    await expect(page.getByRole('button', { name: '同步', exact: true })).toHaveCount(0)
    await page.screenshot({
      path: path.join(reports, 'portal-catalog-zh.png'),
      fullPage: true,
      animations: 'disabled',
    })
  } finally {
    ddl('DROP TABLE IF EXISTS idict_fixture.' + table)
    await remove(page, id)
  }
})
