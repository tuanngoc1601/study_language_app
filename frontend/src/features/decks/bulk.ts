import { hasAnswer, splitAnswers } from '@/lib/text'
import { answerLimitError } from './answers'

export const MAX_BULK_ROWS = 500

export interface BulkRow {
  line: number
  raw: string
  en: string[]
  vi: string[]
  error?: string
}

/** Tách văn bản dán vào, mỗi dòng "tiếng Anh = tiếng Việt". Chỉ bỏ qua dòng trống. */
export function parseBulk(text: string): BulkRow[] {
  return text.split(/\r\n|\r|\n/).flatMap((line, index) => {
    const raw = line.normalize('NFC').trim()
    if (!raw) return []
    const parts = raw.split('=')
    const en = splitAnswers(parts[0])
    const vi = splitAnswers(parts[1] ?? '')
    let error: string | undefined
    if (parts.length < 2) error = 'Thiếu dấu "="'
    else if (parts.length > 2) error = 'Có nhiều hơn một dấu "="'
    else if (!hasAnswer(en)) error = 'Thiếu phần tiếng Anh'
    else if (!hasAnswer(vi)) error = 'Thiếu phần tiếng Việt'
    else error = answerLimitError(en) ?? answerLimitError(vi)
    return [{ line: index + 1, raw, en, vi, error }]
  })
}
