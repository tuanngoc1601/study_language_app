import type { Deck } from '@/features/decks/api'
import type { SessionSummary } from './api'
import { deckLabel, formatShortDate, formatTime, groupByDay } from './format'

const tz = 'Asia/Ho_Chi_Minh'
const now = new Date('2026-12-24T03:00:00Z')

const session = (id: string, startedAt: string, extra: Partial<SessionSummary> = {}): SessionSummary => ({
  id,
  direction: 'vi-en',
  scope: 'all',
  deckIds: [],
  questionCount: 10,
  answeredCount: 8,
  score: 82,
  startedAt,
  finishedAt: startedAt,
  ...extra,
})

const deck = (id: string, name: string): Deck => ({
  id,
  name,
  description: '',
  entryCount: 1,
  createdAt: '',
  updatedAt: '',
})

it('nhóm phiên theo ngày ở múi giờ người dùng', () => {
  const groups = groupByDay(
    [
      session('a', '2026-12-23T17:30:00Z'),
      session('b', '2026-12-23T16:30:00Z'),
      session('c', '2026-12-21T03:00:00Z'),
    ],
    now,
    tz,
  )
  expect(groups.map((g) => [g.key, g.label, g.items.map((s) => s.id)])).toEqual([
    ['2026-12-24', 'Hôm nay', ['a']],
    ['2026-12-23', 'Hôm qua', ['b']],
    ['2026-12-21', 'Thứ Hai, 21/12/2026', ['c']],
  ])
})

it('giữ thứ tự mới nhất trước trong và giữa các nhóm', () => {
  const groups = groupByDay(
    [
      session('a', '2026-12-24T02:00:00Z'),
      session('b', '2026-12-24T01:00:00Z'),
      session('c', '2026-12-22T01:00:00Z'),
    ],
    now,
    tz,
  )
  expect(groups.map((g) => g.items.map((s) => s.id))).toEqual([['a', 'b'], ['c']])
})

it('định dạng giờ và ngày ngắn', () => {
  expect(formatTime('2026-12-21T03:00:00Z', tz)).toBe('10:00')
  expect(formatShortDate('2026-12-21T03:00:00Z', tz)).toBe('21/12')
})

it('ghi nhãn bộ từ, bộ đã xóa và phiên luyện lại', () => {
  const decks = [deck('a', 'IELTS'), deck('b', 'Travel')]
  expect(deckLabel({ scope: 'all', deckIds: ['a', 'gone'] }, decks)).toBe('IELTS')
  expect(deckLabel({ scope: 'all', deckIds: ['a', 'b'] }, decks)).toBe('IELTS, Travel')
  expect(deckLabel({ scope: 'all', deckIds: ['gone'] }, decks)).toBe('Bộ từ đã xóa')
  expect(deckLabel({ scope: 'retry', deckIds: [] }, decks)).toBe('Luyện lại câu sai')
})
