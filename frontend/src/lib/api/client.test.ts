import { http, HttpResponse } from 'msw'
import { server } from '@/test/server'
import { api } from './client'
import { ApiError, unwrap } from './errors'

const login = { email: 'a@b.vn', password: 'matkhau123' }
const csrfOk = http.get('*/api/v1/auth/csrf', () =>
  HttpResponse.json({ headerName: 'X-XSRF-TOKEN', token: 'moi' }),
)
const csrfProblem = {
  type: 'about:blank',
  title: 'Forbidden',
  status: 403,
  detail: 'Phiên làm việc đã hết hạn, vui lòng tải lại trang',
  code: 'CSRF_INVALID',
}

it('POST gắn header X-XSRF-TOKEN từ cookie', async () => {
  document.cookie = 'XSRF-TOKEN=abc'
  let header: string | null = null
  server.use(
    http.post('*/api/v1/auth/login', ({ request }) => {
      header = request.headers.get('X-XSRF-TOKEN')
      return HttpResponse.json({ id: '1' })
    }),
  )
  await api.POST('/api/v1/auth/login', { body: login })
  expect(header).toBe('abc')
})

it('GET không gắn header X-XSRF-TOKEN', async () => {
  document.cookie = 'XSRF-TOKEN=abc'
  let header: string | null = 'chua-doc'
  server.use(
    http.get('*/api/v1/me', ({ request }) => {
      header = request.headers.get('X-XSRF-TOKEN')
      return HttpResponse.json({})
    }),
  )
  await api.GET('/api/v1/me')
  expect(header).toBeNull()
})

it('chưa có cookie thì gọi /auth/csrf trước', async () => {
  const calls: string[] = []
  let header: string | null = null
  server.use(
    http.get('*/api/v1/auth/csrf', () => {
      calls.push('csrf')
      document.cookie = 'XSRF-TOKEN=tuserver'
      return HttpResponse.json({ headerName: 'X-XSRF-TOKEN', token: 'tuserver' })
    }),
    http.post('*/api/v1/auth/login', ({ request }) => {
      calls.push('login')
      header = request.headers.get('X-XSRF-TOKEN')
      return HttpResponse.json({ id: '1' })
    }),
  )
  await api.POST('/api/v1/auth/login', { body: login })
  expect(calls).toEqual(['csrf', 'login'])
  expect(header).toBe('tuserver')
})

it('403 CSRF_INVALID → lấy token mới và thử lại một lần', async () => {
  document.cookie = 'XSRF-TOKEN=cu'
  const seen: (string | null)[] = []
  server.use(
    csrfOk,
    http.post('*/api/v1/auth/login', async ({ request }) => {
      seen.push(request.headers.get('X-XSRF-TOKEN'))
      expect(await request.json()).toEqual(login)
      return seen.length === 1
        ? HttpResponse.json(csrfProblem, { status: 403, headers: { 'Content-Type': 'application/problem+json' } })
        : HttpResponse.json({ id: '1' })
    }),
  )
  const res = await api.POST('/api/v1/auth/login', { body: login })
  expect(seen).toEqual(['cu', 'moi'])
  expect(res.response.status).toBe(200)
})

it('403 CSRF_INVALID lặp lại → chỉ thử đúng một lần rồi báo lỗi', async () => {
  document.cookie = 'XSRF-TOKEN=cu'
  let posts = 0
  server.use(
    csrfOk,
    http.post('*/api/v1/auth/login', () => {
      posts++
      return HttpResponse.json(csrfProblem, { status: 403 })
    }),
  )
  await expect(unwrap(await api.POST('/api/v1/auth/login', { body: login }))).rejects.toMatchObject({
    status: 403,
    code: 'CSRF_INVALID',
  })
  expect(posts).toBe(2)
})

it('Problem Details → ApiError có code và fieldErrors', async () => {
  document.cookie = 'XSRF-TOKEN=abc'
  server.use(
    http.post('*/api/v1/auth/register', () =>
      HttpResponse.json(
        {
          type: 'about:blank',
          title: 'Bad Request',
          status: 400,
          detail: 'Dữ liệu không hợp lệ',
          code: 'VALIDATION_FAILED',
          errors: [{ field: 'email', message: 'Email không hợp lệ' }],
        },
        { status: 400, headers: { 'Content-Type': 'application/problem+json' } },
      ),
    ),
  )
  const body = { email: 'x', password: 'matkhau123', displayName: 'Ngọc' }
  const promise = unwrap(await api.POST('/api/v1/auth/register', { body }))
  await expect(promise).rejects.toBeInstanceOf(ApiError)
  await expect(promise).rejects.toMatchObject({
    status: 400,
    code: 'VALIDATION_FAILED',
    message: 'Dữ liệu không hợp lệ',
    fieldErrors: { email: 'Email không hợp lệ' },
  })
})

it('unwrap trả data khi thành công', async () => {
  server.use(http.get('*/api/v1/auth/providers', () => HttpResponse.json({ google: true })))
  await expect(unwrap(await api.GET('/api/v1/auth/providers'))).resolves.toEqual({ google: true })
})

it('lỗi mạng → ApiError NETWORK', async () => {
  server.use(http.get('*/api/v1/me', () => HttpResponse.error()))
  await expect(api.GET('/api/v1/me')).rejects.toMatchObject({
    status: 0,
    code: 'NETWORK',
    message: 'Không kết nối được máy chủ',
  })
})
