import { normalize, stripDiacritics } from './grading'
import type { Entry } from './types'

/** Tách "big; large" thành danh sách đáp án. */
export function splitAnswers(text: string): string[] {
  return text
    .normalize('NFC')
    .split(';')
    .map((part) => part.replace(/\s+/g, ' ').trim())
    .filter(Boolean)
}

/** Phải có ít nhất một đáp án chấm được (không chỉ toàn dấu câu). */
export function hasAnswer(answers: string[]): boolean {
  return answers.some((answer) => normalize(answer) !== '')
}

/** Các mục đã có chung ít nhất một đáp án tiếng Anh. */
export function findDuplicates<T extends { en: string[] }>(en: string[], existing: T[]): T[] {
  const keys = new Set(en.map(normalize).filter(Boolean))
  return existing.filter((entry) => entry.en.some((answer) => keys.has(normalize(answer))))
}

export function searchEntries(entries: Entry[], query: string): Entry[] {
  const fold = (text: string) => stripDiacritics(text.toLowerCase())
  const needle = fold(query.trim())
  if (!needle) return entries
  return entries.filter((entry) =>
    [...entry.en, ...entry.vi, entry.note].some((text) => fold(text).includes(needle)),
  )
}

export interface BulkRow {
  line: number
  raw: string
  en: string[]
  vi: string[]
  error?: string
}

/** Tách văn bản dán vào, mỗi dòng "tiếng Anh = tiếng Việt". Chỉ bỏ qua dòng trống. */
export function parseBulk(text: string): BulkRow[] {
  return text.split(/\r\n|\r|\n/).flatMap((raw, index) => {
    if (!raw.trim()) return []
    const parts = raw.split('=')
    const en = splitAnswers(parts[0])
    const vi = splitAnswers(parts[1] ?? '')
    let error: string | undefined
    if (parts.length < 2) error = 'Thiếu dấu "="'
    else if (parts.length > 2) error = 'Có nhiều hơn một dấu "="'
    else if (!hasAnswer(en)) error = 'Thiếu phần tiếng Anh'
    else if (!hasAnswer(vi)) error = 'Thiếu phần tiếng Việt'
    return [{ line: index + 1, raw: raw.trim(), en, vi, error }]
  })
}
