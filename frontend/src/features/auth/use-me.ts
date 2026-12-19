import { useQuery, type UseQueryResult } from '@tanstack/react-query'
import { api } from '@/lib/api/client'
import { unwrap } from '@/lib/api/errors'

export interface Me {
  id: string
  email: string
  displayName: string
  hasPassword: boolean
  providers: string[]
}

export const ME_KEY = ['me'] as const

/** Người dùng hiện tại; `null` khi chưa đăng nhập (401). */
export function useMe(): UseQueryResult<Me | null> {
  return useQuery({
    queryKey: ME_KEY,
    retry: false,
    staleTime: 60_000,
    queryFn: async () => {
      const res = await api.GET('/api/v1/me')
      if (res.response.status === 401) return null
      return (await unwrap(res)) as Me
    },
  })
}
