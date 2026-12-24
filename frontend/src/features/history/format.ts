import type { Deck } from '@/features/decks/api'
import type { SessionSummary } from './api'

export interface DayGroup {
  /** YYYY-MM-DD theo múi giờ người dùng. */
  key: string
  label: string
  items: SessionSummary[]
}

/** Khóa ngày YYYY-MM-DD của một thời điểm ở múi giờ cho trước. */
function dayKey(date: Date, timeZone: string): string {
  const parts = new Intl.DateTimeFormat('en-CA', {
    timeZone,
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
  }).formatToParts(date)
  const get = (type: string) => parts.find((p) => p.type === type)?.value ?? ''
  return `${get('year')}-${get('month')}-${get('day')}`
}

export function fullDate(date: Date, timeZone: string): string {
  return new Intl.DateTimeFormat('vi-VN', {
    timeZone,
    weekday: 'long',
    day: '2-digit',
    month: '2-digit',
    year: 'numeric',
  }).format(date)
}

/** Nhóm theo ngày của `startedAt`, giữ nguyên thứ tự đầu vào. */
export function groupByDay(items: SessionSummary[], now: Date, timeZone: string): DayGroup[] {
  const today = dayKey(now, timeZone)
  const yesterday = dayKey(new Date(now.getTime() - 24 * 60 * 60 * 1000), timeZone)
  const groups: DayGroup[] = []
  for (const item of items) {
    const started = new Date(item.startedAt ?? 0)
    const key = dayKey(started, timeZone)
    const last = groups[groups.length - 1]
    if (last && last.key === key) {
      last.items.push(item)
      continue
    }
    const label = key === today ? 'Hôm nay' : key === yesterday ? 'Hôm qua' : fullDate(started, timeZone)
    groups.push({ key, label, items: [item] })
  }
  return groups
}

export function formatTime(iso: string, timeZone: string): string {
  return new Intl.DateTimeFormat('vi-VN', {
    timeZone,
    hour: '2-digit',
    minute: '2-digit',
    hourCycle: 'h23',
  }).format(new Date(iso))
}

/** "21/12" — vi-VN với chỉ day + month cho "21-12" nên ghép từ các phần. */
export function formatShortDate(iso: string, timeZone: string): string {
  const parts = new Intl.DateTimeFormat('vi-VN', { timeZone, day: '2-digit', month: '2-digit' }).formatToParts(
    new Date(iso),
  )
  const get = (type: string) => parts.find((p) => p.type === type)?.value ?? ''
  return `${get('day')}/${get('month')}`
}

export function directionLabel(code: string | undefined): string {
  switch (code) {
    case 'vi-en':
      return 'Việt → Anh'
    case 'en-vi':
      return 'Anh → Việt'
    case 'mix':
      return 'Trộn'
    default:
      return ''
  }
}

/** Tên các bộ còn tồn tại; bộ đã xóa hết thì "Bộ từ đã xóa"; phiên luyện lại có nhãn riêng. */
export function deckLabel(session: Pick<SessionSummary, 'scope' | 'deckIds'>, decks: Deck[]): string {
  if (session.scope === 'retry') return 'Luyện lại câu sai'
  const names = (session.deckIds ?? [])
    .map((id) => decks.find((d) => d.id === id)?.name)
    .filter((name): name is string => Boolean(name))
  return names.length > 0 ? names.join(', ') : 'Bộ từ đã xóa'
}
