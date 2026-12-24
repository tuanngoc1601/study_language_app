import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { QueryClient } from '@tanstack/react-query'
import { http, HttpResponse } from 'msw'
import { toast } from 'sonner'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { Providers } from '@/app/providers'
import { server } from '@/test/server'
import { SettingsPage } from './SettingsPage'

let deleteBodies: unknown[]
let deleteResponse: { status: number; body?: { code: string; detail: string; errors?: { field: string; message: string }[] } }
let deleteGate: Promise<void> | null

function renderPage(hasPassword = true) {
  deleteBodies = []
  deleteResponse = { status: 204 }
  deleteGate = null
  const me = { id: 'u1', email: 'ngoc@gmail.com', displayName: 'Ngọc', hasPassword, providers: [] }
  server.use(
    http.get('*/api/v1/auth/csrf', () => HttpResponse.json({ token: 't', headerName: 'X-XSRF-TOKEN' })),
    http.get('*/api/v1/me', () => HttpResponse.json(me)),
    http.delete('*/api/v1/me', async ({ request }) => {
      deleteBodies.push(await request.json())
      if (deleteGate) await deleteGate
      if (deleteResponse.status === 204) return new HttpResponse(null, { status: 204 })
      const b = deleteResponse.body!
      return HttpResponse.json(
        { ...b, status: deleteResponse.status },
        { status: deleteResponse.status, headers: { 'Content-Type': 'application/problem+json' } },
      )
    }),
  )
  const router = createMemoryRouter(
    [
      { path: '/settings', element: <SettingsPage /> },
      { path: '/login', element: <p>Trang đăng nhập</p> },
    ],
    { initialEntries: ['/settings'] },
  )
  render(
    <Providers client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <RouterProvider router={router} />
    </Providers>,
  )
}

async function openDialog() {
  await userEvent.click(await screen.findByRole('button', { name: 'Xóa tài khoản' }))
  return screen.findByRole('alertdialog')
}

beforeEach(() => localStorage.clear())

it('chỉ cho xóa khi gõ đúng email', async () => {
  renderPage()
  const dialog = await openDialog()
  const confirm = within(dialog).getByRole('button', { name: 'Xóa vĩnh viễn' })
  await userEvent.type(within(dialog).getByLabelText('Gõ ngoc@gmail.com để xác nhận'), 'ngoc@gmail')
  await userEvent.type(within(dialog).getByLabelText('Mật khẩu'), 'x')
  expect(confirm).toBeDisabled()
  const email = within(dialog).getByLabelText('Gõ ngoc@gmail.com để xác nhận')
  await userEvent.clear(email)
  await userEvent.type(email, ' Ngoc@Gmail.com ')
  expect(confirm).toBeEnabled()
  await userEvent.clear(within(dialog).getByLabelText('Mật khẩu'))
  expect(confirm).toBeDisabled()
})

it('xóa tài khoản rồi về trang đăng nhập', async () => {
  const success = vi.spyOn(toast, 'success')
  renderPage()
  const dialog = await openDialog()
  await userEvent.type(within(dialog).getByLabelText('Gõ ngoc@gmail.com để xác nhận'), ' Ngoc@Gmail.com ')
  await userEvent.type(within(dialog).getByLabelText('Mật khẩu'), 'x')
  await userEvent.click(within(dialog).getByRole('button', { name: 'Xóa vĩnh viễn' }))
  expect(await screen.findByText('Trang đăng nhập')).toBeInTheDocument()
  expect(deleteBodies).toEqual([{ confirmEmail: ' Ngoc@Gmail.com ', password: 'x' }])
  expect(success).toHaveBeenCalledWith('Đã xóa tài khoản')
})

it('báo sai mật khẩu và giữ dialog mở', async () => {
  renderPage()
  deleteResponse = { status: 403, body: { code: 'WRONG_PASSWORD', detail: 'Mật khẩu hiện tại không đúng' } }
  const dialog = await openDialog()
  await userEvent.type(within(dialog).getByLabelText('Gõ ngoc@gmail.com để xác nhận'), 'ngoc@gmail.com')
  await userEvent.type(within(dialog).getByLabelText('Mật khẩu'), 'sai')
  await userEvent.click(within(dialog).getByRole('button', { name: 'Xóa vĩnh viễn' }))
  expect(await within(dialog).findByText('Mật khẩu hiện tại không đúng')).toBeInTheDocument()
  expect(screen.getByRole('alertdialog')).toBeInTheDocument()
})

it('tài khoản Google chỉ cần gõ email', async () => {
  renderPage(false)
  const dialog = await openDialog()
  expect(within(dialog).queryByLabelText('Mật khẩu')).not.toBeInTheDocument()
  await userEvent.type(within(dialog).getByLabelText('Gõ ngoc@gmail.com để xác nhận'), 'ngoc@gmail.com')
  const confirm = within(dialog).getByRole('button', { name: 'Xóa vĩnh viễn' })
  expect(confirm).toBeEnabled()
  await userEvent.click(confirm)
  await waitFor(() => expect(deleteBodies).toEqual([{ confirmEmail: 'ngoc@gmail.com' }]))
})

it('hủy đóng dialog mà không gọi API', async () => {
  renderPage()
  const dialog = await openDialog()
  await userEvent.click(within(dialog).getByRole('button', { name: 'Hủy' }))
  await waitFor(() => expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument())
  expect(deleteBodies).toEqual([])
})

it('giữ dialog mở khi đang gửi rồi vẫn đăng xuất khi xóa xong', async () => {
  const success = vi.spyOn(toast, 'success')
  renderPage()
  let release!: () => void
  deleteGate = new Promise<void>((resolve) => (release = resolve))
  const dialog = await openDialog()
  await userEvent.type(within(dialog).getByLabelText('Gõ ngoc@gmail.com để xác nhận'), 'ngoc@gmail.com')
  await userEvent.type(within(dialog).getByLabelText('Mật khẩu'), 'x')
  await userEvent.click(within(dialog).getByRole('button', { name: 'Xóa vĩnh viễn' }))
  await waitFor(() => expect(deleteBodies).toHaveLength(1))
  expect(within(dialog).getByRole('button', { name: 'Hủy' })).toBeDisabled()
  await userEvent.keyboard('{Escape}')
  expect(screen.getByRole('alertdialog')).toBeInTheDocument()
  release()
  expect(await screen.findByText('Trang đăng nhập')).toBeInTheDocument()
  expect(success).toHaveBeenCalledWith('Đã xóa tài khoản')
})

it('hiện lỗi email không khớp trong dialog và xóa lỗi khi sửa', async () => {
  renderPage()
  deleteResponse = {
    status: 400,
    body: { code: 'VALIDATION_FAILED', detail: 'Dữ liệu không hợp lệ', errors: [{ field: 'confirmEmail', message: 'Email không khớp' }] },
  }
  const dialog = await openDialog()
  const email = within(dialog).getByLabelText('Gõ ngoc@gmail.com để xác nhận')
  await userEvent.type(email, 'ngoc@gmail.com')
  await userEvent.type(within(dialog).getByLabelText('Mật khẩu'), 'x')
  await userEvent.click(within(dialog).getByRole('button', { name: 'Xóa vĩnh viễn' }))
  expect(await within(dialog).findByText('Email không khớp')).toBeInTheDocument()
  await userEvent.type(email, ' ')
  expect(within(dialog).queryByText('Email không khớp')).not.toBeInTheDocument()
})

it('hiện lỗi chung trong dialog khi máy chủ lỗi và giữ dialog mở', async () => {
  renderPage()
  deleteResponse = { status: 500, body: { code: 'INTERNAL_ERROR', detail: 'Lỗi máy chủ' } }
  const dialog = await openDialog()
  await userEvent.type(within(dialog).getByLabelText('Gõ ngoc@gmail.com để xác nhận'), 'ngoc@gmail.com')
  await userEvent.type(within(dialog).getByLabelText('Mật khẩu'), 'x')
  await userEvent.click(within(dialog).getByRole('button', { name: 'Xóa vĩnh viễn' }))
  expect(await within(dialog).findByText('Lỗi máy chủ')).toBeInTheDocument()
  expect(screen.getByRole('alertdialog')).toBeInTheDocument()
})
