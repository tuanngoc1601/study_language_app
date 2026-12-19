import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { server } from '@/test/server'
import { ME, problem, renderAuth, useAnonymousDefaults } from './test-utils'

async function fill(user: ReturnType<typeof userEvent.setup>, email = 'a@b.vn', password = 'matkhau123') {
  await user.type(await screen.findByLabelText('Email'), email)
  await user.type(screen.getByLabelText('Mật khẩu'), password)
  await user.click(screen.getByRole('button', { name: 'Đăng nhập' }))
}

beforeEach(() => {
  document.cookie = 'XSRF-TOKEN=t'
  useAnonymousDefaults()
})

it('đăng nhập thành công chuyển tới next', async () => {
  server.use(http.post('*/api/v1/auth/login', () => HttpResponse.json(ME)))
  renderAuth('/login?next=%2Fdecks')
  await fill(userEvent.setup())
  expect(await screen.findByText('vị trí: /decks')).toBeInTheDocument()
})

it('next là URL ngoài (//evil.com) thì về /', async () => {
  server.use(http.post('*/api/v1/auth/login', () => HttpResponse.json(ME)))
  renderAuth('/login?next=%2F%2Fevil.com')
  await fill(userEvent.setup())
  expect(await screen.findByText('vị trí: /')).toBeInTheDocument()
})

it('đã đăng nhập mở /login thì chuyển về /', async () => {
  server.use(http.get('*/api/v1/me', () => HttpResponse.json(ME)))
  renderAuth('/login')
  expect(await screen.findByText('vị trí: /')).toBeInTheDocument()
})

it('sai thông tin hiện "Email hoặc mật khẩu không đúng"', async () => {
  server.use(
    http.post('*/api/v1/auth/login', () =>
      problem(401, 'INVALID_CREDENTIALS', 'Email hoặc mật khẩu không đúng'),
    ),
  )
  renderAuth('/login')
  await fill(userEvent.setup())
  expect(await screen.findByText('Email hoặc mật khẩu không đúng')).toBeInTheDocument()
})

it('chưa xác minh hiện nút Gửi lại email, bấm xong bị khóa 60 giây', async () => {
  let resent = 0
  server.use(
    http.post('*/api/v1/auth/login', () => problem(403, 'EMAIL_NOT_VERIFIED', 'Email chưa được xác minh')),
    http.post('*/api/v1/auth/verify-email/resend', () => {
      resent++
      return new HttpResponse(null, { status: 202 })
    }),
  )
  renderAuth('/login')
  const user = userEvent.setup()
  await fill(user)
  expect(await screen.findByText('Email chưa được xác minh')).toBeInTheDocument()
  await user.click(screen.getByRole('button', { name: 'Gửi lại email' }))
  const locked = await screen.findByRole('button', { name: /Gửi lại email \(\d+s\)/ })
  expect(locked).toBeDisabled()
  expect(resent).toBe(1)
})

it('nút Google ẩn khi providers.google = false', async () => {
  renderAuth('/login')
  await screen.findByLabelText('Email')
  await waitFor(() => expect(screen.queryByRole('link', { name: /Google/ })).not.toBeInTheDocument())
})

it('nút Google hiện và trỏ tới /oauth2/authorization/google khi true', async () => {
  server.use(http.get('*/api/v1/auth/providers', () => HttpResponse.json({ google: true })))
  renderAuth('/login')
  const link = await screen.findByRole('link', { name: /Google/ })
  expect(link).toHaveAttribute('href', '/oauth2/authorization/google')
})

it('?error=google hiện thông báo lỗi Google', async () => {
  renderAuth('/login?error=google')
  expect(
    await screen.findByText('Đăng nhập Google không thành công. Vui lòng thử lại.'),
  ).toBeInTheDocument()
})

it('kiểm tra phía client: email sai định dạng hiện lỗi dưới ô, không gọi API', async () => {
  let called = false
  server.use(
    http.post('*/api/v1/auth/login', () => {
      called = true
      return HttpResponse.json(ME)
    }),
  )
  renderAuth('/login')
  await fill(userEvent.setup(), 'khong-phai-email')
  expect(await screen.findByText('Email không hợp lệ')).toBeInTheDocument()
  expect(called).toBe(false)
})

it('ô nhập có nhãn hiển thị và nút hiện/ẩn mật khẩu có aria-label', async () => {
  renderAuth('/login')
  const user = userEvent.setup()
  const password = await screen.findByLabelText('Mật khẩu')
  expect(screen.getByLabelText('Email')).toBeInTheDocument()
  expect(password).toHaveAttribute('type', 'password')
  await user.click(screen.getByRole('button', { name: 'Hiện mật khẩu' }))
  expect(password).toHaveAttribute('type', 'text')
  expect(screen.getByRole('button', { name: 'Ẩn mật khẩu' })).toBeInTheDocument()
})
