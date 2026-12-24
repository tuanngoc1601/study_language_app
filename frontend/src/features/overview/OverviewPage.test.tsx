import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { createMemoryRouter, RouterProvider, useParams } from 'react-router'
import { Providers } from '@/app/providers'
import { server } from '@/test/server'
import { OverviewPage } from './OverviewPage'

const deck = (id: string, name: string) => ({
  id,
  name,
  description: '',
  entryCount: 3,
  createdAt: '2026-01-01T00:00:00Z',
  updatedAt: '2026-01-01T00:00:00Z',
})

const overview = {
  entryCount: 248,
  hardCount: 12,
  streakDays: 5,
  recentScores: [{ sessionId: 's1', score: 82, startedAt: '2026-12-22T03:00:00Z' }],
}

function Session() {
  const { sessionId } = useParams()
  return <p>Phiên {sessionId}</p>
}

let postBody: unknown

function renderPage({
  decks = [deck('d1', 'IELTS')],
  stats = overview,
  count = 64,
}: { decks?: ReturnType<typeof deck>[]; stats?: typeof overview; count?: number } = {}) {
  postBody = undefined
  server.use(
    http.get('*/api/v1/auth/csrf', () => HttpResponse.json({ token: 't', headerName: 'X-XSRF-TOKEN' })),
    http.get('*/api/v1/me', () =>
      HttpResponse.json({ id: 'u1', email: 'n@x.vn', displayName: 'Ngọc', hasPassword: true, providers: [] }),
    ),
    http.get('*/api/v1/decks', () => HttpResponse.json(decks)),
    http.get('*/api/v1/stats/overview', () => HttpResponse.json(stats)),
    http.get('*/api/v1/practice-sessions/candidates', () => HttpResponse.json({ count })),
    http.post('*/api/v1/practice-sessions', async ({ request }) => {
      postBody = await request.json()
      return HttpResponse.json({ id: 's2' })
    }),
  )
  const router = createMemoryRouter(
    [
      { path: '/', element: <OverviewPage /> },
      { path: '/practice/:sessionId', element: <Session /> },
      { path: '/practice', element: <p>Trang thiết lập</p> },
    ],
    { initialEntries: ['/'] },
  )
  render(
    <Providers>
      <RouterProvider router={router} />
    </Providers>,
  )
}

beforeEach(() => localStorage.clear())

it('chào người dùng và hiện số liệu', async () => {
  renderPage()
  expect(await screen.findByText('Chào Ngọc')).toBeInTheDocument()
  expect(await screen.findByText('248 từ đã lưu')).toBeInTheDocument()
  expect(screen.getByText('12 từ hay sai')).toBeInTheDocument()
  expect(screen.getByText('5 ngày liên tiếp')).toBeInTheDocument()
})

it('luyện nhanh theo thiết lập lần trước', async () => {
  localStorage.setItem(
    'recallo.practice.setup',
    JSON.stringify({ deckIds: ['d1', 'gone'], scope: 'hard', direction: 'en-vi', limit: 10 }),
  )
  renderPage()
  expect(await screen.findByText('Sẵn sàng ôn 10 từ?')).toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Bắt đầu luyện' }))
  expect(await screen.findByText('Phiên s2')).toBeInTheDocument()
  expect(postBody).toMatchObject({ deckIds: ['d1'], scope: 'hard', direction: 'en-vi', limit: 10 })
})

it('không đủ từ thì hỏi ít hơn', async () => {
  localStorage.setItem(
    'recallo.practice.setup',
    JSON.stringify({ deckIds: ['d1'], scope: 'all', direction: 'vi-en', limit: 20 }),
  )
  renderPage({ count: 3 })
  expect(await screen.findByText('Sẵn sàng ôn 3 từ?')).toBeInTheDocument()
})

it('mời chọn lại khi không còn từ phù hợp', async () => {
  renderPage({ count: 0 })
  expect(await screen.findByText('Chưa có từ phù hợp với lựa chọn lần trước')).toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'Chọn lại' })).toHaveAttribute('href', '/practice')
  expect(screen.queryByRole('button', { name: 'Bắt đầu luyện' })).not.toBeInTheDocument()
})

it('hiện trạng thái trống cho người dùng mới', async () => {
  renderPage({ stats: { ...overview, entryCount: 0, recentScores: [] } })
  expect(await screen.findByText('Bạn chưa có từ nào')).toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'Thêm từ đầu tiên' })).toHaveAttribute('href', '/decks/d1')
  expect(screen.queryByText(/Sẵn sàng ôn/)).not.toBeInTheDocument()
})

it('liệt kê bộ từ với link luyện', async () => {
  renderPage({ decks: [deck('d1', 'IELTS'), ...[2, 3, 4, 5, 6].map((n) => deck(`d${n}`, `Bộ ${n}`))] })
  expect(await screen.findByRole('link', { name: 'Luyện bộ IELTS' })).toHaveAttribute('href', '/practice?deck=d1')
  expect(screen.getByRole('link', { name: 'Xem tất cả bộ từ' })).toHaveAttribute('href', '/decks')
  expect(screen.queryByRole('link', { name: 'Luyện bộ Bộ 6' })).not.toBeInTheDocument()
})
