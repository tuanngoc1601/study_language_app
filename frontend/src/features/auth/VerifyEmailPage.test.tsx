import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { server } from '@/test/server'
import { ME, problem, renderAuth, useAnonymousDefaults } from './test-utils'

beforeEach(() => {
  document.cookie = 'XSRF-TOKEN=t'
  useAnonymousDefaults()
})

it('gọi API đúng một lần, thành công về /', async () => {
  let calls = 0
  server.use(
    http.post('*/api/v1/auth/verify-email', async ({ request }) => {
      calls++
      expect(await request.json()).toEqual({ token: 'abc' })
      return HttpResponse.json(ME)
    }),
  )
  renderAuth('/verify-email?token=abc')
  expect(await screen.findByText('vị trí: /')).toBeInTheDocument()
  expect(calls).toBe(1)
})

it('token hỏng hiện thông báo và form gửi liên kết mới', async () => {
  let resent = false
  server.use(
    http.post('*/api/v1/auth/verify-email', () => problem(400, 'TOKEN_INVALID', 'Liên kết không hợp lệ hoặc đã hết hạn')),
    http.post('*/api/v1/auth/verify-email/resend', () => {
      resent = true
      return new HttpResponse(null, { status: 202 })
    }),
  )
  renderAuth('/verify-email?token=bad')
  expect(await screen.findByText('Liên kết không hợp lệ hoặc đã hết hạn')).toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Vào ứng dụng' })).not.toBeInTheDocument()
  const user = userEvent.setup()
  await user.type(screen.getByLabelText('Email'), 'a@b.vn')
  await user.click(screen.getByRole('button', { name: 'Gửi liên kết mới' }))
  expect(await screen.findByRole('button', { name: /Gửi liên kết mới \(\d+s\)/ })).toBeDisabled()
  expect(resent).toBe(true)
})

it('đã đăng nhập mà token hỏng (mở lần hai) hiện nút Vào ứng dụng', async () => {
  server.use(
    http.get('*/api/v1/me', () => HttpResponse.json(ME)),
    http.post('*/api/v1/auth/verify-email', () => problem(400, 'TOKEN_INVALID', 'Liên kết không hợp lệ hoặc đã hết hạn')),
  )
  renderAuth('/verify-email?token=used')
  expect(await screen.findByRole('button', { name: 'Vào ứng dụng' })).toBeInTheDocument()
})
