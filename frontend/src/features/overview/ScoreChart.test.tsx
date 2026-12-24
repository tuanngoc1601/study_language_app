import { render, screen, within } from '@testing-library/react'
import { ScoreChart } from './ScoreChart'

beforeEach(() => {
  const real = Intl.DateTimeFormat.prototype.resolvedOptions
  vi.spyOn(Intl.DateTimeFormat.prototype, 'resolvedOptions').mockImplementation(function (this: Intl.DateTimeFormat) {
    return { ...real.call(this), timeZone: 'Asia/Ho_Chi_Minh' }
  })
})

afterEach(() => vi.restoreAllMocks())

it('vẽ mỗi phiên một cột kèm chữ cho trình đọc màn hình', () => {
  render(
    <ScoreChart
      scores={[
        { sessionId: 's1', score: 82, startedAt: '2026-12-21T03:00:00Z' },
        { sessionId: 's2', score: 60, startedAt: '2026-12-22T03:00:00Z' },
      ]}
    />,
  )
  const list = screen.getByRole('list', { name: 'Điểm 7 phiên gần nhất' })
  expect(within(list).getAllByRole('listitem')).toHaveLength(2)
  expect(screen.getByText('21/12: 82 điểm')).toBeInTheDocument()
  expect(screen.getAllByRole('listitem').map((li) => li.textContent)).toEqual(['21/12: 82 điểm8221/12', '22/12: 60 điểm6022/12'])
  expect(screen.getAllByTestId('score-bar').map((b) => b.style.height)).toEqual(['82%', '60%'])
})

it('hiện lời nhắc khi chưa có phiên', () => {
  render(<ScoreChart scores={[]} />)
  expect(screen.getByText('Chưa có phiên nào. Luyện tập để xem điểm ở đây.')).toBeInTheDocument()
})
