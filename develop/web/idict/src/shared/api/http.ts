// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
export interface ApiFailure {
  code: string
  messageKey?: string
  messageArgs?: Record<string, unknown>
  displayMessage?: string
  traceId?: string
}
export class ApiError extends Error {
  constructor(
    readonly detail: ApiFailure,
    readonly status: number,
  ) {
    super(detail.code)
  }
}
let csrf = ''
let language = 'zh-CN'
let expired: () => void = () => {}
let policyChanged: () => void = () => {}
let policy = ''
let generation = 0
let sessionExpired = false
let sessionGeneration = 0
const requests = new Map<AbortController, boolean>()
export function invalidateSession() {
  sessionGeneration++
  for (const controller of requests.keys()) controller.abort()
}
function invalidatePolicy() {
  generation++
  for (const [controller, authenticated] of requests) if (authenticated) controller.abort()
}
export function expireSession() {
  if (sessionExpired) return
  sessionExpired = true
  invalidateSession()
  expired()
}
export function configureHttp(options: {
  csrf?: string
  locale?: string
  onExpired?: () => void
  policy?: string
  onPolicyChanged?: () => void
  authenticated?: boolean
}) {
  if (options.authenticated && sessionExpired) {
    sessionExpired = false
    invalidateSession()
  }
  if (options.csrf !== undefined) csrf = options.csrf
  if (options.locale) language = options.locale
  if (options.onExpired) expired = options.onExpired
  if (options.onPolicyChanged) policyChanged = options.onPolicyChanged
  if (options.policy !== undefined && options.policy !== policy) {
    policy = options.policy
    invalidatePolicy()
  }
}
async function request<T>(
  path: string,
  method: string,
  body: unknown,
  consume: (response: Response) => Promise<T>,
): Promise<T> {
  if (sessionExpired && !path.startsWith('/auth/'))
    throw new ApiError({ code: 'UNAUTHENTICATED' }, 401)
  const started = generation
  const sessionStarted = sessionGeneration
  const authenticated = !path.startsWith('/auth/')
  const controller = new AbortController()
  const check = () => {
    if (sessionStarted !== sessionGeneration)
      throw new ApiError(
        { code: sessionExpired ? 'UNAUTHENTICATED' : 'AUTHORIZATION_CHANGED' },
        sessionExpired ? 401 : 409,
      )
    if (authenticated && started !== generation)
      throw new ApiError({ code: 'AUTHORIZATION_CHANGED' }, 409)
  }
  requests.set(controller, authenticated)
  try {
    let response: Response
    try {
      response = await fetch('/api' + path, {
        method,
        credentials: 'same-origin',
        signal: controller.signal,
        headers: {
          'Accept-Language': language,
          ...(body !== undefined && !(body instanceof FormData)
            ? { 'Content-Type': 'application/json' }
            : {}),
          ...(method !== 'GET' ? { 'X-Idict-CSRF': csrf } : {}),
        },
        ...(body !== undefined
          ? { body: body instanceof FormData ? body : JSON.stringify(body) }
          : {}),
      })
    } catch {
      check()
      throw new ApiError({ code: 'NETWORK' }, 0)
    }
    check()
    const current = response.headers.get('X-Idict-Policy')
    if (!path.startsWith('/auth/')) {
      if (current && policy && current !== policy && started === generation) {
        policy = current
        invalidatePolicy()
        policyChanged()
      }
      if (started !== generation) throw new ApiError({ code: 'AUTHORIZATION_CHANGED' }, 409)
    }
    if (!response.ok) {
      const payload = await response.json().catch(() => ({ code: 'INTERNAL_ERROR' }))
      check()
      if (response.status === 401 && payload.code === 'UNAUTHENTICATED') expireSession()
      throw new ApiError(payload, response.status)
    }
    let result: T
    try {
      result = await consume(response)
    } catch (error) {
      check()
      throw error
    }
    // Revocation may arrive after headers while JSON or an attachment is still being read.
    check()
    return result
  } finally {
    requests.delete(controller)
  }
}
export async function api<T>(path: string, method = 'GET', body?: unknown): Promise<T> {
  return request(path, method, body, async (response) => (await response.json()).data as T)
}
export async function imageBlob(path: string): Promise<Blob> {
  return request(path, 'GET', undefined, (response) => response.blob())
}
export interface Page<T> {
  list: T[]
  total: number
  pageNo: number
  pageSize: number
}
