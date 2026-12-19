import {
  useInfiniteQuery,
  useMutation,
  useQuery,
  useQueryClient,
  type QueryClient,
} from '@tanstack/react-query'
import { api } from '@/lib/api/client'
import { ApiError, unwrap } from '@/lib/api/errors'

export interface Deck {
  id: string
  name: string
  description: string
  entryCount: number
  createdAt: string
  updatedAt: string
}

export interface Entry {
  id: string
  deckId: string
  en: string[]
  vi: string[]
  note: string | null
  correctCount: number
  wrongCount: number
  createdAt: string
  updatedAt: string
}

export interface EntryPage {
  items: Entry[]
  page: number
  size: number
  totalItems: number
  totalPages: number
}

export interface Duplicate {
  id: string
  deckId: string
  deckName: string
  en: string[]
  vi: string[]
}

export type EntrySort = 'newest' | 'oldest' | 'az' | 'hardest'

export interface EntryInput {
  deckId: string
  en: string[]
  vi: string[]
  note?: string
}

export const ENTRIES_PAGE_SIZE = 50
export const DECKS_KEY = ['decks'] as const
export const ENTRIES_KEY = ['entries'] as const
export const deckKey = (id: string) => ['decks', id] as const
export const entriesKey = (deckId: string | undefined, q: string, sort: EntrySort) =>
  ['entries', deckId, q, sort] as const

/** Không thử lại khi tài nguyên không tồn tại (404); lỗi tạm thời vẫn thử tối đa 3 lần. */
const retryUnlessNotFound = (failureCount: number, error: unknown) =>
  !(error instanceof ApiError && error.status === 404) && failureCount < 3

/** Sau mỗi thao tác ghi: số từ của bộ thay đổi và danh sách từ cũ đi. */
async function invalidateAll(client: QueryClient) {
  await Promise.all([
    client.invalidateQueries({ queryKey: DECKS_KEY }),
    client.invalidateQueries({ queryKey: ENTRIES_KEY }),
  ])
}

export function useDecks() {
  return useQuery({
    queryKey: DECKS_KEY,
    queryFn: async () => (await unwrap(await api.GET('/api/v1/decks'))) as Deck[],
  })
}

export function useDeck(id: string) {
  return useQuery({
    queryKey: deckKey(id),
    retry: retryUnlessNotFound,
    queryFn: async () =>
      (await unwrap(await api.GET('/api/v1/decks/{id}', { params: { path: { id } } }))) as Deck,
  })
}

export function useCreateDeck() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: async (body: { name: string; description?: string }) =>
      (await unwrap(await api.POST('/api/v1/decks', { body }))) as Deck,
    onSuccess: () => invalidateAll(client),
  })
}

export function useUpdateDeck() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: async ({ id, ...body }: { id: string; name?: string; description?: string }) =>
      (await unwrap(await api.PATCH('/api/v1/decks/{id}', { params: { path: { id } }, body }))) as Deck,
    onSuccess: () => invalidateAll(client),
  })
}

export function useDeleteDeck() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: async (id: string) => {
      await unwrap(await api.DELETE('/api/v1/decks/{id}', { params: { path: { id } } }))
    },
    onSuccess: async (_, id) => {
      // Bộ đã xóa: bỏ truy vấn của nó (không tải lại → tránh 404 + retry làm chậm chuyển trang).
      const gone: { queryKey: readonly unknown[] }[] = [{ queryKey: deckKey(id) }, { queryKey: ['entries', id] }]
      await Promise.all(gone.map((f) => client.cancelQueries(f)))
      gone.forEach((f) => client.removeQueries(f))
      await client.invalidateQueries({ queryKey: DECKS_KEY, exact: true })
    },
  })
}

export function useEntries({ deckId, q = '', sort = 'newest' }: { deckId?: string; q?: string; sort?: EntrySort }) {
  return useInfiniteQuery({
    queryKey: entriesKey(deckId, q, sort),
    retry: retryUnlessNotFound,
    initialPageParam: 0,
    queryFn: async ({ pageParam }) =>
      (await unwrap(
        await api.GET('/api/v1/entries', {
          params: { query: { deckId, q: q || undefined, sort, page: pageParam, size: ENTRIES_PAGE_SIZE } },
        }),
      )) as EntryPage,
    getNextPageParam: (last) => (last.page + 1 < last.totalPages ? last.page + 1 : undefined),
  })
}

export function useCreateEntry() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: async (body: EntryInput) =>
      (await unwrap(await api.POST('/api/v1/entries', { body }))) as Entry,
    onSuccess: () => invalidateAll(client),
  })
}

export function useUpdateEntry() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: async ({ id, ...body }: { id: string } & Partial<EntryInput>) =>
      (await unwrap(await api.PATCH('/api/v1/entries/{id}', { params: { path: { id } }, body }))) as Entry,
    onSuccess: () => invalidateAll(client),
  })
}

export function useDeleteEntry() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: async (id: string) => {
      await unwrap(await api.DELETE('/api/v1/entries/{id}', { params: { path: { id } } }))
    },
    onSuccess: () => invalidateAll(client),
  })
}

/** Hoàn tác xóa: dựng lại đúng từ cũ (cùng id, số đếm, ngày tạo). */
export function useRestoreEntry() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: async (entry: Entry) =>
      (await unwrap(
        await api.POST('/api/v1/entries/restore', {
          body: {
            id: entry.id,
            deckId: entry.deckId,
            en: entry.en,
            vi: entry.vi,
            note: entry.note ?? undefined,
            correctCount: entry.correctCount,
            wrongCount: entry.wrongCount,
            createdAt: entry.createdAt,
          },
        }),
      )) as Entry,
    onSuccess: () => invalidateAll(client),
  })
}

export function useBulkCreate() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: async (body: { deckId: string; items: { en: string[]; vi: string[]; note?: string }[] }) =>
      (await unwrap(await api.POST('/api/v1/entries/bulk', { body }))) as { created: number },
    onSuccess: () => invalidateAll(client),
  })
}

export async function checkDuplicates(en: string[], excludeEntryId?: string): Promise<Duplicate[]> {
  return (await unwrap(
    await api.POST('/api/v1/entries/duplicates', { body: { en, excludeEntryId } }),
  )) as Duplicate[]
}
