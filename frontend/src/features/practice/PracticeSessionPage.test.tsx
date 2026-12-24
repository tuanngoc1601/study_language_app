import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { Providers } from '@/app/providers'
import { server } from '@/test/server'
import type { SessionState } from './api'
import { PracticeSessionPage } from './PracticeSessionPage'

let state: SessionState
let calls: { answer: unknown[]; accept: number; next: number; finish: number }
let answerGate: Promise<void> | null

const q1 = { id: 'q1', position: 1, direction: 'vi-en', prompt: ['quả táo', 'trái táo'] }
const q2 = { id: 'q2', position: 2, direction: 'vi-en', prompt: ['con mèo'] }

const nearFeedback = {
  questionId: 'q1',
  grade: 'near',
  typed: 'aple',
  answers: ['apple', 'an apple'],
  firstAttempt: true,
  diff: {
    typed: [{ text: 'a', changed: false }, { text: 'ple', changed: false }],
    answer: [
      { text: 'ap', changed: false },
      { text: 'p', changed: true },
      { text: 'le', changed: false },
    ],
  },
}

function renderPage() {
  const router = createMemoryRouter(
    [
      { path: '/practice', element: <p>Trang thiết lập</p> },
      { path: '/practice/:sessionId', element: <PracticeSessionPage /> },
    ],
    { initialEntries: ['/practice/s1'] },
  )
  render(
    <Providers>
      <RouterProvider router={router} />
    </Providers>,
  )
}

beforeEach(() => {
  answerGate = null
  calls = { answer: [], accept: 0, next: 0, finish: 0 }
  state = {
    id: 's1',
    status: 'active',
    direction: 'vi-en',
    questionCount: 2,
    doneCount: 0,
    answeredCount: 0,
    current: q1,
  }
  server.use(
    http.get('*/api/v1/auth/csrf', () => HttpResponse.json({ token: 't' })),
    http.get('*/api/v1/practice-sessions/s1', () => HttpResponse.json(state)),
    http.post('*/api/v1/practice-sessions/s1/questions/q1/answers', async ({ request }) => {
      calls.answer.push(await request.json())
      if (answerGate) await answerGate
      state = { ...state, feedback: nearFeedback }
      return HttpResponse.json(state)
    }),
    http.post('*/api/v1/practice-sessions/s1/questions/q1/accept', () => {
      calls.accept++
      state = { ...state, feedback: { ...nearFeedback, grade: 'correct', diff: undefined } }
      return HttpResponse.json(state)
    }),
    http.post('*/api/v1/practice-sessions/s1/next', () => {
      calls.next++
      state = { ...state, doneCount: 1, current: q2, feedback: undefined }
      return HttpResponse.json(state)
    }),
    http.post('*/api/v1/practice-sessions/s1/finish', () => {
      calls.finish++
      state = { ...state, status: 'finished', current: undefined, feedback: undefined }
      return HttpResponse.json(state)
    }),
  )
})

it('hiện câu hỏi, tiến độ và không có thanh điều hướng', async () => {
  renderPage()
  expect(await screen.findByText('quả táo; trái táo')).toBeInTheDocument()
  expect(screen.getByText('Việt → Anh')).toBeInTheDocument()
  expect(screen.getByText('0 / 2')).toBeInTheDocument()
  expect(screen.getByRole('progressbar')).toBeInTheDocument()
  expect(screen.queryByRole('navigation')).not.toBeInTheDocument()
})

it('gửi câu trả lời bằng Enter và hiện phản hồi gần đúng', async () => {
  const user = userEvent.setup()
  renderPage()
  const input = await screen.findByLabelText('Câu trả lời')
  await user.type(input, 'aple{Enter}')
  expect(await screen.findByText('Gần đúng')).toBeInTheDocument()
  expect(calls.answer).toEqual([{ typed: 'aple' }])
  expect(screen.getByText('Bạn gõ: aple')).toBeInTheDocument()
  expect(screen.getByText('p').tagName).toBe('MARK')
  expect(screen.getByText(/Đáp án khác/)).toHaveTextContent('Đáp án khác: an apple')
  expect(screen.getByRole('button', { name: 'Tính là đúng' })).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Câu tiếp' })).toHaveFocus()
  expect(input).toBeDisabled()
})

it('Enter lần nữa sang câu tiếp', async () => {
  const user = userEvent.setup()
  renderPage()
  await user.type(await screen.findByLabelText('Câu trả lời'), 'aple{Enter}')
  await screen.findByText('Gần đúng')
  await user.keyboard('{Enter}')
  expect(await screen.findByText('con mèo')).toBeInTheDocument()
  expect(calls.next).toBe(1)
  const input = screen.getByLabelText('Câu trả lời')
  expect(input).toHaveValue('')
  await waitFor(() => expect(input).toHaveFocus())
})

it('không gửi lần hai khi request đang chờ', async () => {
  const user = userEvent.setup()
  let release!: () => void
  answerGate = new Promise<void>((resolve) => {
    release = resolve
  })
  renderPage()
  await user.type(await screen.findByLabelText('Câu trả lời'), 'x{Enter}{Enter}')
  await waitFor(() => expect(calls.answer).toHaveLength(1))
  expect(screen.getByRole('button', { name: 'Kiểm tra' })).toBeDisabled()
  release()
  await screen.findByText('Gần đúng')
  expect(calls.answer).toHaveLength(1)
})

it('dựng lại phản hồi sau khi tải lại trang', async () => {
  state = { ...state, feedback: { ...nearFeedback, grade: 'wrong', diff: undefined, typed: 'zzz' } }
  renderPage()
  expect(await screen.findByText('Sai')).toBeInTheDocument()
  expect(screen.getByText('Bạn gõ: zzz')).toBeInTheDocument()
  expect(screen.getByText('Đáp án: apple')).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Câu tiếp' })).toBeInTheDocument()
})

it('"Tính là đúng" đổi phản hồi thành đúng', async () => {
  const user = userEvent.setup()
  state = { ...state, feedback: nearFeedback }
  renderPage()
  await user.click(await screen.findByRole('button', { name: 'Tính là đúng' }))
  expect(await screen.findByText('Đúng')).toBeInTheDocument()
  expect(calls.accept).toBe(1)
  expect(screen.queryByRole('button', { name: 'Tính là đúng' })).not.toBeInTheDocument()
})

it('dừng phiên sau khi xác nhận', async () => {
  const user = userEvent.setup()
  renderPage()
  await user.click(await screen.findByRole('button', { name: 'Dừng' }))
  const dialog = await screen.findByRole('alertdialog', { name: 'Dừng phiên luyện tập?' })
  expect(within(dialog).getByText('Điểm được tính trên các câu bạn đã trả lời.')).toBeInTheDocument()
  await user.click(within(dialog).getByRole('button', { name: 'Dừng' }))
  await waitFor(() => expect(calls.finish).toBe(1))
  expect(await screen.findByRole('heading', { name: 'Kết quả' })).toBeInTheDocument()
})

it('báo không tìm thấy phiên', async () => {
  server.use(
    http.get('*/api/v1/practice-sessions/s1', () =>
      HttpResponse.json(
        { code: 'SESSION_NOT_FOUND', detail: 'Không tìm thấy phiên luyện tập' },
        { status: 404, headers: { 'Content-Type': 'application/problem+json' } },
      ),
    ),
  )
  renderPage()
  expect(await screen.findByText('Không tìm thấy phiên luyện tập')).toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'Về trang luyện tập' })).toHaveAttribute('href', '/practice')
})

it('gửi câu trả lời rỗng và hiện Sai', async () => {
  const user = userEvent.setup()
  server.use(
    http.post('*/api/v1/practice-sessions/s1/questions/q1/answers', async ({ request }) => {
      calls.answer.push(await request.json())
      state = { ...state, feedback: { ...nearFeedback, grade: 'wrong', typed: '', diff: undefined } }
      return HttpResponse.json(state)
    }),
  )
  renderPage()
  await screen.findByLabelText('Câu trả lời')
  await user.click(screen.getByRole('button', { name: 'Kiểm tra' }))
  expect(await screen.findByText('Sai')).toBeInTheDocument()
  expect(calls.answer).toEqual([{ typed: '' }])
})

it('giới hạn 200 ký tự và cỡ chữ 16px trên mọi màn hình', async () => {
  renderPage()
  const input = await screen.findByLabelText('Câu trả lời')
  expect(input).toHaveAttribute('maxlength', '200')
  expect(input).toHaveClass('text-base', 'md:text-base')
})

it('xóa ô nhập và focus lại khi câu tiếp là cùng câu hỏi', async () => {
  const user = userEvent.setup()
  server.use(
    http.post('*/api/v1/practice-sessions/s1/next', () => {
      calls.next++
      state = { ...state, current: q1, feedback: undefined }
      return HttpResponse.json(state)
    }),
  )
  renderPage()
  await user.type(await screen.findByLabelText('Câu trả lời'), 'aple{Enter}')
  await screen.findByText('Gần đúng')
  await user.keyboard('{Enter}')
  await waitFor(() => expect(screen.queryByText('Gần đúng')).not.toBeInTheDocument())
  const input = screen.getByLabelText('Câu trả lời')
  expect(input).toHaveValue('')
  expect(input).toBeEnabled()
  await waitFor(() => expect(input).toHaveFocus())
})

it('focus quay lại "Câu tiếp" sau "Tính là đúng"', async () => {
  const user = userEvent.setup()
  state = { ...state, feedback: nearFeedback }
  renderPage()
  await user.click(await screen.findByRole('button', { name: 'Tính là đúng' }))
  await screen.findByText('Đúng')
  await waitFor(() => expect(screen.getByRole('button', { name: 'Câu tiếp' })).toHaveFocus())
})

it('đáp án khác không lặp lại đáp án đang hiện trong diff', async () => {
  state = {
    ...state,
    feedback: { ...nearFeedback, answers: ['an apple', 'apple', 'fruit'], diff: { ...nearFeedback.diff, answerIndex: 1 } },
  }
  renderPage()
  expect(await screen.findByText(/Đáp án khác/)).toHaveTextContent('Đáp án khác: an apple, fruit')
})

it('đáp án khác lọc theo chỉ số, không so chữ đã chuẩn hóa', async () => {
  state = {
    ...state,
    feedback: { ...nearFeedback, answers: ['Apple', 'fruit'], diff: { ...nearFeedback.diff, answerIndex: 0 } },
  }
  renderPage()
  expect(await screen.findByText(/Đáp án khác/)).toHaveTextContent(/^Đáp án khác: fruit$/)
})

it('vùng thông báo có sẵn từ đầu và đọc kết quả khi có phản hồi', async () => {
  const user = userEvent.setup()
  renderPage()
  const status = await screen.findByRole('status')
  expect(status).toHaveTextContent('')
  state = { ...state, feedback: nearFeedback }
  await user.type(screen.getByLabelText('Câu trả lời'), 'aple')
  await user.click(screen.getByRole('button', { name: 'Kiểm tra' }))
  await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent('Gần đúng'))
  expect(screen.getByRole('status')).toHaveTextContent('Đáp án: apple')
})
