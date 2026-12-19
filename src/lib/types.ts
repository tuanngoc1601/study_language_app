export type Lang = 'en' | 'vi'
/** Chiều hỏi: vi-en nghĩa là hiện tiếng Việt, gõ tiếng Anh. */
export type Direction = 'vi-en' | 'en-vi'
export type DirectionChoice = Direction | 'mix'
export type Grade = 'correct' | 'near' | 'wrong'

export interface Entry {
  id: number
  en: string[]
  vi: string[]
  note: string
  createdAt: number
  correct: number
  wrong: number
}

export interface SessionRecord {
  /** Thời điểm bắt đầu phiên, đồng thời là khóa chính. */
  at: number
  direction: DirectionChoice
  total: number
  score: number
}

export const DIRECTION_LABEL: Record<DirectionChoice, string> = {
  'vi-en': 'Việt → Anh',
  'en-vi': 'Anh → Việt',
  mix: 'Trộn ngẫu nhiên',
}
