import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { createMemoryRouter, RouterProvider, useLocation } from 'react-router'
import { server } from '@/test/server'
import { RequireAuth } from './RequireAuth'

function Where() {
  const { pathname, search } = useLocation()
  return <p>vị trí: {pathname + search}</p>
}

function renderAt(path: string) {
  const router = createMemoryRouter(
    [
      { path: '/login', element: <Where /> },
      { path: '/', element: <RequireAuth><p>trang chủ</p></RequireAuth> },
      { path: '/decks', element: <RequireAuth><p>nội dung riêng</p></RequireAuth> },
    ],
    { initialEntries: [path] },
  )
  render(
    <QueryClientProvider client={new QueryClient()}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
}

it('chưa đăng nhập → chuyển tới /login?next=%2Fdecks%3Fq%3D1', async () => {
  server.use(
    http.get('*/api/v1/me', () =>
      HttpResponse.json({ code: 'UNAUTHENTICATED', status: 401, detail: 'Bạn cần đăng nhập' }, { status: 401 }),
    ),
  )
  renderAt('/decks?q=1')
  expect(await screen.findByText('vị trí: /login?next=%2Fdecks%3Fq%3D1')).toBeInTheDocument()
})

it('đang tải → khung xương, rồi đã đăng nhập → hiện nội dung', async () => {
  server.use(
    http.get('*/api/v1/me', () =>
      HttpResponse.json({ id: '1', email: 'a@b.vn', displayName: 'Ngọc', hasPassword: true, providers: [] }),
    ),
  )
  renderAt('/decks')
  expect(screen.getByRole('status', { name: 'Đang tải' })).toBeInTheDocument()
  expect(await screen.findByText('nội dung riêng')).toBeInTheDocument()
})

it('chưa đăng nhập ở gốc / → chuyển tới đúng /login (không có next)', async () => {
  server.use(
    http.get('*/api/v1/me', () =>
      HttpResponse.json({ code: 'UNAUTHENTICATED', status: 401, detail: 'Bạn cần đăng nhập' }, { status: 401 }),
    ),
  )
  renderAt('/')
  expect(await screen.findByText('vị trí: /login')).toBeInTheDocument()
})
