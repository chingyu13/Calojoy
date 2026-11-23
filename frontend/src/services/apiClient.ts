/**
 * Thin fetch wrapper for the Spring Boot backend (`backend/`).
 *
 * In development Vite proxies `/api/*` to the Spring app with the `/api` prefix
 * stripped, so `/api/user` here reaches `GET /user` there. Set
 * `VITE_API_BASE_URL` to talk to a deployed backend instead.
 *
 * `npm run frontend:mock` swaps the network for `mockBackend.ts`, so the UI can
 * be worked on without starting Spring at all.
 *
 * Every call sends cookies: Spring Security issues a `JSESSIONID` on login and
 * the whole app rides on that session.
 */

const API_BASE = (import.meta.env.VITE_API_BASE_URL ?? '/api').replace(/\/+$/, '')

/** Full URL for a backend path, for `<img src>` and other non-fetch uses. */
export const apiUrl = (path: string) => `${API_BASE}${path}`

export const OFFLINE_MESSAGE =
  'Calojoy is temporarily unavailable. Please check your connection and try again.'

export class ApiError extends Error {
  readonly status: number
  readonly body: unknown

  constructor(message: string, status: number, body?: unknown) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.body = body
  }

  /** No session, or the session expired. */
  get unauthorized() {
    return this.status === 401 || this.status === 403
  }

  /** The request never reached the server. */
  get offline() {
    return this.status === 0
  }
}

export const API_DOWN_MESSAGE =
  'Calojoy is temporarily unavailable. Please try again shortly.'

function defaultMessage(status: number, hasBody: boolean) {
  if (status === 401 || status === 403) return 'Please sign in again to continue.'
  if (status === 404) return 'That Calojoy endpoint does not exist yet.'
  if (status === 409) return 'That record already exists.'
  // The dev proxy answers an empty 500 when it cannot reach the backend, while
  // a Spring error always carries a JSON body — so an empty 5xx means "down".
  if (status >= 500) {
    return hasBody ? 'Something went wrong while saving your request. Please try again.' : API_DOWN_MESSAGE
  }
  return `Request failed (${status}).`
}

function messageFromBody(body: unknown, fallback: string) {
  if (typeof body === 'string' && body.trim()) return body.trim().slice(0, 240)
  if (body && typeof body === 'object') {
    const record = body as Record<string, unknown>
    for (const key of ['message', 'error', 'detail']) {
      const value = record[key]
      if (typeof value === 'string' && value.trim()) return value
    }
  }
  return fallback
}

async function readBody(response: Response): Promise<unknown> {
  const text = await response.text()
  if (!text.trim()) return null
  try {
    return JSON.parse(text)
  } catch {
    return text
  }
}

/**
 * CSRF: Spring keeps a token in the `XSRF-TOKEN` cookie and refuses any
 * POST/PUT/PATCH/DELETE (login and logout included) that does not echo it in
 * the `X-XSRF-TOKEN` header. Login and logout clear the cookie, and a first
 * visit has none yet, so `GET /csrf` fetches a fresh one when it is missing.
 */
const SAFE_METHODS = ['GET', 'HEAD', 'OPTIONS']

function csrfCookie(): string | null {
  const match = document.cookie.match(/(?:^|;\s*)XSRF-TOKEN=([^;]*)/)
  return match ? decodeURIComponent(match[1]) : null
}

async function csrfToken(): Promise<string | null> {
  if (!csrfCookie()) {
    await fetch(`${API_BASE}/csrf`, { credentials: 'include' })
  }
  return csrfCookie()
}

async function withCsrf(init: RequestInit): Promise<RequestInit> {
  if (SAFE_METHODS.includes((init.method ?? 'GET').toUpperCase())) return init
  const token = await csrfToken()
  if (!token) return init
  const headers = new Headers(init.headers)
  headers.set('X-XSRF-TOKEN', token)
  return { ...init, headers }
}

/** Raw request. Network failures surface as an `ApiError` with status 0. */
export async function apiRequest(path: string, init: RequestInit = {}): Promise<Response> {
  // `npm run frontend:mock`: answer from the in-browser mock instead of Spring.
  // The flag is replaced at build time, so normal builds drop the mock entirely.
  if (import.meta.env.VITE_MOCK_API === 'true') {
    const { mockFetch } = await import('./mockBackend')
    return mockFetch(path, init)
  }
  try {
    return await fetch(`${API_BASE}${path}`, { credentials: 'include', ...(await withCsrf(init)) })
  } catch (error) {
    throw new ApiError(OFFLINE_MESSAGE, 0, error)
  }
}

/** JSON request. Returns `null` when the backend answers with an empty body. */
export async function apiJson<T>(path: string, init: RequestInit = {}): Promise<T | null> {
  const response = await apiRequest(path, {
    ...init,
    headers: { Accept: 'application/json', ...(init.headers || {}) },
  })
  const body = await readBody(response)
  if (!response.ok) {
    const fallback = defaultMessage(response.status, body !== null)
    throw new ApiError(messageFromBody(body, fallback), response.status, body)
  }
  return body as T | null
}

export function postJson<T>(path: string, payload: unknown): Promise<T | null> {
  return apiJson<T>(path, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  })
}

export function putJson<T>(path: string, payload: unknown): Promise<T | null> {
  return apiJson<T>(path, {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  })
}

/**
 * Form POST for Spring Security's `formLogin`/`logout` filters, which expect
 * `application/x-www-form-urlencoded` and answer with a 302. `redirect: manual`
 * keeps us off the redirect chain — the browser still stores the session cookie.
 */
export function postForm(path: string, fields: Record<string, string> = {}): Promise<Response> {
  return apiRequest(path, {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams(fields).toString(),
    redirect: 'manual',
  })
}
