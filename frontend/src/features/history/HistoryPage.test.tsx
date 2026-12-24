import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { createMemoryRouter, RouterProvider, useParams } from 'react-router'
import { Providers } from '@/app/providers'
import { server } from '@/test/server'
import { HistoryPage } from './HistoryPage'

const summary = (id: string, startedAt: string) => ({
  id,
  direction: 'vi-en',
  scope: 'all',
  deckIds: ['d1'],
  questionCount: 10,
  answeredCount: 8,
  score: 82,
  startedAt,
  finishedAt: startedAt,
})

const page = (items: unknown[], pageIndex = 0, totalPages = 1) => ({
  items,
  page: pageIndex,
  size: 20,
  totalItems: items.length,
  totalPages,
})

function RouteId() {
  const { sessionId } = useParams()
  return <p>Chi tiết phiên {sessionId}</p>
}

function renderPage(handler: Parameters<typeof http.get>[1], decksFail = false) {
  server.use(
    http.get('*/api/v1/decks', () =>
      decksFail
        ? HttpResponse.json({ code: 'INTERNAL' }, { status: 500 })
        : HttpResponse.json([
        { id: 'd1', name: 'IELTS', description: '', entryCount: 3, createdAt: '2026-01-01T00:00:00Z', updatedAt: '2026-01-01T00:00:00Z' },
      ]),
    ),
    http.get('*/api/v1/practice-sessions', handler),
  )
  const router = createMemoryRouter(
    [
      { path: '/history', element: <HistoryPage /> },
      { path: '/history/:sessionId', element: <RouteId /> },
      { path: '/practice', element: <p>Trang thiết lập</p> },
    ],
    { initialEntries: ['/history'] },
  )
  render(
    <Providers>
      <RouterProvider router={router} />
    </Providers>,
  )
}

beforeEach(() => {
  const real = Intl.DateTimeFormat.prototype.resolvedOptions
  vi.spyOn(Intl.DateTimeFormat.prototype, 'resolvedOptions').mockImplementation(function (this: Intl.DateTimeFormat) {
    return { ...real.call(this), timeZone: 'Asia/Ho_Chi_Minh' }
  })
  vi.useFakeTimers({ toFake: ['Date'], now: new Date('2026-12-24T03:00:00Z') })
})

afterEach(() => {
  vi.useRealTimers()
  vi.restoreAllMocks()
})

it('hiện phiên theo nhóm ngày kèm điểm và số câu', async () => {
  renderPage(() => HttpResponse.json(page([summary('s1', '2026-12-24T03:00:00Z')])))
  expect(await screen.findByRole('heading', { name: 'Hôm nay' })).toBeInTheDocument()
  expect(await screen.findByRole('link', { name: 'Phiên 10:00, Việt → Anh, IELTS, 8/10 câu, 82 điểm' })).toBeInTheDocument()
  expect(screen.getByText('8/10 câu')).toBeInTheDocument()
})

it('mở chi tiết khi bấm vào phiên', async () => {
  renderPage(() => HttpResponse.json(page([summary('s1', '2026-12-24T03:00:00Z')])))
  await userEvent.click(await screen.findByRole('link', { name: /82 điểm/ }))
  expect(await screen.findByText('Chi tiết phiên s1')).toBeInTheDocument()
})

it('tải thêm trang khi bấm Xem thêm', async () => {
  renderPage(({ request }) => {
    const index = Number(new URL(request.url).searchParams.get('page') ?? 0)
    return HttpResponse.json(
      index === 0
        ? page([summary('s1', '2026-12-24T03:00:00Z')], 0, 2)
        : page([summary('s2', '2026-12-21T03:00:00Z')], 1, 2),
    )
  })
  await userEvent.click(await screen.findByRole('button', { name: 'Xem thêm' }))
  expect(await screen.findByRole('heading', { name: 'Thứ Hai, 21/12/2026' })).toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Xem thêm' })).not.toBeInTheDocument()
})

it('không lặp phiên khi hai trang cùng chứa một phiên', async () => {
  renderPage(({ request }) => {
    const index = Number(new URL(request.url).searchParams.get('page') ?? 0)
    return HttpResponse.json(
      index === 0
        ? page([summary('s1', '2026-12-24T03:00:00Z'), summary('s2', '2026-12-21T03:00:00Z')], 0, 2)
        : page([summary('s2', '2026-12-21T03:00:00Z'), summary('s3', '2026-12-20T03:00:00Z')], 1, 2),
    )
  })
  await userEvent.click(await screen.findByRole('button', { name: 'Xem thêm' }))
  expect(await screen.findByRole('heading', { name: 'Chủ Nhật, 20/12/2026' })).toBeInTheDocument()
  expect(document.querySelectorAll('a[href="/history/s2"]')).toHaveLength(1)
})

it('hiện hàng ngay và bỏ tên bộ từ khi danh sách bộ lỗi', async () => {
  renderPage(() => HttpResponse.json(page([summary('s1', '2026-12-24T03:00:00Z')])), true)
  const link = await screen.findByRole('link', { name: /82 điểm/ })
  expect(link).toHaveAccessibleName('Phiên 10:00, Việt → Anh, 8/10 câu, 82 điểm')
  expect(screen.queryByText(/Bộ từ đã xóa/)).not.toBeInTheDocument()
  expect(screen.queryByText('IELTS')).not.toBeInTheDocument()
})

it('hiện trạng thái trống', async () => {
  renderPage(() => HttpResponse.json(page([])))
  expect(await screen.findByText('Chưa có phiên luyện tập nào')).toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'Bắt đầu luyện tập' })).toHaveAttribute('href', '/practice')
})
