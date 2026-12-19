import { focusManager } from '@tanstack/react-query'
import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { toast } from 'sonner'
import { Providers } from '@/app/providers'
import { server } from '@/test/server'
import { BulkImportPage } from './BulkImportPage'

let bulkBodies: { deckId: string; items: { en: string[]; vi: string[] }[] }[]
let duplicateBodies: { en: string[] }[]
let duplicates: { id: string; deckId: string; deckName: string; en: string[]; vi: string[] }[]

function renderPage() {
  const router = createMemoryRouter(
    [
      { path: '/decks', element: <p>Danh sách bộ từ</p> },
      { path: '/decks/:deckId', element: <p>Trang bộ từ</p> },
      { path: '/decks/:deckId/import', element: <BulkImportPage /> },
    ],
    { initialEntries: ['/decks/d1/import'] },
  )
  render(
    <Providers>
      <RouterProvider router={router} />
    </Providers>,
  )
  return router
}

const box = () => screen.findByRole('textbox', { name: /Mỗi dòng một từ/ })
async function paste(text: string) {
  fireEvent.change(await box(), { target: { value: text } })
}

beforeEach(() => {
  bulkBodies = []
  duplicateBodies = []
  duplicates = []
  server.use(
    http.get('*/api/v1/auth/csrf', () => HttpResponse.json({ token: 't' })),
    http.get('*/api/v1/decks/d1', () =>
      HttpResponse.json({ id: 'd1', name: 'Động vật', description: '', entryCount: 0, createdAt: '', updatedAt: '' }),
    ),
    http.get('*/api/v1/decks', () => HttpResponse.json([])),
    http.post('*/api/v1/entries/duplicates', async ({ request }) => {
      duplicateBodies.push((await request.json()) as { en: string[] })
      return HttpResponse.json(duplicates)
    }),
    http.post('*/api/v1/entries/bulk', async ({ request }) => {
      const body = (await request.json()) as (typeof bulkBodies)[number]
      bulkBodies.push(body)
      return HttpResponse.json({ created: body.items.length })
    }),
  )
})

afterEach(() => toast.dismiss())

it('hiện tiêu đề, nhãn và gợi ý ví dụ', async () => {
  renderPage()
  expect(await screen.findByRole('heading', { level: 1, name: 'Dán nhiều từ vào “Động vật”' })).toBeInTheDocument()
  expect(await box()).toBeInTheDocument()
  expect(screen.getByText(/big; large = to; lớn/)).toBeInTheDocument()
})

it('xem trước đúng số dòng hợp lệ / lỗi kèm lý do, nút đếm đúng', async () => {
  renderPage()
  await paste('apple = quả táo\nbig; large = to; lớn\nthiếu dấu\n\ncat = ')
  const save = await screen.findByRole('button', { name: 'Lưu 2 từ (bỏ 2 dòng lỗi)' })
  expect(save).toBeEnabled()
  const rows = screen.getAllByRole('row').slice(1)
  expect(rows).toHaveLength(4)
  expect(within(rows[0]).getByText('apple')).toBeInTheDocument()
  expect(within(rows[0]).getByText('quả táo')).toBeInTheDocument()
  expect(within(rows[1]).getByText('big; large')).toBeInTheDocument()
  expect(within(rows[2]).getByText('Thiếu dấu "="')).toBeInTheDocument()
  expect(within(rows[3]).getByText('Thiếu phần tiếng Việt')).toBeInTheDocument()
})

it('không có dòng lỗi thì nút là "Lưu <n> từ"; chưa có dòng hợp lệ thì khóa', async () => {
  renderPage()
  expect(await screen.findByRole('button', { name: 'Lưu 0 từ' })).toBeDisabled()
  await paste('apple = táo')
  expect(await screen.findByRole('button', { name: 'Lưu 1 từ' })).toBeEnabled()
})

it('gọi kiểm tra trùng một lần và gắn nhãn dòng trùng (vẫn được lưu)', async () => {
  duplicates = [{ id: 'x', deckId: 'd2', deckName: 'Trái cây', en: ['Apple'], vi: ['táo'] }]
  renderPage()
  await paste('apple = quả táo\ncat = con mèo')
  expect(await screen.findByText('Đã có trong “Trái cây”')).toBeInTheDocument()
  // Lọc theo "cat": yêu cầu còn dang dở của test trước có thể rơi vào đây.
  const mine = duplicateBodies.filter((body) => body.en.includes('cat'))
  expect(mine).toHaveLength(1)
  expect(mine[0].en.sort()).toEqual(['apple', 'cat'])
  expect(screen.getByRole('button', { name: 'Lưu 2 từ' })).toBeEnabled()
})

it('trên 500 dòng hợp lệ khóa nút và báo giới hạn', async () => {
  renderPage()
  await paste(Array.from({ length: 501 }, (_, i) => `w${i} = từ ${i}`).join('\n'))
  expect(await screen.findByText('Mỗi lần thêm tối đa 500 từ')).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Lưu 501 từ' })).toBeDisabled()
})

it('lưu gửi đúng items (chỉ dòng hợp lệ), báo thành công và về trang bộ từ', async () => {
  const user = userEvent.setup()
  const router = renderPage()
  await paste('big; large = to; lớn\nlỗi\ncat = con mèo')
  await user.click(await screen.findByRole('button', { name: 'Lưu 2 từ (bỏ 1 dòng lỗi)' }))
  await waitFor(() => expect(router.state.location.pathname).toBe('/decks/d1'))
  expect(bulkBodies).toEqual([
    {
      deckId: 'd1',
      items: [
        { en: ['big', 'large'], vi: ['to', 'lớn'] },
        { en: ['cat'], vi: ['con mèo'] },
      ],
    },
  ])
  expect(await screen.findByText('Đã thêm 2 từ')).toBeInTheDocument()
})

it('rời trang khi đã nhập văn bản thì hỏi xác nhận', async () => {
  const user = userEvent.setup()
  const router = renderPage()
  await paste('apple = táo')
  await screen.findByRole('button', { name: 'Lưu 1 từ' })
  await router.navigate('/decks')
  const dialog = await screen.findByRole('alertdialog', { name: 'Bỏ văn bản đang dán?' })
  expect(router.state.location.pathname).toBe('/decks/d1/import')
  await user.click(within(dialog).getByRole('button', { name: 'Ở lại' }))
  expect(router.state.location.pathname).toBe('/decks/d1/import')
  await router.navigate('/decks')
  await user.click(await screen.findByRole('button', { name: 'Bỏ đi' }))
  await waitFor(() => expect(router.state.location.pathname).toBe('/decks'))
})

it('chưa nhập gì thì rời trang không hỏi', async () => {
  const router = renderPage()
  await box()
  await router.navigate('/decks')
  expect(router.state.location.pathname).toBe('/decks')
  expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument()
})

it('bộ từ không còn tồn tại thì về danh sách kèm thông báo', async () => {
  server.use(
    http.get('*/api/v1/decks/d1', () =>
      HttpResponse.json({ status: 404, code: 'DECK_NOT_FOUND', detail: 'Không tìm thấy' }, { status: 404 }),
    ),
  )
  const router = renderPage()
  await waitFor(() => expect(router.state.location.pathname).toBe('/decks'))
  expect(await screen.findByText('Bộ từ không còn tồn tại')).toBeInTheDocument()
})

it('bộ bị xóa ở tab khác khi đang có văn bản: về danh sách, không hỏi xác nhận', async () => {
  const router = renderPage()
  await paste('apple = táo')
  await screen.findByRole('button', { name: 'Lưu 1 từ' })
  server.use(
    http.get('*/api/v1/decks/d1', () =>
      HttpResponse.json({ status: 404, code: 'DECK_NOT_FOUND', detail: 'Không tìm thấy' }, { status: 404 }),
    ),
  )
  // Quay lại tab → TanStack Query tải lại bộ từ và nhận 404.
  act(() => {
    focusManager.setFocused(false)
    focusManager.setFocused(true)
  })
  await waitFor(() => expect(router.state.location.pathname).toBe('/decks'))
  expect(await screen.findByText('Bộ từ không còn tồn tại')).toBeInTheDocument()
  expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument()
  act(() => focusManager.setFocused(undefined))
})

it('dòng quá 20 đáp án hoặc đáp án quá 200 ký tự bị đánh dấu lỗi, không gửi đi', async () => {
  const user = userEvent.setup()
  renderPage()
  const many = Array.from({ length: 21 }, (_, i) => `w${i}`).join('; ')
  await paste(`${many} = nghĩa\ncat = ${'y'.repeat(201)}\ndog = chó`)
  const save = await screen.findByRole('button', { name: 'Lưu 1 từ (bỏ 2 dòng lỗi)' })
  const rows = screen.getAllByRole('row').slice(1)
  expect(within(rows[0]).getByText('Tối đa 20 đáp án mỗi bên')).toBeInTheDocument()
  expect(within(rows[1]).getByText('Mỗi đáp án tối đa 200 ký tự')).toBeInTheDocument()
  await user.click(save)
  await waitFor(() => expect(bulkBodies).toHaveLength(1))
  expect(bulkBodies[0].items).toEqual([{ en: ['dog'], vi: ['chó'] }])
})

it('lỗi items[i] từ server hiện ở đúng số dòng trong bản xem trước', async () => {
  server.use(
    http.post('*/api/v1/entries/bulk', () =>
      HttpResponse.json(
        {
          status: 400,
          code: 'VALIDATION_FAILED',
          detail: 'Dữ liệu không hợp lệ',
          errors: [{ field: 'items[1].vi', message: 'Cần ít nhất một nghĩa tiếng Việt' }],
        },
        { status: 400 },
      ),
    ),
  )
  const user = userEvent.setup()
  renderPage()
  // Dòng 2 lỗi phía client nên items[1] là dòng 3.
  await paste('apple = táo\nlỗi\ncat = mèo')
  await user.click(await screen.findByRole('button', { name: 'Lưu 2 từ (bỏ 1 dòng lỗi)' }))
  const rows = await screen.findAllByRole('row')
  await waitFor(() => expect(within(rows[3]).getByText('Cần ít nhất một nghĩa tiếng Việt')).toBeInTheDocument())
  expect(await screen.findByText('Dòng 3 không hợp lệ')).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Lưu 1 từ (bỏ 2 dòng lỗi)' })).toBeEnabled()
  expect(screen.queryByText('Dữ liệu không hợp lệ')).not.toBeInTheDocument()
  // Sửa văn bản thì bỏ lỗi từ server.
  await paste('apple = táo\nlỗi\ncat = con mèo')
  await waitFor(() => expect(screen.getByRole('button', { name: 'Lưu 2 từ (bỏ 1 dòng lỗi)' })).toBeEnabled())
})
