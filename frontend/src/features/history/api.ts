import { useInfiniteQuery } from '@tanstack/react-query'
import { api } from '@/lib/api/client'
import { unwrap } from '@/lib/api/errors'
import type { components } from '@/lib/api/schema'

export type SessionSummary = components['schemas']['SessionSummary']
export type SessionSummaryPage = components['schemas']['SessionSummaryPage']

export const HISTORY_KEY = ['practice-history'] as const
export const HISTORY_PAGE_SIZE = 20

/** Danh sách phiên đã kết thúc (có trả lời ít nhất một câu), mới nhất trước. */
export function useHistory() {
  return useInfiniteQuery({
    queryKey: HISTORY_KEY,
    initialPageParam: 0,
    queryFn: async ({ pageParam }) =>
      (await unwrap(
        await api.GET('/api/v1/practice-sessions', {
          params: { query: { page: pageParam, size: HISTORY_PAGE_SIZE } },
        }),
      )) as SessionSummaryPage,
    getNextPageParam: (last) =>
      (last.page ?? 0) + 1 < (last.totalPages ?? 0) ? (last.page ?? 0) + 1 : undefined,
  })
}
