import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { server } from '@/test/server'
import { Providers } from '../providers'
import { routes } from '../router'

beforeAll(() => {
  vi.stubGlobal('matchMedia', () => ({
    matches: false,
    addEventListener: () => {},
    removeEventListener: () => {},
  }))
})

const me = { id: '1', email: 'ngoc@gmail.com', displayName: 'Ngọc', hasPassword: true, providers: [] }

beforeEach(() => {
  server.use(http.get('*/api/v1/me', () => HttpResponse.json(me)))
})

async function renderAt(path: string) {
  const router = createMemoryRouter(routes, { initialEntries: [path] })
  render(
    <Providers>
      <RouterProvider router={router} />
    </Providers>,
  )
  await screen.findAllByRole('navigation', { name: 'Điều hướng chính' })
  return router
}

const mainNavs = () => screen.getAllByRole('navigation', { name: 'Điều hướng chính' })

it('có điều hướng chính với 4 mục đúng nhãn', async () => {
  await renderAt('/')
  for (const nav of mainNavs()) {
    expect(within(nav).getAllByRole('link').map((link) => link.textContent)).toEqual([
      'Tổng quan',
      'Luyện tập',
      'Bộ từ',
      'Lịch sử',
    ])
  }
})

it('đánh dấu mục hiện tại bằng aria-current', async () => {
  await renderAt('/history')
  for (const nav of mainNavs()) {
    expect(within(nav).getByRole('link', { name: 'Lịch sử' })).toHaveAttribute('aria-current', 'page')
  }
  expect(screen.getByRole('heading', { level: 1, name: 'Lịch sử' })).toBeInTheDocument()
})

it('vào Cài đặt qua menu tài khoản', async () => {
  const user = userEvent.setup()
  await renderAt('/')
  await user.click(screen.getAllByRole('button', { name: 'Tài khoản' })[0])
  await user.click(await screen.findByRole('menuitem', { name: 'Cài đặt' }))
  expect(await screen.findByRole('heading', { level: 1, name: 'Cài đặt' })).toBeInTheDocument()
})

it('đường dẫn lạ → trang không tìm thấy có nút về Tổng quan', async () => {
  await renderAt('/khong-co')
  expect(screen.getByRole('heading', { name: 'Không tìm thấy trang' })).toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'Về Tổng quan' })).toHaveAttribute('href', '/')
})

it('nội dung chừa chỗ cho thanh điều hướng dưới và safe-area', async () => {
  await renderAt('/')
  expect(screen.getByRole('main').className).toMatch(/pb-\[calc\(.*env\(safe-area-inset-bottom\)\)\]/)
})

it('mỗi trang đặt tiêu đề tab dạng "<Trang> · Recallo"', async () => {
  await renderAt('/decks')
  expect(document.title).toBe('Bộ từ · Recallo')
})

it('avatar hiện chữ cái đầu của tên hiển thị', async () => {
  await renderAt('/')
  expect(screen.getAllByRole('button', { name: 'Tài khoản' })[0]).toHaveTextContent('N')
})

it('đăng xuất → gọi API và về /login', async () => {
  const user = userEvent.setup()
  document.cookie = 'XSRF-TOKEN=abc'
  let called = false
  let loggedOut = false
  server.use(
    http.post('*/api/v1/auth/logout', () => {
      called = true
      loggedOut = true
      return new HttpResponse(null, { status: 204 })
    }),
    http.get('*/api/v1/me', () =>
      loggedOut
        ? HttpResponse.json({ code: 'UNAUTHENTICATED', detail: 'Bạn cần đăng nhập' }, { status: 401 })
        : HttpResponse.json(me),
    ),
  )
  const router = await renderAt('/')
  await user.click(screen.getAllByRole('button', { name: 'Tài khoản' })[0])
  const visited: string[] = []
  router.subscribe((state) => visited.push(state.location.pathname + state.location.search))
  await user.click(await screen.findByRole('menuitem', { name: 'Đăng xuất' }))
  expect(await screen.findByRole('button', { name: 'Đăng nhập' })).toBeInTheDocument()
  expect(called).toBe(true)
  await new Promise((resolve) => setTimeout(resolve, 100))
  // Không bị trang đăng nhập đẩy ngược về Tổng quan vì /me cũ còn trong cache, và nút Back không quay lại trang cũ.
  expect(new Set(visited)).toEqual(new Set(['/login']))
  expect(router.state.historyAction).toBe('REPLACE')
})
