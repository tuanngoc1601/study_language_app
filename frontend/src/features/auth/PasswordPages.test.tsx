import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { server } from '@/test/server'
import { ME, problem, renderAuth, useAnonymousDefaults } from './test-utils'

beforeEach(() => {
  document.cookie = 'XSRF-TOKEN=t'
  useAnonymousDefaults()
})

it('quên mật khẩu: luôn hiện thông báo trung lập và khóa nút 60 giây', async () => {
  let body: unknown
  server.use(
    http.post('*/api/v1/auth/password/forgot', async ({ request }) => {
      body = await request.json()
      return new HttpResponse(null, { status: 202 })
    }),
  )
  renderAuth('/forgot-password')
  const user = userEvent.setup()
  await user.type(await screen.findByLabelText('Email'), 'a@b.vn')
  await user.click(screen.getByRole('button', { name: 'Gửi liên kết đặt lại' }))
  expect(
    await screen.findByText('Nếu email tồn tại, chúng tôi đã gửi liên kết đặt lại mật khẩu.'),
  ).toBeInTheDocument()
  expect(body).toEqual({ email: 'a@b.vn' })
  expect(screen.getByRole('button', { name: /Gửi lại \(\d+s\)/ })).toBeDisabled()
  expect(screen.getByRole('link', { name: 'Quay lại đăng nhập' })).toHaveAttribute('href', '/login')
})

it('đặt lại: hai mật khẩu không khớp hiện lỗi, không gọi API', async () => {
  let calls = 0
  server.use(
    http.post('*/api/v1/auth/password/reset', () => {
      calls++
      return HttpResponse.json(ME)
    }),
  )
  renderAuth('/reset-password?token=abc')
  const user = userEvent.setup()
  await user.type(await screen.findByLabelText('Mật khẩu mới'), 'matkhau-moi-1')
  await user.type(screen.getByLabelText('Nhập lại mật khẩu'), 'matkhau-moi-2')
  await user.click(screen.getByRole('button', { name: 'Đặt lại mật khẩu' }))
  expect(await screen.findByText('Mật khẩu nhập lại không khớp')).toBeInTheDocument()
  expect(calls).toBe(0)
})

it('đặt lại thành công về / và có toast', async () => {
  let body: unknown
  server.use(
    http.post('*/api/v1/auth/password/reset', async ({ request }) => {
      body = await request.json()
      return HttpResponse.json(ME)
    }),
  )
  renderAuth('/reset-password?token=abc')
  const user = userEvent.setup()
  await user.type(await screen.findByLabelText('Mật khẩu mới'), 'matkhau-moi-1')
  await user.type(screen.getByLabelText('Nhập lại mật khẩu'), 'matkhau-moi-1')
  await user.click(screen.getByRole('button', { name: 'Đặt lại mật khẩu' }))
  expect(await screen.findByText('vị trí: /')).toBeInTheDocument()
  expect(body).toEqual({ token: 'abc', password: 'matkhau-moi-1' })
})

it('đặt lại: token hỏng hoặc thiếu hiện liên kết Gửi liên kết mới', async () => {
  server.use(
    http.post('*/api/v1/auth/password/reset', () =>
      problem(400, 'TOKEN_INVALID', 'Liên kết không hợp lệ hoặc đã hết hạn'),
    ),
  )
  renderAuth('/reset-password?token=bad')
  const user = userEvent.setup()
  await user.type(await screen.findByLabelText('Mật khẩu mới'), 'matkhau-moi-1')
  await user.type(screen.getByLabelText('Nhập lại mật khẩu'), 'matkhau-moi-1')
  await user.click(screen.getByRole('button', { name: 'Đặt lại mật khẩu' }))
  expect(await screen.findByText('Liên kết không hợp lệ hoặc đã hết hạn')).toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'Gửi liên kết mới' })).toHaveAttribute('href', '/forgot-password')
})

it('đặt lại: thiếu token không gọi API và hiện Gửi liên kết mới', async () => {
  let calls = 0
  server.use(
    http.post('*/api/v1/auth/password/reset', () => {
      calls++
      return HttpResponse.json(ME)
    }),
  )
  renderAuth('/reset-password')
  expect(await screen.findByRole('link', { name: 'Gửi liên kết mới' })).toHaveAttribute('href', '/forgot-password')
  expect(screen.queryByLabelText('Mật khẩu mới')).not.toBeInTheDocument()
  expect(calls).toBe(0)
})
