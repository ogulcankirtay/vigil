import type { TokenResponse, User } from './types'

const ACCESS_KEY = 'vigil.accessToken'
const REFRESH_KEY = 'vigil.refreshToken'
const EXPIRES_KEY = 'vigil.accessExpiresAt'
const USER_KEY = 'vigil.user'

/** An RFC 9457 problem detail turned into an exception. */
export class ApiError extends Error {
  readonly status: number
  readonly fieldErrors: Record<string, string>

  constructor(status: number, message: string, fieldErrors: Record<string, string> = {}) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.fieldErrors = fieldErrors
  }
}

export function errorMessage(error: unknown): string {
  if (error instanceof ApiError) return error.message
  if (error instanceof TypeError) return 'Network error: could not reach the server'
  if (error instanceof Error) return error.message
  return 'Something went wrong'
}

// ---- token storage -------------------------------------------------------

type AuthListener = (user: User | null) => void
const listeners = new Set<AuthListener>()

export function onAuthChange(listener: AuthListener): () => void {
  listeners.add(listener)
  return () => listeners.delete(listener)
}

export function storedUser(): User | null {
  const raw = localStorage.getItem(USER_KEY)
  if (!raw || !localStorage.getItem(REFRESH_KEY)) return null
  try {
    return JSON.parse(raw) as User
  } catch {
    return null
  }
}

export function storeTokens(tokens: TokenResponse): void {
  localStorage.setItem(ACCESS_KEY, tokens.accessToken)
  localStorage.setItem(REFRESH_KEY, tokens.refreshToken)
  localStorage.setItem(EXPIRES_KEY, String(Date.now() + tokens.expiresIn * 1000))
  localStorage.setItem(USER_KEY, JSON.stringify(tokens.user))
  listeners.forEach((l) => l(tokens.user))
}

export function clearTokens(): void {
  localStorage.removeItem(ACCESS_KEY)
  localStorage.removeItem(REFRESH_KEY)
  localStorage.removeItem(EXPIRES_KEY)
  localStorage.removeItem(USER_KEY)
  listeners.forEach((l) => l(null))
}

// ---- refresh -------------------------------------------------------------

let refreshing: Promise<string | null> | null = null

/**
 * Refresh tokens rotate, so concurrent 401s must share a single refresh call:
 * a second call with the already-used token would be rejected.
 */
function refreshAccessToken(): Promise<string | null> {
  if (refreshing) return refreshing
  const refreshToken = localStorage.getItem(REFRESH_KEY)
  if (!refreshToken) return Promise.resolve(null)
  refreshing = (async () => {
    try {
      const res = await fetch('/api/auth/refresh', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', Accept: 'application/json' },
        body: JSON.stringify({ refreshToken }),
      })
      if (!res.ok) {
        // Server down or unreachable: keep the session and let the caller retry later.
        if (res.status !== 400 && res.status !== 401 && res.status !== 403) return null
        // The token was rejected. Another tab may have rotated it meanwhile; only log out if it is still ours.
        if (localStorage.getItem(REFRESH_KEY) === refreshToken) clearTokens()
        return localStorage.getItem(ACCESS_KEY)
      }
      const tokens = (await res.json()) as TokenResponse
      storeTokens(tokens)
      return tokens.accessToken
    } catch {
      return null
    } finally {
      refreshing = null
    }
  })()
  return refreshing
}

/** An access token valid for at least {@code minValidityMs}, refreshing first if needed. */
export async function freshAccessToken(minValidityMs = 60_000, force = false): Promise<string | null> {
  const token = localStorage.getItem(ACCESS_KEY)
  const expiresAt = Number(localStorage.getItem(EXPIRES_KEY) ?? 0)
  if (!force && token && expiresAt - Date.now() > minValidityMs) return token
  return refreshAccessToken()
}

// ---- requests ------------------------------------------------------------

export interface RequestOptions {
  method?: string
  body?: unknown
  auth?: boolean
  signal?: AbortSignal
}

async function toError(res: Response): Promise<ApiError> {
  let detail = res.statusText || `Request failed (${res.status})`
  let errors: Record<string, string> = {}
  try {
    const problem = (await res.json()) as { detail?: string; title?: string; errors?: Record<string, string> }
    detail = problem.detail ?? problem.title ?? detail
    errors = problem.errors ?? {}
  } catch {
    // not JSON
  }
  if (res.status === 502 || res.status === 503 || res.status === 504) {
    detail = 'The Vigil server is not reachable right now. Try again in a moment.'
  }
  if (res.status === 401 && detail === 'Unauthorized') detail = 'Your session has expired, please sign in again'
  return new ApiError(res.status, detail, errors)
}

export async function api<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const { method = 'GET', body, auth = true, signal } = options

  const send = (token: string | null) => {
    const headers: Record<string, string> = { Accept: 'application/json' }
    if (body !== undefined) headers['Content-Type'] = 'application/json'
    if (auth && token) headers.Authorization = `Bearer ${token}`
    return fetch(path, {
      method,
      headers,
      body: body === undefined ? undefined : JSON.stringify(body),
      signal,
    })
  }

  let res = await send(auth ? await freshAccessToken(10_000) : null)
  if (res.status === 401 && auth) {
    const token = await freshAccessToken(0, true)
    if (token) res = await send(token)
  }
  if (!res.ok) throw await toError(res)
  if (res.status === 204 || res.status === 202) return undefined as T
  const text = await res.text()
  return (text ? JSON.parse(text) : undefined) as T
}

// ---- auth calls ----------------------------------------------------------

export async function login(email: string, password: string): Promise<User> {
  const tokens = await api<TokenResponse>('/api/auth/login', {
    method: 'POST',
    body: { email, password },
    auth: false,
  })
  storeTokens(tokens)
  return tokens.user
}

export async function register(email: string, password: string, displayName: string): Promise<User> {
  const tokens = await api<TokenResponse>('/api/auth/register', {
    method: 'POST',
    body: { email, password, displayName },
    auth: false,
  })
  storeTokens(tokens)
  return tokens.user
}

export async function logout(): Promise<void> {
  const refreshToken = localStorage.getItem(REFRESH_KEY)
  clearTokens()
  if (refreshToken) {
    try {
      await api<void>('/api/auth/logout', { method: 'POST', body: { refreshToken }, auth: false })
    } catch {
      // the local session is gone either way
    }
  }
}
