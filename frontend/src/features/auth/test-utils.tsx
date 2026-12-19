import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { createMemoryRouter, RouterProvider, useLocation } from 'react-router'
import { authRoutes } from './auth-routes'
import { server } from '@/test/server'

function Where() {
  const { pathname, search } = useLocation()
  return <p>vị trí: {pathname + search}</p>
}

export const ME = { id: '1', email: 'a@b.vn', displayName: 'Ngọc', hasPassword: true, providers: [] }

export function problem(status: number, code: string, detail: string, extra: object = {}) {
  return HttpResponse.json({ status, code, detail, ...extra }, { status })
}

/** Mặc định: chưa đăng nhập, Google tắt. Test ghi đè bằng server.use. */
export function useAnonymousDefaults() {
  server.use(
    http.get('*/api/v1/me', () => problem(401, 'UNAUTHENTICATED', 'Bạn cần đăng nhập')),
    http.get('*/api/v1/auth/providers', () => HttpResponse.json({ google: false })),
  )
}

export function renderAuth(path: string) {
  const router = createMemoryRouter(
    [
      ...authRoutes,
      { path: '/', element: <Where /> },
      { path: '/decks', element: <Where /> },
    ],
    { initialEntries: [path] },
  )
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
  return router
}
