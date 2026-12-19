import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { renderHook, waitFor, act } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { createElement, type ReactNode } from 'react'
import { ApiError } from '@/lib/api/errors'
import { server } from '@/test/server'
import { checkDuplicates, useCreateDeck, useDeck, useDeleteDeck, useDeleteEntry, useEntries } from './api'

function setup(defaultRetry = false) {
  const client = new QueryClient(defaultRetry ? undefined : { defaultOptions: { queries: { retry: false } } })
  const invalidate = vi.spyOn(client, 'invalidateQueries')
  const wrapper = ({ children }: { children: ReactNode }) =>
    createElement(QueryClientProvider, { client }, children)
  return { wrapper, invalidate, client }
}

const deck = { id: 'd1', name: 'Bộ 1', description: '', entryCount: 0, createdAt: '', updatedAt: '' }

it('tạo bộ từ invalidate ["decks"]', async () => {
  server.use(
    http.get('*/api/v1/auth/csrf', () => HttpResponse.json({ token: 't' })),
    http.post('*/api/v1/decks', () => HttpResponse.json(deck, { status: 201 })),
  )
  const { wrapper, invalidate } = setup()
  const { result } = renderHook(() => useCreateDeck(), { wrapper })
  await act(() => result.current.mutateAsync({ name: 'Bộ 1' }))
  expect(invalidate).toHaveBeenCalledWith({ queryKey: ['decks'] })
  expect(invalidate).toHaveBeenCalledWith({ queryKey: ['entries'] })
})

it('lỗi 409 DECK_NAME_TAKEN thành ApiError', async () => {
  server.use(
    http.get('*/api/v1/auth/csrf', () => HttpResponse.json({ token: 't' })),
    http.post('*/api/v1/decks', () =>
      HttpResponse.json({ code: 'DECK_NAME_TAKEN', status: 409, detail: 'Tên đã dùng' }, { status: 409 }),
    ),
  )
  const { wrapper } = setup()
  const { result } = renderHook(() => useCreateDeck(), { wrapper })
  const err = await act(() => result.current.mutateAsync({ name: 'Bộ 1' }).catch((e: unknown) => e))
  expect(err).toBeInstanceOf(ApiError)
  expect(err).toMatchObject({ status: 409, code: 'DECK_NAME_TAKEN' })
})

it('useEntries nối trang và dừng ở trang cuối', async () => {
  const seen: string[] = []
  server.use(
    http.get('*/api/v1/entries', ({ request }) => {
      const url = new URL(request.url)
      seen.push(url.search)
      const page = Number(url.searchParams.get('page'))
      return HttpResponse.json({
        items: [{ id: `e${page}`, deckId: 'd1', en: ['a'], vi: ['b'] }],
        page,
        size: 50,
        totalItems: 2,
        totalPages: 2,
      })
    }),
  )
  const { wrapper } = setup()
  const { result } = renderHook(() => useEntries({ deckId: 'd1', q: 'x', sort: 'az' }), { wrapper })
  await waitFor(() => expect(result.current.data?.pages).toHaveLength(1))
  expect(result.current.hasNextPage).toBe(true)
  await act(async () => {
    await result.current.fetchNextPage()
  })
  await waitFor(() => expect(result.current.data?.pages).toHaveLength(2))
  expect(result.current.data?.pages.flatMap((p) => p.items.map((e) => e.id))).toEqual(['e0', 'e1'])
  expect(result.current.hasNextPage).toBe(false)
  expect(seen[0]).toContain('deckId=d1')
  expect(seen[0]).toContain('sort=az')
  expect(seen[0]).toContain('size=50')
})

it('xóa từ invalidate ["entries"] và ["decks"]', async () => {
  server.use(
    http.get('*/api/v1/auth/csrf', () => HttpResponse.json({ token: 't' })),
    http.delete('*/api/v1/entries/e1', () => new HttpResponse(null, { status: 204 })),
  )
  const { wrapper, invalidate } = setup()
  const { result } = renderHook(() => useDeleteEntry(), { wrapper })
  await act(() => result.current.mutateAsync('e1'))
  expect(invalidate).toHaveBeenCalledWith({ queryKey: ['entries'] })
  expect(invalidate).toHaveBeenCalledWith({ queryKey: ['decks'] })
})

it('checkDuplicates gửi en và excludeEntryId', async () => {
  let body: unknown
  server.use(
    http.get('*/api/v1/auth/csrf', () => HttpResponse.json({ token: 't' })),
    http.post('*/api/v1/entries/duplicates', async ({ request }) => {
      body = await request.json()
      return HttpResponse.json([{ id: 'e9', deckId: 'd1', deckName: 'Bộ 1', en: ['cat'], vi: ['mèo'] }])
    }),
  )
  const dups = await checkDuplicates(['cat'], 'e1')
  expect(body).toEqual({ en: ['cat'], excludeEntryId: 'e1' })
  expect(dups[0].deckName).toBe('Bộ 1')
})

const notFound = () =>
  HttpResponse.json({ code: 'DECK_NOT_FOUND', status: 404, detail: 'Không tìm thấy' }, { status: 404 })

it('useDeck gặp 404 thì báo lỗi sau đúng một request (không retry)', async () => {
  let calls = 0
  server.use(
    http.get('*/api/v1/decks/d1', () => {
      calls++
      return notFound()
    }),
  )
  const { wrapper } = setup(true)
  const { result } = renderHook(() => useDeck('d1'), { wrapper })
  await waitFor(() => expect(result.current.isError).toBe(true))
  expect(calls).toBe(1)
})

it('useEntries gặp 404 thì không retry', async () => {
  let calls = 0
  server.use(
    http.get('*/api/v1/entries', () => {
      calls++
      return notFound()
    }),
  )
  const { wrapper } = setup(true)
  const { result } = renderHook(() => useEntries({ deckId: 'd1' }), { wrapper })
  await waitFor(() => expect(result.current.isError).toBe(true))
  expect(calls).toBe(1)
})

it('xóa bộ từ không tải lại bộ đã xóa và bỏ truy vấn của nó khỏi cache', async () => {
  let deckGets = 0
  server.use(
    http.get('*/api/v1/auth/csrf', () => HttpResponse.json({ token: 't' })),
    http.get('*/api/v1/decks/d1', () => {
      deckGets++
      return HttpResponse.json(deck)
    }),
    http.get('*/api/v1/decks', () => HttpResponse.json([])),
    http.get('*/api/v1/entries', () =>
      HttpResponse.json({ items: [], page: 0, size: 50, totalItems: 0, totalPages: 0 }),
    ),
    http.delete('*/api/v1/decks/d1', () => new HttpResponse(null, { status: 204 })),
  )
  const { wrapper, client } = setup()
  const deckHook = renderHook(() => useDeck('d1'), { wrapper })
  const entriesHook = renderHook(() => useEntries({ deckId: 'd1' }), { wrapper })
  const del = renderHook(() => useDeleteDeck(), { wrapper })
  await waitFor(() => expect(deckHook.result.current.isSuccess).toBe(true))
  await waitFor(() => expect(entriesHook.result.current.isSuccess).toBe(true))
  expect(deckGets).toBe(1)
  await act(() => del.result.current.mutateAsync('d1'))
  expect(deckGets).toBe(1)
  expect(client.getQueryCache().find({ queryKey: ['decks', 'd1'] })).toBeUndefined()
  expect(client.getQueryCache().findAll({ queryKey: ['entries', 'd1'] })).toHaveLength(0)
})
