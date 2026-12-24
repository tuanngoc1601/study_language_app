import { useQuery } from '@tanstack/react-query'
import { api } from '@/lib/api/client'
import { unwrap } from '@/lib/api/errors'
import type { components } from '@/lib/api/schema'
import { browserTimeZone } from '@/features/practice/api'

export type Overview = components['schemas']['Overview']
export type RecentScore = components['schemas']['RecentScore']

export const OVERVIEW_KEY = ['stats-overview'] as const

export function useOverview() {
  const timeZone = browserTimeZone()
  return useQuery({
    queryKey: [...OVERVIEW_KEY, timeZone],
    queryFn: async () =>
      (await unwrap(await api.GET('/api/v1/stats/overview', { params: { query: { timeZone } } }))) as Overview,
  })
}
