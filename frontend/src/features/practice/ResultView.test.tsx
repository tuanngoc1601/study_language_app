import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { Providers } from '@/app/providers'
import { server } from '@/test/server'
import type { SessionState } from './api'
import { ResultView } from './ResultView'

const result = (position: number, firstGrade: string | undefined, extra = {}) => ({
  questionId: `q${position}`,
  position,
  direction: 'vi-en',
  prompt: ['quả táo'],
  answers: ['apple', 'an apple'],
  firstGrade,
  firstTyped: firstGrade ? 'aple' : undefined,
  ...extra,
})

function session(results: ReturnType<typeof result>[], score = 50): SessionState {
  return { id: 's1', status: 'finished', direction: 'vi-en', questionCount: results.length, score, results }
}

let body: unknown

function renderView(state: SessionState) {
  body = undefined
  server.use(
    http.get('*/api/v1/auth/csrf', () => HttpResponse.json({ token: 't' })),
    http.post('*/api/v1/practice-sessions', async ({ request }) => {
      body = await request.json()
      return HttpResponse.json({ id: 's2', status: 'active', questionCount: 1 })
    }),
  )
  const router = createMemoryRouter(
    [
      { path: '/', element: <p>Tổng quan</p> },
      { path: '/practice', element: <p>Trang thiết lập</p> },
      { path: '/practice/:sessionId', element: <p>Phiên mới đã tạo</p> },
      { path: '/result', element: <ResultView session={state} /> },
    ],
    { initialEntries: ['/result'] },
  )
  render(
    <Providers>
      <RouterProvider router={router} />
    </Providers>,
  )
}

it('hiện điểm và số câu theo kết quả lần đầu', () => {
  renderView(session([result(1, 'correct'), result(2, 'near'), result(3, 'wrong'), result(4, undefined)]))
  expect(screen.getByRole('heading', { level: 1, name: 'Kết quả' })).toBeInTheDocument()
  expect(screen.getByText('50 điểm')).toBeInTheDocument()
  expect(screen.getByText('1 đúng')).toBeInTheDocument()
  expect(screen.getByText('1 gần đúng')).toBeInTheDocument()
  expect(screen.getByText('1 sai')).toBeInTheDocument()
})

it('liệt kê câu cần xem lại kèm câu đã gõ', () => {
  renderView(session([result(1, 'correct', { prompt: ['con mèo'], answers: ['cat'] }), result(2, 'near')]))
  expect(screen.getByRole('heading', { name: 'Câu cần xem lại' })).toBeInTheDocument()
  expect(screen.getByText('quả táo → apple')).toBeInTheDocument()
  expect(screen.getByText('(bạn gõ: aple)')).toBeInTheDocument()
  expect(screen.getByText('Gần đúng')).toBeInTheDocument()
  expect(screen.queryByText(/con mèo/)).not.toBeInTheDocument()
})

it('luyện lại câu sai tạo phiên mới từ phiên nguồn', async () => {
  const user = userEvent.setup()
  renderView(session([result(1, 'wrong')], 0))
  await user.click(screen.getByRole('button', { name: 'Luyện lại câu sai' }))
  expect(await screen.findByText('Phiên mới đã tạo')).toBeInTheDocument()
  expect(body).toEqual({ sourceSessionId: 's1' })
})

it('ẩn "Luyện lại câu sai" khi không sai câu nào', () => {
  renderView(session([result(1, 'correct'), result(2, 'correct')], 100))
  expect(screen.queryByRole('button', { name: 'Luyện lại câu sai' })).not.toBeInTheDocument()
  expect(screen.getByText('Bạn không sai câu nào')).toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'Phiên mới' })).toHaveAttribute('href', '/practice')
  expect(screen.getByRole('link', { name: 'Về tổng quan' })).toHaveAttribute('href', '/')
})

it('phiên chưa trả lời câu nào', () => {
  renderView(session([result(1, undefined), result(2, undefined)], 0))
  expect(screen.getByText('Bạn chưa trả lời câu nào')).toBeInTheDocument()
  expect(screen.queryByText('Bạn không sai câu nào')).not.toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Luyện lại câu sai' })).not.toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'Phiên mới' })).toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'Về tổng quan' })).toBeInTheDocument()
})
