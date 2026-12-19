import { describe, expect, it } from 'vitest'
import {
  acceptTyped,
  buildQuestions,
  inScope,
  nextQuestion,
  shuffle,
  startSession,
  submitAnswer,
  toRecord,
  type Session,
} from './session'
import type { Entry } from './types'

const entry = (id: number, en: string, vi: string, extra: Partial<Entry> = {}): Entry => ({
  id, en: [en], vi: [vi], note: '', createdAt: 0, correct: 0, wrong: 0, ...extra,
})
const begin = (...entries: Entry[]) =>
  startSession(entries.map((item) => ({ entry: item, direction: 'vi-en' })), 'vi-en', 1)
const answer = (session: Session, typed: string) => nextQuestion(submitAnswer(session, typed))

describe('phiên luyện tập', () => {
  const apple = entry(1, 'apple', 'quả táo')
  const cat = entry(2, 'cat', 'con mèo')

  it('hỏi lại câu sai ở cuối cho đến khi đúng, chỉ tính lần đầu', () => {
    let session = begin(apple, cat)
    session = answer(session, 'sai')
    expect(session.queue).toEqual([1, 0])
    session = answer(session, 'cat')
    session = answer(session, 'vẫn sai')
    expect(session.queue).toEqual([0])
    session = answer(session, 'aple') // gần đúng khi hỏi lại: chưa đủ
    expect(session.queue).toEqual([0])
    session = answer(session, 'apple')
    expect(session.queue).toEqual([])
    expect(toRecord(session)).toEqual({ at: 1, direction: 'vi-en', total: 2, score: 50 })
  })
  it('gần đúng lần đầu không bị hỏi lại', () => {
    const session = answer(begin(apple), 'aple')
    expect(session.queue).toEqual([])
    expect(toRecord(session).score).toBe(50)
  })
  it('"Tính là đúng" đổi điểm và thêm đáp án', () => {
    const session = acceptTyped(submitAnswer(begin(apple), 'red; fruit'))
    expect(session.questions[0].entry.en).toEqual(['apple', 'red, fruit'])
    expect(nextQuestion(session).queue).toEqual([])
    expect(toRecord(session).score).toBe(100)
  })
  it('"Tính là đúng" ở lượt hỏi lại không đổi điểm lần đầu', () => {
    const retry = submitAnswer(answer(begin(apple), 'x'), 'fruit')
    const session = nextQuestion(acceptTyped(retry))
    expect(session.queue).toEqual([])
    expect(toRecord(session).score).toBe(0)
  })
  it('kết thúc sớm chỉ tính câu đã trả lời', () => {
    expect(toRecord(answer(begin(apple, cat), 'apple'))).toMatchObject({ total: 1, score: 100 })
  })
})

it('xáo trộn giữ đủ phần tử và không sửa mảng gốc', () => {
  const items = [1, 2, 3, 4]
  expect(shuffle(items, () => 0)).toEqual([2, 3, 4, 1])
  expect(shuffle(items).sort()).toEqual(items)
  expect(items).toEqual([1, 2, 3, 4])
})

it('giới hạn số câu', () => {
  const entries = Array.from({ length: 12 }, (_, i) => entry(i, `${i}`, `${i}`))
  expect(buildQuestions(entries, 'mix', 10)).toHaveLength(10)
  expect(buildQuestions(entries, 'en-vi', Infinity)).toHaveLength(12)
})

it('phạm vi luyện tập', () => {
  const now = new Date(2026, 0, 10, 9).getTime()
  const at = (day: number, hour: number) =>
    entry(1, 'a', 'b', { createdAt: new Date(2026, 0, day, hour).getTime() })
  expect(inScope(at(10, 0), 'today', now)).toBe(true)
  expect(inScope(at(9, 23), 'today', now)).toBe(false)
  expect(inScope(at(4, 0), 'week', now)).toBe(true)
  expect(inScope(at(3, 23), 'week', now)).toBe(false)
  const hard = (correct: number, wrong: number) =>
    inScope(entry(1, 'a', 'b', { correct, wrong }), 'hard', now)
  expect([hard(0, 0), hard(1, 1), hard(2, 1), hard(0, 1)]).toEqual([false, true, false, true])
})
