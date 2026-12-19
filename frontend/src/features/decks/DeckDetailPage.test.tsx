import { act, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { Providers } from '@/app/providers'
import { toast } from 'sonner'
import { server } from '@/test/server'
import type { Deck, Entry } from './api'
import { DeckDetailPage } from './DeckDetailPage'

const deck = (over: Partial<Deck> = {}): Deck => ({
  id: 'd1',
  name: 'Động vật',
  description: '',
  entryCount: 3,
  createdAt: '',
  updatedAt: '',
  ...over,
})

const entry = (i: number, over: Partial<Entry> = {}): Entry => ({
  id: `e${i}`,
  deckId: 'd1',
  en: [`word${i}`],
  vi: [`từ ${i}`],
  note: null,
  correctCount: 0,
  wrongCount: 0,
  createdAt: `2026-12-01T00:00:${String(i % 60).padStart(2, '0')}Z`,
  updatedAt: '2026-12-01T00:00:00Z',
  ...over,
})

let currentDeck: Deck
let entries: Entry[]
let entryRequests: { q: string | null; sort: string | null; page: string | null }[]

function renderPage(path = '/decks/d1') {
  const router = createMemoryRouter(
    [
      { path: '/decks', element: <p>Danh sách bộ từ</p> },
      { path: '/decks/:deckId', element: <DeckDetailPage /> },
      { path: '/decks/:deckId/import', element: <p>Trang dán nhiều từ</p> },
    ],
    { initialEntries: [path] },
  )
  render(
    <Providers>
      <RouterProvider router={router} />
    </Providers>,
  )
  return router
}

beforeEach(() => {
  currentDeck = deck()
  entries = [
    entry(1, { en: ['apple'], vi: ['quả táo', 'trái táo'], correctCount: 2, wrongCount: 1 }),
    entry(2, { en: ['big', 'large'], vi: ['to'] }),
    entry(3, { en: ['cat'], vi: ['con mèo'] }),
  ]
  entryRequests = []
  server.use(
    http.get('*/api/v1/auth/csrf', () => HttpResponse.json({ token: 't' })),
    http.get('*/api/v1/decks', () => HttpResponse.json([currentDeck])),
    http.get('*/api/v1/decks/d1', () => HttpResponse.json(currentDeck)),
    http.get('*/api/v1/entries', ({ request }) => {
      const url = new URL(request.url)
      const q = url.searchParams.get('q')
      const page = Number(url.searchParams.get('page') ?? '0')
      const size = Number(url.searchParams.get('size') ?? '50')
      entryRequests.push({ q, sort: url.searchParams.get('sort'), page: url.searchParams.get('page') })
      const matched = q ? entries.filter((e) => [...e.en, ...e.vi].some((a) => a.includes(q))) : entries
      return HttpResponse.json({
        items: matched.slice(page * size, page * size + size),
        page,
        size,
        totalItems: matched.length,
        totalPages: Math.ceil(matched.length / size),
      })
    }),
  )
})

afterEach(() => {
  vi.useRealTimers()
  // Sonner giữ thông báo ở trạng thái toàn cục: xóa để test sau không thấy thông báo cũ.
  toast.dismiss()
})

it('hiện tiêu đề, nút luyện tập và danh sách từ với đáp án nối bằng "; "', async () => {
  renderPage()
  expect(await screen.findByRole('heading', { level: 1, name: 'Động vật · 3 từ' })).toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'Luyện tập' })).toHaveAttribute('href', '/practice?deck=d1')
  expect(await screen.findByText('apple')).toBeInTheDocument()
  expect(screen.getByText('quả táo; trái táo')).toBeInTheDocument()
  expect(screen.getByText('big; large')).toBeInTheDocument()
  expect(screen.getAllByRole('listitem')).toHaveLength(3)
})

it('số lần đúng / sai có aria-label', async () => {
  renderPage()
  expect(await screen.findByLabelText('Đúng 2 lần, sai 1 lần')).toBeInTheDocument()
  expect(screen.getAllByLabelText('Đúng 0 lần, sai 0 lần')).toHaveLength(2)
})

it('"Xem thêm" nối trang tiếp theo, không trùng dòng', async () => {
  entries = Array.from({ length: 60 }, (_, i) => entry(i + 1))
  currentDeck = deck({ entryCount: 60 })
  const user = userEvent.setup()
  renderPage()
  expect(await screen.findByText('word1')).toBeInTheDocument()
  expect(screen.getAllByRole('listitem')).toHaveLength(50)
  await user.click(screen.getByRole('button', { name: 'Xem thêm' }))
  expect(await screen.findByText('word60')).toBeInTheDocument()
  const items = screen.getAllByRole('listitem')
  expect(items).toHaveLength(60)
  expect(new Set(items.map((li) => li.textContent)).size).toBe(60)
  expect(screen.queryByRole('button', { name: 'Xem thêm' })).not.toBeInTheDocument()
})

it('tìm kiếm cập nhật ?q= sau 300 ms và báo không có kết quả', async () => {
  vi.useFakeTimers({ shouldAdvanceTime: true })
  const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime })
  const router = renderPage()
  await screen.findByText('apple')
  await user.type(screen.getByRole('searchbox', { name: 'Tìm kiếm' }), 'táo')
  expect(router.state.location.search).toBe('')
  act(() => {
    vi.advanceTimersByTime(300)
  })
  await waitFor(() => expect(new URLSearchParams(router.state.location.search).get('q')).toBe('táo'))
  await waitFor(() => expect(entryRequests.some((r) => r.q === 'táo')).toBe(true))
  expect(await screen.findByText('quả táo; trái táo')).toBeInTheDocument()
  await waitFor(() => expect(screen.queryByText('cat')).not.toBeInTheDocument())

  await user.clear(screen.getByRole('searchbox', { name: 'Tìm kiếm' }))
  await user.type(screen.getByRole('searchbox', { name: 'Tìm kiếm' }), 'xyz')
  act(() => {
    vi.advanceTimersByTime(300)
  })
  expect(await screen.findByText('Không có từ nào khớp “xyz”')).toBeInTheDocument()
})

it('đọc ?q= và ?sort= từ URL khi mở trang', async () => {
  renderPage('/decks/d1?q=cat&sort=az')
  expect(await screen.findByText('con mèo')).toBeInTheDocument()
  expect(screen.getByRole('searchbox', { name: 'Tìm kiếm' })).toHaveValue('cat')
  expect(screen.getByRole('combobox', { name: 'Sắp xếp' })).toHaveTextContent('A → Z')
  expect(entryRequests[0]).toMatchObject({ q: 'cat', sort: 'az' })
})

it('đổi sắp xếp lưu ?sort= và tải lại danh sách', async () => {
  const user = userEvent.setup()
  const router = renderPage()
  await screen.findByText('apple')
  expect(entryRequests[0]).toMatchObject({ sort: 'newest' })
  await user.click(screen.getByRole('combobox', { name: 'Sắp xếp' }))
  await user.click(await screen.findByRole('option', { name: 'Hay sai' }))
  await waitFor(() => expect(new URLSearchParams(router.state.location.search).get('sort')).toBe('hardest'))
  await waitFor(() => expect(entryRequests.some((r) => r.sort === 'hardest')).toBe(true))
  expect(screen.getByRole('combobox', { name: 'Sắp xếp' })).toHaveTextContent('Hay sai')
})

it('bộ trống hiện lời nhắc và nút "Thêm từ đầu tiên" mở form', async () => {
  entries = []
  currentDeck = deck({ entryCount: 0 })
  const user = userEvent.setup()
  renderPage()
  expect(await screen.findByText('Bộ từ này chưa có từ nào')).toBeInTheDocument()
  await user.click(screen.getByRole('button', { name: 'Thêm từ đầu tiên' }))
  expect(await screen.findByRole('dialog', { name: 'Thêm từ' })).toBeInTheDocument()
})

it('menu "+ Thêm từ" có "Thêm một từ" và "Dán nhiều từ"', async () => {
  const user = userEvent.setup()
  const router = renderPage()
  await screen.findByText('apple')
  await user.click(screen.getByRole('button', { name: '+ Thêm từ' }))
  await user.click(await screen.findByRole('menuitem', { name: 'Thêm một từ' }))
  expect(await screen.findByRole('dialog', { name: 'Thêm từ' })).toBeInTheDocument()
  await user.keyboard('{Escape}')
  await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
  await user.click(screen.getByRole('button', { name: '+ Thêm từ' }))
  await user.click(await screen.findByRole('menuitem', { name: 'Dán nhiều từ' }))
  expect(await screen.findByText('Trang dán nhiều từ')).toBeInTheDocument()
  expect(router.state.location.pathname).toBe('/decks/d1/import')
})

it('sửa từ mở form với dữ liệu sẵn', async () => {
  const user = userEvent.setup()
  renderPage()
  await user.click(await screen.findByRole('button', { name: 'Tùy chọn từ big' }))
  await user.click(await screen.findByRole('menuitem', { name: 'Sửa' }))
  const dialog = await screen.findByRole('dialog', { name: 'Sửa từ' })
  expect(within(dialog).getByLabelText('Tiếng Anh')).toHaveValue('big; large')
})

it('xóa từ ngay, "Hoàn tác" khôi phục đúng dữ liệu', async () => {
  let deleted = ''
  let restored: unknown
  server.use(
    http.delete('*/api/v1/entries/:id', ({ params }) => {
      deleted = String(params.id)
      entries = entries.filter((e) => e.id !== params.id)
      return new HttpResponse(null, { status: 204 })
    }),
    http.post('*/api/v1/entries/restore', async ({ request }) => {
      restored = await request.json()
      entries = [entry(1, { en: ['apple'], vi: ['quả táo', 'trái táo'], correctCount: 2, wrongCount: 1 }), ...entries]
      return HttpResponse.json(entries[0], { status: 201 })
    }),
  )
  const user = userEvent.setup()
  renderPage()
  await user.click(await screen.findByRole('button', { name: 'Tùy chọn từ apple' }))
  await user.click(await screen.findByRole('menuitem', { name: 'Xóa' }))
  expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument()
  expect(await screen.findByText('Đã xóa từ')).toBeInTheDocument()
  expect(deleted).toBe('e1')
  await waitFor(() => expect(screen.queryByText('apple')).not.toBeInTheDocument())
  await user.click(screen.getByRole('button', { name: 'Hoàn tác' }))
  await waitFor(() =>
    expect(restored).toEqual({
      id: 'e1',
      deckId: 'd1',
      en: ['apple'],
      vi: ['quả táo', 'trái táo'],
      correctCount: 2,
      wrongCount: 1,
      createdAt: entry(1).createdAt,
    }),
  )
  expect(await screen.findByText('apple')).toBeInTheDocument()
})

it.each([
  [409, 'ENTRY_EXISTS', 'Từ này đã được khôi phục'],
  [404, 'DECK_NOT_FOUND', 'Bộ từ không còn tồn tại'],
])('hoàn tác bị %i (%s) báo lỗi tương ứng', async (status, code, message) => {
  server.use(
    http.delete('*/api/v1/entries/:id', () => new HttpResponse(null, { status: 204 })),
    http.post('*/api/v1/entries/restore', () =>
      HttpResponse.json({ status, code, detail: 'x' }, { status }),
    ),
  )
  const user = userEvent.setup()
  renderPage()
  await user.click(await screen.findByRole('button', { name: 'Tùy chọn từ cat' }))
  await user.click(await screen.findByRole('menuitem', { name: 'Xóa' }))
  await user.click(await screen.findByRole('button', { name: 'Hoàn tác' }))
  expect(await screen.findByText(message)).toBeInTheDocument()
})

it('bộ đã bị xóa → về /decks kèm thông báo một lần', async () => {
  server.use(
    http.get('*/api/v1/decks/d1', () =>
      HttpResponse.json({ status: 404, code: 'DECK_NOT_FOUND', detail: 'Không tìm thấy' }, { status: 404 }),
    ),
    http.get('*/api/v1/entries', () =>
      HttpResponse.json({ status: 404, code: 'DECK_NOT_FOUND', detail: 'Không tìm thấy' }, { status: 404 }),
    ),
  )
  const router = renderPage()
  expect(await screen.findByText('Danh sách bộ từ')).toBeInTheDocument()
  expect(router.state.location.pathname).toBe('/decks')
  expect(await screen.findByText('Bộ từ không còn tồn tại')).toBeInTheDocument()
  await new Promise((r) => setTimeout(r, 50))
  expect(screen.getAllByText('Bộ từ không còn tồn tại')).toHaveLength(1)
})

it('menu bộ từ: Sửa mở form bộ từ, Xóa xong về /decks', async () => {
  server.use(http.delete('*/api/v1/decks/d1', () => new HttpResponse(null, { status: 204 })))
  const user = userEvent.setup()
  const router = renderPage()
  await screen.findByText('apple')
  await user.click(screen.getByRole('button', { name: 'Tùy chọn bộ từ' }))
  await user.click(await screen.findByRole('menuitem', { name: 'Sửa' }))
  expect(await screen.findByLabelText('Tên bộ từ')).toHaveValue('Động vật')
  await user.click(screen.getByRole('button', { name: 'Hủy' }))
  await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())

  await user.click(screen.getByRole('button', { name: 'Tùy chọn bộ từ' }))
  await user.click(await screen.findByRole('menuitem', { name: 'Xóa' }))
  await user.click(within(await screen.findByRole('alertdialog')).getByRole('button', { name: 'Xóa bộ từ' }))
  expect(await screen.findByText('Danh sách bộ từ')).toBeInTheDocument()
  expect(router.state.location.pathname).toBe('/decks')
  expect(await screen.findByText('Đã xóa bộ từ')).toBeInTheDocument()
  expect(screen.queryByText('Bộ từ không còn tồn tại')).not.toBeInTheDocument()
})

it('thêm từ vào bộ đã bị xóa (404) → về /decks kèm thông báo một lần', async () => {
  server.use(
    http.post('*/api/v1/entries', () =>
      HttpResponse.json({ status: 404, code: 'DECK_NOT_FOUND', detail: 'Không tìm thấy' }, { status: 404 }),
    ),
  )
  const user = userEvent.setup()
  const router = renderPage()
  await screen.findByText('apple')
  await user.click(screen.getByRole('button', { name: '+ Thêm từ' }))
  await user.click(await screen.findByRole('menuitem', { name: 'Thêm một từ' }))
  const dialog = await screen.findByRole('dialog', { name: 'Thêm từ' })
  await user.type(within(dialog).getByLabelText('Tiếng Anh'), 'dog')
  await user.type(within(dialog).getByLabelText('Tiếng Việt'), 'chó')
  // Bộ bị xóa ở tab khác: lần tải lại sau đó cũng 404.
  server.use(
    http.get('*/api/v1/decks/d1', () =>
      HttpResponse.json({ status: 404, code: 'DECK_NOT_FOUND', detail: 'Không tìm thấy' }, { status: 404 }),
    ),
  )
  await user.click(within(dialog).getByRole('button', { name: 'Thêm từ' }))
  await waitFor(() => expect(router.state.location.pathname).toBe('/decks'))
  expect(await screen.findByText('Bộ từ không còn tồn tại')).toBeInTheDocument()
  await new Promise((r) => setTimeout(r, 50))
  expect(screen.getAllByText('Bộ từ không còn tồn tại')).toHaveLength(1)
  expect(screen.queryByText('Không tìm thấy')).not.toBeInTheDocument()
})

it('hoàn tác bị 404 (bộ đã bị xóa) → về /decks', async () => {
  server.use(
    http.delete('*/api/v1/entries/:id', () => new HttpResponse(null, { status: 204 })),
    http.post('*/api/v1/entries/restore', () =>
      HttpResponse.json({ status: 404, code: 'DECK_NOT_FOUND', detail: 'x' }, { status: 404 }),
    ),
  )
  const user = userEvent.setup()
  const router = renderPage()
  await user.click(await screen.findByRole('button', { name: 'Tùy chọn từ cat' }))
  await user.click(await screen.findByRole('menuitem', { name: 'Xóa' }))
  await user.click(await screen.findByRole('button', { name: 'Hoàn tác' }))
  await waitFor(() => expect(router.state.location.pathname).toBe('/decks'))
  expect(await screen.findByText('Bộ từ không còn tồn tại')).toBeInTheDocument()
})

it('xóa từ chuyển focus sang nút ⋯ của dòng kế tiếp', async () => {
  server.use(
    http.delete('*/api/v1/entries/:id', ({ params }) => {
      entries = entries.filter((e) => e.id !== params.id)
      return new HttpResponse(null, { status: 204 })
    }),
  )
  const user = userEvent.setup()
  renderPage()
  await user.click(await screen.findByRole('button', { name: 'Tùy chọn từ apple' }))
  await user.click(await screen.findByRole('menuitem', { name: 'Xóa' }))
  await waitFor(() => expect(screen.queryByText('apple')).not.toBeInTheDocument())
  await waitFor(() => expect(screen.getByRole('button', { name: 'Tùy chọn từ big' })).toHaveFocus())
})

it('xóa từ cuối cùng chuyển focus về tiêu đề trang', async () => {
  entries = [entry(1, { en: ['apple'] })]
  currentDeck = deck({ entryCount: 1 })
  server.use(
    http.delete('*/api/v1/entries/:id', ({ params }) => {
      entries = entries.filter((e) => e.id !== params.id)
      return new HttpResponse(null, { status: 204 })
    }),
  )
  const user = userEvent.setup()
  renderPage()
  await user.click(await screen.findByRole('button', { name: 'Tùy chọn từ apple' }))
  await user.click(await screen.findByRole('menuitem', { name: 'Xóa' }))
  expect(await screen.findByText('Bộ từ này chưa có từ nào')).toBeInTheDocument()
  await waitFor(() => expect(screen.getByRole('heading', { level: 1 })).toHaveFocus())
})

it('đóng hộp thoại mở từ menu trả focus về nút ⋯ đã mở menu', async () => {
  const user = userEvent.setup()
  renderPage()
  await user.click(await screen.findByRole('button', { name: 'Tùy chọn từ big' }))
  await user.click(await screen.findByRole('menuitem', { name: 'Sửa' }))
  await screen.findByRole('dialog', { name: 'Sửa từ' })
  await user.keyboard('{Escape}')
  await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
  await waitFor(() => expect(screen.getByRole('button', { name: 'Tùy chọn từ big' })).toHaveFocus())

  await user.click(screen.getByRole('button', { name: 'Tùy chọn bộ từ' }))
  await user.click(await screen.findByRole('menuitem', { name: 'Sửa' }))
  await user.click(await screen.findByRole('button', { name: 'Hủy' }))
  await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
  await waitFor(() => expect(screen.getByRole('button', { name: 'Tùy chọn bộ từ' })).toHaveFocus())

  await user.click(screen.getByRole('button', { name: 'Tùy chọn bộ từ' }))
  await user.click(await screen.findByRole('menuitem', { name: 'Xóa' }))
  await user.click(within(await screen.findByRole('alertdialog')).getByRole('button', { name: 'Hủy' }))
  await waitFor(() => expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument())
  await waitFor(() => expect(screen.getByRole('button', { name: 'Tùy chọn bộ từ' })).toHaveFocus())

  await user.click(screen.getByRole('button', { name: '+ Thêm từ' }))
  await user.click(await screen.findByRole('menuitem', { name: 'Thêm một từ' }))
  await user.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Đóng' }))
  await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
  await waitFor(() => expect(screen.getByRole('button', { name: '+ Thêm từ' })).toHaveFocus())
})
