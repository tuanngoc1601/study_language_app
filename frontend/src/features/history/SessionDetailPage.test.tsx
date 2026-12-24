import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { Providers } from '@/app/providers'
import { server } from '@/test/server'
import { SessionDetailPage } from './SessionDetailPage'

const nearResult = {
  questionId: 'q1',
  position: 0,
  direction: 'vi-en',
  prompt: ['quả táo'],
  answers: ['apple', 'an apple'],
  firstGrade: 'near',
  firstTyped: 'aple',
}
const correctResult = {
  questionId: 'q2',
  position: 1,
  direction: 'vi-en',
  prompt: ['con mèo'],
  answers: ['cat'],
  firstGrade: 'correct',
  firstTyped: 'cat',
}

const session = (over: Record<string, unknown> = {}) => ({
  id: 's1',
  status: 'finished',
  direction: 'vi-en',
  scope: 'all',
  deckIds: ['d1'],
  score: 82,
  answeredCount: 2,
  doneCount: 2,
  startedAt: '2026-12-21T03:00:00Z',
  finishedAt: '2026-12-21T03:10:00Z',
  results: [nearResult, correctResult],
  ...over,
})

function renderPage(handler: Parameters<typeof http.get>[1]) {
  server.use(
    http.get('*/api/v1/decks', () =>
      HttpResponse.json([
        { id: 'd1', name: 'IELTS', description: '', entryCount: 3, createdAt: '2026-01-01T00:00:00Z', updatedAt: '2026-01-01T00:00:00Z' },
      ]),
    ),
    http.get('*/api/v1/practice-sessions/s1', handler),
  )
  const router = createMemoryRouter(
    [
      { path: '/history/:sessionId', element: <SessionDetailPage /> },
      { path: '/history', element: <p>Trang lịch sử</p> },
      { path: '/practice/:id', element: <p>Trang luyện s2</p> },
    ],
    { initialEntries: ['/history/s1'] },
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

it('hiện điểm, thời gian và từng câu của phiên', async () => {
  renderPage(() => HttpResponse.json(session()))
  expect(await screen.findByText('82 điểm')).toBeInTheDocument()
  expect(screen.getByText(/Thứ Hai, 21\/12\/2026/)).toBeInTheDocument()
  expect(screen.getByText(/10:00/)).toBeInTheDocument()
  expect(await screen.findByText(/IELTS/)).toBeInTheDocument()
  expect(screen.getByText('quả táo → apple; an apple')).toBeInTheDocument()
  expect(screen.getByText('Gần đúng', { selector: 'span' })).toBeInTheDocument()
  expect(screen.getByText('Bạn gõ: aple')).toBeInTheDocument()
  expect(screen.getByText(/1 đúng/)).toBeInTheDocument()
  expect(screen.getByText(/1 gần đúng/)).toBeInTheDocument()
  expect(screen.getByText(/0 sai/)).toBeInTheDocument()
})

it('ghi chú câu chưa trả lời', async () => {
  renderPage(() =>
    HttpResponse.json(session({ results: [{ ...correctResult, firstGrade: undefined, firstTyped: undefined }] })),
  )
  expect(await screen.findByText('Chưa trả lời')).toBeInTheDocument()
})

it('luyện lại câu sai từ chi tiết', async () => {
  let body: unknown
  server.use(
    http.get('*/api/v1/auth/csrf', () => HttpResponse.json({ token: 't' })),
    http.post('*/api/v1/practice-sessions', async ({ request }) => {
      body = await request.json()
      return HttpResponse.json(session({ id: 's2', status: 'in_progress', results: undefined }), { status: 201 })
    }),
  )
  renderPage(() => HttpResponse.json(session()))
  await userEvent.click(await screen.findByRole('button', { name: 'Luyện lại câu sai' }))
  expect(await screen.findByText('Trang luyện s2')).toBeInTheDocument()
  expect(body).toEqual({ sourceSessionId: 's1' })
})

it('ẩn nút luyện lại khi không có câu sai', async () => {
  renderPage(() => HttpResponse.json(session({ results: [correctResult] })))
  await screen.findByText('con mèo → cat')
  expect(screen.queryByRole('button', { name: 'Luyện lại câu sai' })).not.toBeInTheDocument()
})

it('hiện thông báo khi không tìm thấy phiên', async () => {
  renderPage(() =>
    HttpResponse.json(
      { code: 'SESSION_NOT_FOUND', title: 'Not found', status: 404, detail: 'Không tìm thấy' },
      { status: 404, headers: { 'Content-Type': 'application/problem+json' } },
    ),
  )
  expect(await screen.findByText('Không tìm thấy phiên luyện tập')).toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'Về lịch sử' })).toHaveAttribute('href', '/history')
})

it('mời tiếp tục khi phiên chưa kết thúc', async () => {
  renderPage(() => HttpResponse.json(session({ status: 'in_progress', results: undefined, finishedAt: undefined })))
  expect(await screen.findByText('Phiên này chưa kết thúc')).toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'Tiếp tục luyện' })).toHaveAttribute('href', '/practice/s1')
})
