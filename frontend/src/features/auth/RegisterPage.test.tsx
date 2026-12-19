import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { server } from '@/test/server'
import { problem, renderAuth, useAnonymousDefaults } from './test-utils'

beforeEach(() => {
  document.cookie = 'XSRF-TOKEN=t'
  useAnonymousDefaults()
})

async function fill(user: ReturnType<typeof userEvent.setup>, password = 'matkhau123') {
  await user.type(await screen.findByLabelText('Tên hiển thị'), 'Ngọc')
  await user.type(screen.getByLabelText('Email'), 'ngoc@b.vn')
  await user.type(screen.getByLabelText('Mật khẩu'), password)
  await user.click(screen.getByRole('button', { name: 'Đăng ký' }))
}

it('lỗi EMAIL_TAKEN hiện dưới ô email', async () => {
  server.use(
    http.post('*/api/v1/auth/register', () => problem(409, 'EMAIL_TAKEN', 'Email này đã được đăng ký')),
  )
  renderAuth('/register')
  await fill(userEvent.setup())
  expect(await screen.findByText('Email này đã được đăng ký')).toBeInTheDocument()
  expect(screen.getByLabelText('Email')).toHaveAttribute('aria-invalid', 'true')
})

it('lỗi field từ server hiện dưới ô', async () => {
  server.use(
    http.post('*/api/v1/auth/register', () =>
      problem(400, 'VALIDATION_FAILED', 'Dữ liệu không hợp lệ', {
        errors: [{ field: 'displayName', message: 'Tên hiển thị cần 1–60 ký tự' }],
      }),
    ),
  )
  renderAuth('/register')
  await fill(userEvent.setup())
  expect(await screen.findByText('Tên hiển thị cần 1–60 ký tự')).toBeInTheDocument()
})

it('mật khẩu quá 72 byte bị chặn phía client', async () => {
  renderAuth('/register')
  await fill(userEvent.setup(), 'ệ'.repeat(30))
  expect(await screen.findByText('Mật khẩu quá dài')).toBeInTheDocument()
})

it('thành công chuyển tới /verify-email/sent?email=…', async () => {
  server.use(http.post('*/api/v1/auth/register', () => HttpResponse.json({ email: 'ngoc@b.vn' }, { status: 201 })))
  renderAuth('/register')
  await fill(userEvent.setup())
  expect(await screen.findByText('Kiểm tra hộp thư của bạn')).toBeInTheDocument()
  expect(screen.getByText('ngoc@b.vn')).toBeInTheDocument()
})

it('trang đã gửi: nút Gửi lại email đếm ngược 60 giây', async () => {
  server.use(http.post('*/api/v1/auth/verify-email/resend', () => new HttpResponse(null, { status: 202 })))
  renderAuth('/verify-email/sent?email=ngoc%40b.vn')
  const user = userEvent.setup()
  await user.click(await screen.findByRole('button', { name: 'Gửi lại email' }))
  expect(await screen.findByRole('button', { name: /Gửi lại email \(\d+s\)/ })).toBeDisabled()
})
