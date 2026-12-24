import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { QueryClient } from '@tanstack/react-query'
import { http, HttpResponse } from 'msw'
import { toast } from 'sonner'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { Providers } from '@/app/providers'
import { useMe } from '@/features/auth/use-me'
import { server } from '@/test/server'
import { SettingsPage } from './SettingsPage'

interface Options {
  hasPassword?: boolean
  providers?: string[]
  putResponses?: { status: number; body?: unknown }[]
}

let patchBody: unknown
let putBodies: unknown[]
let meCalls: number

function problem(status: number, code: string, detail: string) {
  return HttpResponse.json({ code, detail, status }, { status, headers: { 'Content-Type': 'application/problem+json' } })
}

function NameProbe() {
  const me = useMe()
  return <p data-testid="probe">{me.data?.displayName}</p>
}

function renderPage({ hasPassword = true, providers = [], putResponses = [{ status: 204 }] }: Options = {}) {
  patchBody = undefined
  putBodies = []
  meCalls = 0
  let current = { id: 'u1', email: 'n@x.vn', displayName: 'Ngọc', hasPassword, providers }
  const queue = [...putResponses]
  server.use(
    http.get('*/api/v1/auth/csrf', () => HttpResponse.json({ token: 't', headerName: 'X-XSRF-TOKEN' })),
    http.get('*/api/v1/me', () => {
      meCalls++
      return HttpResponse.json(current)
    }),
    http.patch('*/api/v1/me', async ({ request }) => {
      patchBody = await request.json()
      current = { ...current, displayName: (patchBody as { displayName: string }).displayName }
      return HttpResponse.json(current)
    }),
    http.put('*/api/v1/me/password', async ({ request }) => {
      putBodies.push(await request.json())
      const next = queue.length > 1 ? queue.shift()! : queue[0]
      if (next.status === 204) {
        current = { ...current, hasPassword: true }
        return new HttpResponse(null, { status: 204 })
      }
      const b = next.body as { code: string; detail: string }
      return problem(next.status, b.code, b.detail)
    }),
  )
  const router = createMemoryRouter(
    [
      {
        path: '/settings',
        element: (
          <>
            <SettingsPage />
            <NameProbe />
          </>
        ),
      },
    ],
    { initialEntries: ['/settings'] },
  )
  render(
    <Providers client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <RouterProvider router={router} />
    </Providers>,
  )
}

beforeEach(() => {
  localStorage.clear()
  document.documentElement.classList.remove('dark')
})

it('lưu tên hiển thị và cập nhật avatar', async () => {
  const success = vi.spyOn(toast, 'success')
  renderPage()
  const input = await screen.findByLabelText('Tên hiển thị')
  await waitFor(() => expect(input).toHaveValue('Ngọc'))
  await userEvent.clear(input)
  await userEvent.type(input, '  Lan  ')
  await userEvent.click(screen.getByRole('button', { name: 'Lưu' }))
  await waitFor(() => expect(patchBody).toEqual({ displayName: 'Lan' }))
  await waitFor(() => expect(success).toHaveBeenCalledWith('Đã lưu tên hiển thị'))
  expect(screen.getByTestId('probe')).toHaveTextContent('Lan')
  expect(meCalls).toBe(1)
  expect(input).toHaveValue('Lan')
  expect(screen.getByRole('button', { name: 'Lưu' })).toBeDisabled()
})

it('báo lỗi tên rỗng ngay dưới ô', async () => {
  renderPage()
  const input = await screen.findByLabelText('Tên hiển thị')
  await waitFor(() => expect(input).toHaveValue('Ngọc'))
  await userEvent.clear(input)
  await userEvent.type(input, '   ')
  await userEvent.click(screen.getByRole('button', { name: 'Lưu' }))
  expect(await screen.findByText('Tên hiển thị cần 1–60 ký tự')).toBeInTheDocument()
  expect(patchBody).toBeUndefined()
})

it('hiện email chỉ xem và liên kết Google', async () => {
  renderPage({ providers: ['google'] })
  expect(await screen.findByText('n@x.vn')).toBeInTheDocument()
  expect(screen.queryByRole('textbox', { name: 'Email' })).not.toBeInTheDocument()
  expect(screen.getByText('Đã liên kết Google')).toBeInTheDocument()
})

it('đổi mật khẩu và báo sai mật khẩu hiện tại', async () => {
  const success = vi.spyOn(toast, 'success')
  renderPage({
    putResponses: [
      { status: 403, body: { code: 'WRONG_PASSWORD', detail: 'Mật khẩu hiện tại không đúng' } },
      { status: 204 },
    ],
  })
  expect(await screen.findByRole('heading', { name: 'Đổi mật khẩu' })).toBeInTheDocument()
  const current = screen.getByLabelText('Mật khẩu hiện tại')
  const next = screen.getByLabelText('Mật khẩu mới')
  const again = screen.getByLabelText('Nhập lại mật khẩu mới')
  await userEvent.type(current, 'sai-roi-nhe')
  await userEvent.type(next, 'matkhau-moi-1')
  await userEvent.type(again, 'matkhau-moi-1')
  await userEvent.click(screen.getByRole('button', { name: 'Đổi mật khẩu' }))
  expect(await screen.findByText('Mật khẩu hiện tại không đúng')).toBeInTheDocument()
  await userEvent.clear(current)
  await userEvent.type(current, 'dung-roi-nhe')
  await userEvent.click(screen.getByRole('button', { name: 'Đổi mật khẩu' }))
  await waitFor(() => expect(success).toHaveBeenCalledWith('Đã đổi mật khẩu'))
  expect(putBodies[1]).toEqual({ currentPassword: 'dung-roi-nhe', newPassword: 'matkhau-moi-1' })
  expect(screen.getByLabelText('Mật khẩu hiện tại')).toHaveValue('')
  expect(screen.getByLabelText('Mật khẩu mới')).toHaveValue('')
  expect(screen.getByLabelText('Nhập lại mật khẩu mới')).toHaveValue('')
})

it('kiểm tra nhập lại mật khẩu', async () => {
  renderPage()
  await screen.findByRole('heading', { name: 'Đổi mật khẩu' })
  await userEvent.type(screen.getByLabelText('Mật khẩu hiện tại'), 'dung-roi-nhe')
  await userEvent.type(screen.getByLabelText('Mật khẩu mới'), 'matkhau-moi-1')
  await userEvent.type(screen.getByLabelText('Nhập lại mật khẩu mới'), 'matkhau-moi-2')
  await userEvent.click(screen.getByRole('button', { name: 'Đổi mật khẩu' }))
  expect(await screen.findByText('Mật khẩu nhập lại không khớp')).toBeInTheDocument()
  expect(putBodies).toHaveLength(0)
})

it('đặt mật khẩu cho tài khoản Google', async () => {
  const success = vi.spyOn(toast, 'success')
  renderPage({ hasPassword: false, providers: ['google'] })
  expect(await screen.findByRole('heading', { name: 'Đặt mật khẩu' })).toBeInTheDocument()
  expect(screen.queryByLabelText('Mật khẩu hiện tại')).not.toBeInTheDocument()
  await userEvent.type(screen.getByLabelText('Mật khẩu mới'), 'matkhau-moi-1')
  await userEvent.type(screen.getByLabelText('Nhập lại mật khẩu mới'), 'matkhau-moi-1')
  await userEvent.click(screen.getByRole('button', { name: 'Đặt mật khẩu' }))
  await waitFor(() => expect(success).toHaveBeenCalledWith('Đã đặt mật khẩu'))
  expect(putBodies[0]).toEqual({ newPassword: 'matkhau-moi-1' })
  expect(await screen.findByRole('heading', { name: 'Đổi mật khẩu' })).toBeInTheDocument()
  expect(screen.getByLabelText('Mật khẩu hiện tại')).toBeInTheDocument()
})

it('chọn giao diện tối', async () => {
  renderPage()
  await userEvent.click(await screen.findByRole('radio', { name: 'Tối' }))
  expect(screen.getByRole('radio', { name: 'Tối' })).toHaveAttribute('data-state', 'checked')
  expect(document.documentElement).toHaveClass('dark')
  expect(localStorage.getItem('recallo-theme')).toBe('dark')
})

it('hiện lỗi chung khi đổi mật khẩu gặp lỗi máy chủ', async () => {
  renderPage({ putResponses: [{ status: 500, body: { code: 'INTERNAL_ERROR', detail: 'Lỗi máy chủ' } }] })
  await screen.findByRole('heading', { name: 'Đổi mật khẩu' })
  await userEvent.type(screen.getByLabelText('Mật khẩu hiện tại'), 'dung-roi-nhe')
  await userEvent.type(screen.getByLabelText('Mật khẩu mới'), 'matkhau-moi-1')
  await userEvent.type(screen.getByLabelText('Nhập lại mật khẩu mới'), 'matkhau-moi-1')
  await userEvent.click(screen.getByRole('button', { name: 'Đổi mật khẩu' }))
  expect(await screen.findByText('Lỗi máy chủ')).toBeInTheDocument()
})
