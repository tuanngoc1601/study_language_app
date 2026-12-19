import createClient, { type Middleware } from 'openapi-fetch'
import { ApiError, networkError } from './errors'
import type { paths } from './schema'

const CSRF_COOKIE = 'XSRF-TOKEN'
const CSRF_HEADER = 'X-XSRF-TOKEN'
const SAFE_METHODS = new Set(['GET', 'HEAD'])

function readCsrfCookie(): string | null {
  for (const part of document.cookie.split('; ')) {
    const [name, ...value] = part.split('=')
    if (name === CSRF_COOKIE && value.length > 0) return decodeURIComponent(value.join('='))
  }
  return null
}

/** Lấy token mới từ server (server cũng đặt lại cookie XSRF-TOKEN). */
async function fetchCsrfToken(): Promise<string> {
  const res = await fetch(`${window.location.origin}/api/v1/auth/csrf`, { credentials: 'same-origin' })
  if (!res.ok) throw new ApiError(res.status, 'CSRF_UNAVAILABLE', 'Không lấy được mã bảo mật. Vui lòng tải lại trang.')
  const body = (await res.json()) as { token?: string }
  if (!body.token) throw new ApiError(res.status, 'CSRF_UNAVAILABLE', 'Không lấy được mã bảo mật. Vui lòng tải lại trang.')
  return body.token
}

// Bản sao của request (body chưa bị đọc) để gửi lại đúng một lần khi CSRF hết hạn.
const replayable = new WeakMap<Request, Request>()

const csrfMiddleware: Middleware = {
  async onRequest({ request }) {
    if (SAFE_METHODS.has(request.method)) return request
    const token = readCsrfCookie() ?? (await fetchCsrfToken())
    request.headers.set(CSRF_HEADER, token)
    replayable.set(request, request.clone())
    return request
  },

  async onResponse({ request, response }) {
    const copy = replayable.get(request)
    if (!copy) return response
    replayable.delete(request)
    if (response.status !== 403) return response
    const problem = (await response.clone().json().catch(() => null)) as { code?: string } | null
    if (problem?.code !== 'CSRF_INVALID') return response
    const token = await fetchCsrfToken()
    copy.headers.set(CSRF_HEADER, token)
    return fetch(copy)
  },

  onError({ error }) {
    return error instanceof ApiError ? error : networkError()
  },
}

// Cùng origin với trang (production phục vụ SPA và API chung origin, dev đi qua proxy Vite).
export const api = createClient<paths>({
  baseUrl: window.location.origin,
  credentials: 'same-origin',
  // Tra fetch lúc gọi (không chốt lúc import) để MSW trong test vẫn chặn được.
  fetch: (request) => globalThis.fetch(request),
})
api.use(csrfMiddleware)
