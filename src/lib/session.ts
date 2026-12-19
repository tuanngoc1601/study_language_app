import { startOfDay } from './date'
import { gradeAnswer, sessionScore, type GradeResult } from './grading'
import type { Direction, DirectionChoice, Entry, Grade, Lang, SessionRecord } from './types'

export type Scope = 'today' | 'week' | 'all' | 'hard'

export function inScope(entry: Entry, scope: Scope, now: number): boolean {
  switch (scope) {
    case 'today':
      return entry.createdAt >= startOfDay(now)
    case 'week':
      return entry.createdAt >= startOfDay(now, 6)
    case 'hard':
      return entry.wrong >= 1 && entry.wrong >= entry.correct
    case 'all':
      return true
  }
}

/** Fisher-Yates, không sửa mảng gốc. */
export function shuffle<T>(items: readonly T[], random: () => number = Math.random): T[] {
  const result = [...items]
  for (let i = result.length - 1; i > 0; i--) {
    const j = Math.floor(random() * (i + 1))
    ;[result[i], result[j]] = [result[j], result[i]]
  }
  return result
}

export interface Question {
  entry: Entry
  direction: Direction
}

export const promptOf = ({ entry, direction }: Question) =>
  direction === 'vi-en' ? entry.vi : entry.en
export const answerLang = ({ direction }: Question): Lang => (direction === 'vi-en' ? 'en' : 'vi')
export const answersOf = (question: Question) => question.entry[answerLang(question)]

export interface Attempt {
  typed: string
  grade: Grade
}

export interface Feedback extends Attempt {
  isFirst: boolean
  diff: GradeResult['diff']
}

export interface Session {
  at: number
  direction: DirectionChoice
  questions: Question[]
  /** Lần trả lời đầu tiên của từng câu, theo vị trí trong `questions`. */
  first: (Attempt | undefined)[]
  /** Vị trí các câu còn phải hỏi; phần tử đầu là câu hiện tại. */
  queue: number[]
  feedback: Feedback | null
}

export function startSession(
  questions: Question[],
  direction: DirectionChoice,
  now: number,
): Session {
  return {
    at: now,
    direction,
    questions,
    first: questions.map(() => undefined),
    queue: questions.map((_, index) => index),
    feedback: null,
  }
}

export function buildQuestions(
  entries: Entry[],
  direction: DirectionChoice,
  limit: number,
  random: () => number = Math.random,
): Question[] {
  return shuffle(entries, random)
    .slice(0, limit)
    .map((entry) => ({
      entry,
      direction: direction === 'mix' ? (random() < 0.5 ? 'vi-en' : 'en-vi') : direction,
    }))
}

export function submitAnswer(session: Session, typed: string): Session {
  if (session.feedback || session.queue.length === 0) return session
  const index = session.queue[0]
  const question = session.questions[index]
  const { grade, diff } = gradeAnswer(typed, answersOf(question), answerLang(question))
  const isFirst = session.first[index] === undefined
  return {
    ...session,
    first: isFirst ? session.first.with(index, { typed, grade }) : session.first,
    feedback: { typed, grade, diff, isFirst },
  }
}

/** Dấu ";" dùng để ngăn cách đáp án nên được đổi thành "," khi lưu câu đã gõ. */
export const typedAsAnswer = (typed: string) =>
  typed.normalize('NFC').replace(/;/g, ',').replace(/\s+/g, ' ').trim()

/** "Tính là đúng": đổi kết quả và thêm câu đã gõ vào đáp án. */
export function acceptTyped(session: Session): Session {
  const { feedback } = session
  if (!feedback || feedback.grade === 'correct') return session
  const index = session.queue[0]
  const question = session.questions[index]
  const lang = answerLang(question)
  const entry = {
    ...question.entry,
    [lang]: [...question.entry[lang], typedAsAnswer(feedback.typed)],
  }
  return {
    ...session,
    questions: session.questions.with(index, { ...question, entry }),
    first: feedback.isFirst
      ? session.first.with(index, { typed: feedback.typed, grade: 'correct' })
      : session.first,
    feedback: { ...feedback, grade: 'correct', diff: undefined },
  }
}

/** Sang câu sau. Câu sai (và câu hỏi lại vẫn chưa đúng hẳn) được đưa về cuối hàng. */
export function nextQuestion(session: Session): Session {
  const { feedback } = session
  if (!feedback) return session
  const [index, ...rest] = session.queue
  const askAgain = feedback.isFirst ? feedback.grade === 'wrong' : feedback.grade !== 'correct'
  return { ...session, queue: askAgain ? [...rest, index] : rest, feedback: null }
}

export function firstGrades(session: Session): Grade[] {
  return session.first.flatMap((attempt) => (attempt ? [attempt.grade] : []))
}

/** Bản ghi lịch sử, chỉ tính những câu đã trả lời. */
export function toRecord(session: Session): SessionRecord {
  const grades = firstGrades(session)
  return {
    at: session.at,
    direction: session.direction,
    total: grades.length,
    score: sessionScore(grades),
  }
}
