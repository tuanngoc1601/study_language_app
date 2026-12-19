import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { Providers } from '@/app/providers'
import { server } from '@/test/server'
import { DecksPage } from './DecksPage'

const base = { description: '', createdAt: '', updatedAt: '' }
let decks: { id: string; name: string; entryCount: number; description: string; createdAt: string; updatedAt: string }[]

function renderPage() {
  const router = createMemoryRouter([{ path: '/decks', element: <DecksPage /> }], { initialEntries: ['/decks'] })
  render(
    <Providers>
      <RouterProvider router={router} />
    </Providers>,
  )
}

beforeEach(() => {
  decks = [
    { ...base, id: 'd1', name: 'Động vật', entryCount: 12 },
    { ...base, id: 'd2', name: 'Đồ ăn', entryCount: 3 },
  ]
  server.use(
    http.get('*/api/v1/auth/csrf', () => HttpResponse.json({ token: 't' })),
    http.get('*/api/v1/decks', () => HttpResponse.json(decks)),
  )
})

const taken = () =>
  HttpResponse.json({ status: 409, code: 'DECK_NAME_TAKEN', detail: 'Tên bộ từ đã tồn tại' }, { status: 409 })

it('liệt kê bộ từ kèm số từ và liên kết', async () => {
  renderPage()
  expect(await screen.findByRole('link', { name: 'Động vật' })).toHaveAttribute('href', '/decks/d1')
  expect(screen.getByText('12 từ')).toBeInTheDocument()
  expect(screen.getByText('3 từ')).toBeInTheDocument()
  expect(screen.getAllByRole('link', { name: 'Luyện' })[0]).toHaveAttribute('href', '/practice?deck=d1')
  expect(screen.getByRole('button', { name: 'Tùy chọn bộ từ Động vật' })).toBeInTheDocument()
})

it('trạng thái trống', async () => {
  decks = []
  renderPage()
  expect(await screen.findByText('Bạn chưa có bộ từ nào')).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Tạo bộ từ đầu tiên' })).toBeInTheDocument()
})

it('tạo bộ mới và báo thành công', async () => {
  server.use(
    http.post('*/api/v1/decks', async ({ request }) => {
      const body = (await request.json()) as { name: string }
      decks = [...decks, { ...base, id: 'd3', name: body.name, entryCount: 0 }]
      return HttpResponse.json(decks[2], { status: 201 })
    }),
  )
  const user = userEvent.setup()
  renderPage()
  await user.click(await screen.findByRole('button', { name: '+ Bộ từ mới' }))
  await user.type(screen.getByLabelText('Tên bộ từ'), 'Du lịch')
  await user.click(screen.getByRole('button', { name: 'Tạo bộ từ' }))
  expect(await screen.findByText('Đã tạo bộ từ')).toBeInTheDocument()
  expect(await screen.findByRole('link', { name: 'Du lịch' })).toBeInTheDocument()
  expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
})

it('tên rỗng hiện lỗi phía client', async () => {
  const user = userEvent.setup()
  renderPage()
  await user.click(await screen.findByRole('button', { name: '+ Bộ từ mới' }))
  await user.click(screen.getByRole('button', { name: 'Tạo bộ từ' }))
  expect(await screen.findByText('Tên bộ từ cần 1–60 ký tự')).toBeInTheDocument()
})

it('tên trùng hiện lỗi dưới ô tên', async () => {
  server.use(http.post('*/api/v1/decks', taken))
  const user = userEvent.setup()
  renderPage()
  await user.click(await screen.findByRole('button', { name: '+ Bộ từ mới' }))
  await user.type(screen.getByLabelText('Tên bộ từ'), 'Đồ ăn')
  await user.click(screen.getByRole('button', { name: 'Tạo bộ từ' }))
  const error = await screen.findByText('Tên bộ từ đã tồn tại')
  expect(screen.getByLabelText('Tên bộ từ')).toHaveAccessibleDescription('Tên bộ từ đã tồn tại')
  expect(error).toBeInTheDocument()
  expect(screen.getByRole('dialog')).toBeInTheDocument()
})

it('sửa tên bộ từ', async () => {
  let sent: unknown
  server.use(
    http.patch('*/api/v1/decks/d1', async ({ request }) => {
      sent = await request.json()
      decks = [{ ...decks[0], name: 'Thú cưng' }, decks[1]]
      return HttpResponse.json(decks[0])
    }),
  )
  const user = userEvent.setup()
  renderPage()
  await user.click(await screen.findByRole('button', { name: 'Tùy chọn bộ từ Động vật' }))
  await user.click(await screen.findByRole('menuitem', { name: 'Sửa' }))
  const input = screen.getByLabelText('Tên bộ từ')
  expect(input).toHaveValue('Động vật')
  await user.clear(input)
  await user.type(input, 'Thú cưng')
  await user.click(screen.getByRole('button', { name: 'Lưu thay đổi' }))
  expect(await screen.findByText('Đã lưu thay đổi')).toBeInTheDocument()
  expect(await screen.findByRole('link', { name: 'Thú cưng' })).toBeInTheDocument()
  expect(sent).toMatchObject({ name: 'Thú cưng' })
})

it('xóa hiện đúng số từ và cập nhật danh sách', async () => {
  server.use(
    http.delete('*/api/v1/decks/d1', () => {
      decks = [decks[1]]
      return new HttpResponse(null, { status: 204 })
    }),
  )
  const user = userEvent.setup()
  renderPage()
  await user.click(await screen.findByRole('button', { name: 'Tùy chọn bộ từ Động vật' }))
  await user.click(await screen.findByRole('menuitem', { name: 'Xóa' }))
  const dialog = await screen.findByRole('alertdialog')
  expect(within(dialog).getByText('Xóa bộ từ “Động vật”?')).toBeInTheDocument()
  expect(within(dialog).getByText('12 từ trong bộ cũng sẽ bị xóa. Không thể hoàn tác.')).toBeInTheDocument()
  await user.click(within(dialog).getByRole('button', { name: 'Xóa bộ từ' }))
  expect(await screen.findByText('Đã xóa bộ từ')).toBeInTheDocument()
  await waitFor(() => expect(screen.queryByRole('link', { name: 'Động vật' })).not.toBeInTheDocument())
})

it('xóa bị 404 vẫn coi là thành công', async () => {
  server.use(
    http.delete('*/api/v1/decks/d1', () => {
      decks = [decks[1]]
      return HttpResponse.json({ status: 404, code: 'NOT_FOUND', detail: 'Không tìm thấy' }, { status: 404 })
    }),
  )
  const user = userEvent.setup()
  renderPage()
  await user.click(await screen.findByRole('button', { name: 'Tùy chọn bộ từ Động vật' }))
  await user.click(await screen.findByRole('menuitem', { name: 'Xóa' }))
  await user.click(within(await screen.findByRole('alertdialog')).getByRole('button', { name: 'Xóa bộ từ' }))
  expect(await screen.findByText('Đã xóa bộ từ')).toBeInTheDocument()
  await waitFor(() => expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument())
  await waitFor(() => expect(screen.queryByRole('link', { name: 'Động vật' })).not.toBeInTheDocument())
})

it('mô tả quá 300 ký tự bị chặn ở client, 300 ký tự được nhận', async () => {
  let calls = 0
  server.use(
    http.post('*/api/v1/decks', () => {
      calls++
      return HttpResponse.json({ ...base, id: 'd3', name: 'X', entryCount: 0 }, { status: 201 })
    }),
  )
  const user = userEvent.setup()
  renderPage()
  await user.click(await screen.findByRole('button', { name: '+ Bộ từ mới' }))
  await user.type(screen.getByLabelText('Tên bộ từ'), 'X')
  const desc = screen.getByLabelText('Mô tả (không bắt buộc)')
  await user.click(desc)
  await user.paste('a'.repeat(301))
  await user.click(screen.getByRole('button', { name: 'Tạo bộ từ' }))
  expect(await screen.findByText('Mô tả tối đa 300 ký tự')).toBeInTheDocument()
  expect(desc).toHaveAccessibleDescription('Mô tả tối đa 300 ký tự')
  expect(calls).toBe(0)
  await user.clear(desc)
  await user.click(desc)
  await user.paste('a'.repeat(300))
  await user.click(screen.getByRole('button', { name: 'Tạo bộ từ' }))
  expect(await screen.findByText('Đã tạo bộ từ')).toBeInTheDocument()
  expect(calls).toBe(1)
})

it('mục Sửa / Xóa trong menu cao ít nhất 44px', async () => {
  const user = userEvent.setup()
  renderPage()
  await user.click(await screen.findByRole('button', { name: 'Tùy chọn bộ từ Động vật' }))
  for (const name of ['Sửa', 'Xóa']) {
    expect(await screen.findByRole('menuitem', { name })).toHaveClass('min-h-11')
  }
})

it('đóng hộp thoại sửa / xóa trả focus về nút ⋯ của bộ đó', async () => {
  const user = userEvent.setup()
  renderPage()
  const trigger = await screen.findByRole('button', { name: 'Tùy chọn bộ từ Đồ ăn' })
  await user.click(trigger)
  await user.click(await screen.findByRole('menuitem', { name: 'Sửa' }))
  await user.click(await screen.findByRole('button', { name: 'Hủy' }))
  await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
  await waitFor(() => expect(trigger).toHaveFocus())

  await user.click(trigger)
  await user.click(await screen.findByRole('menuitem', { name: 'Xóa' }))
  await user.click(within(await screen.findByRole('alertdialog')).getByRole('button', { name: 'Hủy' }))
  await waitFor(() => expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument())
  await waitFor(() => expect(trigger).toHaveFocus())
})
