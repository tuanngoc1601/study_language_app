import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '@/lib/api/client'
import type { components } from '@/lib/api/schema'
import { ApiError, unwrap } from '@/lib/api/errors'

export type SessionState = components['schemas']['SessionState']
export type FeedbackView = components['schemas']['FeedbackView']
export type ResultView = components['schemas']['ResultView']
export type QuestionView = components['schemas']['QuestionView']
export type DiffView = components['schemas']['DiffView']

export type PracticeScope = 'all' | 'today' | 'week' | 'hard'
export type PracticeDirection = 'vi-en' | 'en-vi' | 'mix'
export type PracticeLimit = 5 | 10 | 20 | null

export type CreateSessionBody =
  | { deckIds: string[]; scope: PracticeScope; direction: PracticeDirection; limit: PracticeLimit }
  | { sourceSessionId: string }

export const sessionKey = (id: string) => ['practice-sessions', id] as const

export const browserTimeZone = () => Intl.DateTimeFormat().resolvedOptions().timeZone

export function useCandidateCount({ deckIds, scope }: { deckIds: string[]; scope: PracticeScope }) {
  const sorted = [...deckIds].sort()
  const timeZone = browserTimeZone()
  return useQuery({
    queryKey: ['practice-candidates', sorted, scope, timeZone] as const,
    enabled: sorted.length > 0,
    queryFn: async () => {
      const data = await unwrap(
        await api.GET('/api/v1/practice-sessions/candidates', {
          params: { query: { deckIds: sorted, scope, timeZone } },
        }),
      )
      return data.count ?? 0
    },
  })
}

export function useCreateSession() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: async (body: CreateSessionBody) => {
      const request =
        'sourceSessionId' in body
          ? body
          : { ...body, limit: body.limit ?? undefined, timeZone: browserTimeZone() }
      return (await unwrap(await api.POST('/api/v1/practice-sessions', { body: request }))) as SessionState
    },
    onSuccess: (state) => {
      if (state.id) client.setQueryData(sessionKey(state.id), state)
    },
  })
}

export function useSession(id: string) {
  return useQuery({
    queryKey: sessionKey(id),
    retry: (failureCount, error) => !(error instanceof ApiError && error.status === 404) && failureCount < 3,
    queryFn: async () =>
      (await unwrap(await api.GET('/api/v1/practice-sessions/{id}', { params: { path: { id } } }))) as SessionState,
  })
}

export function useAnswer(id: string) {
  const client = useQueryClient()
  return useMutation({
    mutationFn: async ({ questionId, typed }: { questionId: string; typed: string }) =>
      (await unwrap(
        await api.POST('/api/v1/practice-sessions/{id}/questions/{qid}/answers', {
          params: { path: { id, qid: questionId } },
          body: { typed },
        }),
      )) as SessionState,
    onSuccess: (state) => client.setQueryData(sessionKey(id), state),
  })
}

export function useAccept(id: string) {
  const client = useQueryClient()
  return useMutation({
    mutationFn: async (questionId: string) =>
      (await unwrap(
        await api.POST('/api/v1/practice-sessions/{id}/questions/{qid}/accept', {
          params: { path: { id, qid: questionId } },
        }),
      )) as SessionState,
    onSuccess: (state) => client.setQueryData(sessionKey(id), state),
  })
}

export function useNext(id: string) {
  const client = useQueryClient()
  return useMutation({
    mutationFn: async () =>
      (await unwrap(
        await api.POST('/api/v1/practice-sessions/{id}/next', { params: { path: { id } } }),
      )) as SessionState,
    onSuccess: (state) => client.setQueryData(sessionKey(id), state),
  })
}

export function useFinish(id: string) {
  const client = useQueryClient()
  return useMutation({
    mutationFn: async () =>
      (await unwrap(
        await api.POST('/api/v1/practice-sessions/{id}/finish', { params: { path: { id } } }),
      )) as SessionState,
    onSuccess: (state) => client.setQueryData(sessionKey(id), state),
  })
}
