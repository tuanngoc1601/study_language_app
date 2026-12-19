import { hasAnswer } from './entries'
import { DIRECTION_LABEL, type Entry, type SessionRecord } from './types'

const APP = 'hoc-tu-vung'
const VERSION = 1

export interface BackupData {
  entries: Entry[]
  sessions: SessionRecord[]
}

export function serializeBackup(data: BackupData, now: number): string {
  return JSON.stringify(
    { app: APP, version: VERSION, exportedAt: new Date(now).toISOString(), ...data },
    null,
    2,
  )
}

type Fields = Record<string, unknown>
const isObject = (value: unknown): value is Fields =>
  typeof value === 'object' && value !== null && !Array.isArray(value)
const isCount = (value: unknown): value is number => Number.isSafeInteger(value) && Number(value) >= 0
const isTime = (value: unknown): value is number =>
  typeof value === 'number' && !Number.isNaN(new Date(value).getTime())
const isAnswers = (value: unknown): value is string[] =>
  Array.isArray(value) && value.every((item) => typeof item === 'string') && hasAnswer(value)

function readEntry(value: unknown): Entry | null {
  if (!isObject(value)) return null
  const { id, en, vi, note, createdAt, correct, wrong } = value
  if (!isCount(id) || !isAnswers(en) || !isAnswers(vi) || typeof note !== 'string') return null
  if (!isTime(createdAt) || !isCount(correct) || !isCount(wrong)) return null
  return { id, en, vi, note, createdAt, correct, wrong }
}

function readSession(value: unknown): SessionRecord | null {
  if (!isObject(value)) return null
  const { at, direction, total, score } = value
  if (!isTime(at) || typeof direction !== 'string' || !Object.hasOwn(DIRECTION_LABEL, direction))
    return null
  if (!isCount(total) || !isCount(score) || score > 100) return null
  return { at, direction: direction as SessionRecord['direction'], total, score }
}

/** Đọc và kiểm tra file sao lưu. Ném Error kèm lời giải thích nếu file không hợp lệ. */
export function parseBackup(text: string): BackupData {
  let data: unknown
  try {
    data = JSON.parse(text)
  } catch {
    throw new Error('File không phải JSON hợp lệ.')
  }
  if (!isObject(data) || data.app !== APP) throw new Error('Đây không phải file sao lưu của app này.')
  if (data.version !== VERSION) throw new Error('Phiên bản file sao lưu không được hỗ trợ.')
  if (!Array.isArray(data.entries) || !Array.isArray(data.sessions))
    throw new Error('File thiếu danh sách từ hoặc lịch sử.')

  const entries = data.entries.map((value, index) => {
    const entry = readEntry(value)
    if (!entry) throw new Error(`Mục từ thứ ${index + 1} trong file bị sai cấu trúc.`)
    return entry
  })
  const sessions = data.sessions.map((value, index) => {
    const session = readSession(value)
    if (!session) throw new Error(`Phiên thứ ${index + 1} trong file bị sai cấu trúc.`)
    return session
  })
  if (
    new Set(entries.map((entry) => entry.id)).size !== entries.length ||
    new Set(sessions.map((session) => session.at)).size !== sessions.length
  )
    throw new Error('File có mục bị trùng mã.')
  return { entries, sessions }
}
