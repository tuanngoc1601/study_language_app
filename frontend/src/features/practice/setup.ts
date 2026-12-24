import type { PracticeDirection, PracticeLimit, PracticeScope } from './api'

export interface PracticeSetup {
  deckIds: string[]
  scope: PracticeScope
  direction: PracticeDirection
  limit: PracticeLimit
}

export const DEFAULT_SETUP: PracticeSetup = { deckIds: [], scope: 'all', direction: 'vi-en', limit: 10 }

const STORAGE_KEY = 'recallo.practice.setup'
const SCOPES: readonly unknown[] = ['all', 'today', 'week', 'hard']
const DIRECTIONS: readonly unknown[] = ['vi-en', 'en-vi', 'mix']
const LIMITS: readonly unknown[] = [5, 10, 20, null]

/** Đọc lựa chọn lần trước; thiếu hoặc hỏng thì dùng mặc định. */
export function loadSetup(): PracticeSetup {
  try {
    const raw = localStorage.getItem(STORAGE_KEY)
    if (!raw) return DEFAULT_SETUP
    const value: unknown = JSON.parse(raw)
    if (!value || typeof value !== 'object') return DEFAULT_SETUP
    const v = value as Record<string, unknown>
    if (
      !Array.isArray(v.deckIds) ||
      !v.deckIds.every((id) => typeof id === 'string') ||
      !SCOPES.includes(v.scope) ||
      !DIRECTIONS.includes(v.direction) ||
      !LIMITS.includes(v.limit)
    ) {
      return DEFAULT_SETUP
    }
    return {
      deckIds: v.deckIds as string[],
      scope: v.scope as PracticeScope,
      direction: v.direction as PracticeDirection,
      limit: v.limit as PracticeLimit,
    }
  } catch {
    return DEFAULT_SETUP
  }
}

export function saveSetup(setup: PracticeSetup): void {
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(setup))
  } catch {
    // Bỏ qua: trình duyệt chặn lưu trữ thì chỉ mất việc nhớ lựa chọn.
  }
}

/** Thiết lập dùng được: ưu tiên bộ chỉ định, rồi bộ lần trước còn tồn tại, không còn thì tất cả bộ. */
export function resolveSetup(
  saved: PracticeSetup,
  availableDeckIds: string[],
  preferredDeckId?: string | null,
): PracticeSetup {
  const ids = new Set(availableDeckIds)
  let deckIds: string[]
  if (preferredDeckId && ids.has(preferredDeckId)) deckIds = [preferredDeckId]
  else deckIds = saved.deckIds.filter((id) => ids.has(id))
  if (deckIds.length === 0) deckIds = availableDeckIds
  return { ...saved, deckIds }
}
