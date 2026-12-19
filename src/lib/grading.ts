import type { Grade, Lang } from './types'

/** NFC, chữ thường, nháy thẳng, bỏ dấu câu (giữ nháy trong từ), gộp khoảng trắng. */
export function normalize(text: string): string {
  return text
    .normalize('NFC')
    .toLowerCase()
    .replace(/[‘’‛ʼ′`´]/g, "'")
    .replace(/\.{2,}/g, ' ')
    .replace(/\./g, '') // a.m. = am
    .replace(/(?<![\p{L}\p{N}])'|'(?![\p{L}\p{N}])/gu, ' ')
    .replace(/(?!')\p{P}/gu, ' ')
    .replace(/\s+/g, ' ')
    .trim()
}

/** Bỏ dấu tiếng Việt, gồm cả đ → d. */
export function stripDiacritics(text: string): string {
  return text
    .normalize('NFD')
    .replace(/\p{M}/gu, '')
    .replace(/đ/g, 'd')
    .replace(/Đ/g, 'D')
}

// 's chỉ là viết tắt sau những từ này; sau danh từ nó thường là sở hữu cách.
const S_CONTRACTION =
  /\b(he|she|it|that|this|there|here|who|what|where|when|why|how|everyone|everybody|everything|someone|somebody|something|nobody|nothing)'s\b/
const D_CONTRACTION = /\b([a-z]+)'d\b/
const MAX_FORMS = 64

/**
 * Các cách đọc tương đương của một chuỗi tiếng Anh đã chuẩn hóa. Dạng gốc luôn
 * đứng đầu. "he's" có thể là "he is" hoặc "he has" nên cần nhiều dạng.
 */
export function englishForms(normalized: string): string[] {
  const base = normalized
    .replace(/\bcan't\b|\bcannot\b/g, 'can not')
    .replace(/\bwon't\b/g, 'will not')
    .replace(/\bshan't\b/g, 'shall not')
    .replace(/\bain't\b/g, 'ain’t') // quá mơ hồ để khai triển
    .replace(/n't\b/g, ' not')
    .replace(/ain’t/g, "ain't")
    .replace(/\bi'm\b/g, 'i am')
    .replace(/\blet's\b/g, 'let us')
    .replace(/'re\b/g, ' are')
    .replace(/'ve\b/g, ' have')
    .replace(/'ll\b/g, ' will')

  const forms = new Set([normalized])
  const pending = [base]
  while (pending.length > 0 && forms.size < MAX_FORMS) {
    const form = pending.pop()!
    if (S_CONTRACTION.test(form)) {
      pending.push(form.replace(S_CONTRACTION, '$1 has'), form.replace(S_CONTRACTION, '$1 is'))
    } else if (D_CONTRACTION.test(form)) {
      pending.push(form.replace(D_CONTRACTION, '$1 had'), form.replace(D_CONTRACTION, '$1 would'))
    } else {
      forms.add(form)
    }
  }
  return [...forms]
}

function distanceTable(a: string[], b: string[]): number[][] {
  const table = Array.from({ length: a.length + 1 }, (_, i) =>
    Array.from({ length: b.length + 1 }, (_, j) => (i === 0 ? j : j === 0 ? i : 0)),
  )
  for (let i = 1; i <= a.length; i++) {
    for (let j = 1; j <= b.length; j++) {
      table[i][j] = Math.min(
        table[i - 1][j] + 1,
        table[i][j - 1] + 1,
        table[i - 1][j - 1] + (a[i - 1] === b[j - 1] ? 0 : 1),
      )
    }
  }
  return table
}

export function levenshtein(a: string, b: string): number {
  const x = [...a]
  const y = [...b]
  return distanceTable(x, y)[x.length][y.length]
}

/** Số lỗi chính tả tối đa được coi là gần đúng, theo độ dài đáp án. */
export function typoLimit(answerLength: number): number {
  if (answerLength < 5) return 0
  return answerLength <= 10 ? 1 : 2
}

export interface DiffPart {
  text: string
  changed: boolean
}

export interface Diff {
  typed: DiffPart[]
  answer: DiffPart[]
}

/** Đánh dấu ký tự khác nhau giữa câu đã gõ và đáp án. */
export function diffChars(typed: string, answer: string): Diff {
  const a = [...typed]
  const b = [...answer]
  const table = distanceTable(a, b)
  const left: DiffPart[] = []
  const right: DiffPart[] = []
  const prepend = (parts: DiffPart[], char: string, changed: boolean) => {
    if (parts[0]?.changed === changed) parts[0].text = char + parts[0].text
    else parts.unshift({ text: char, changed })
  }
  let i = a.length
  let j = b.length
  while (i > 0 || j > 0) {
    const same = i > 0 && j > 0 && a[i - 1] === b[j - 1]
    if (i > 0 && j > 0 && table[i][j] === table[i - 1][j - 1] + (same ? 0 : 1)) {
      prepend(left, a[--i], !same)
      prepend(right, b[--j], !same)
    } else if (i > 0 && table[i][j] === table[i - 1][j] + 1) {
      prepend(left, a[--i], true)
    } else {
      prepend(right, b[--j], true)
    }
  }
  return { typed: left, answer: right }
}

export interface GradeResult {
  grade: Grade
  /** Chỉ có khi gần đúng: chỗ khác so với đáp án gần nhất. */
  diff?: Diff
}

export function gradeAnswer(typed: string, answers: string[], lang: Lang): GradeResult {
  const input = normalize(typed)
  if (!input) return { grade: 'wrong' }

  const formsOf = (text: string) => (lang === 'en' ? englishForms(text) : [text])
  const inputForms = formsOf(input)
  let nearest: { distance: number; input: string; answer: string } | undefined

  for (const raw of answers) {
    const answer = normalize(raw)
    if (!answer) continue
    for (const answerForm of formsOf(answer)) {
      for (const inputForm of inputForms) {
        if (inputForm === answerForm) return { grade: 'correct' }
        const distance = levenshtein(inputForm, answerForm)
        const isNear =
          lang === 'vi'
            ? stripDiacritics(inputForm) === stripDiacritics(answerForm)
            : distance <= typoLimit([...answerForm].length)
        if (isNear && (!nearest || distance < nearest.distance)) {
          nearest = { distance, input: inputForm, answer: answerForm }
        }
      }
    }
  }

  return nearest
    ? { grade: 'near', diff: diffChars(nearest.input, nearest.answer) }
    : { grade: 'wrong' }
}

const POINTS: Record<Grade, number> = { correct: 1, near: 0.5, wrong: 0 }

/** Điểm phiên trên thang 100. */
export function sessionScore(grades: Grade[]): number {
  if (grades.length === 0) return 0
  const sum = grades.reduce((total, grade) => total + POINTS[grade], 0)
  return Math.round((sum / grades.length) * 100)
}
