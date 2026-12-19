import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { Providers } from '../providers'
import { routes } from '../router'

beforeAll(() => {
  vi.stubGlobal('matchMedia', () => ({
    matches: false,
    addEventListener: () => {},
    removeEventListener: () => {},
  }))
})

function renderAt(path: string) {
  const router = createMemoryRouter(routes, { initialEntries: [path] })
  render(
    <Providers>
      <RouterProvider router={router} />
    </Providers>,
  )
  return router
}

const mainNavs = () => screen.getAllByRole('navigation', { name: 'Điều hướng chính' })

it('có điều hướng chính với 4 mục đúng nhãn', () => {
  renderAt('/')
  for (const nav of mainNavs()) {
    expect(within(nav).getAllByRole('link').map((link) => link.textContent)).toEqual([
      'Tổng quan',
      'Luyện tập',
      'Bộ từ',
      'Lịch sử',
    ])
  }
})

it('đánh dấu mục hiện tại bằng aria-current', () => {
  renderAt('/history')
  for (const nav of mainNavs()) {
    expect(within(nav).getByRole('link', { name: 'Lịch sử' })).toHaveAttribute('aria-current', 'page')
  }
  expect(screen.getByRole('heading', { level: 1, name: 'Lịch sử' })).toBeInTheDocument()
})

it('vào Cài đặt qua menu tài khoản', async () => {
  const user = userEvent.setup()
  renderAt('/')
  await user.click(screen.getAllByRole('button', { name: 'Tài khoản' })[0])
  await user.click(await screen.findByRole('menuitem', { name: 'Cài đặt' }))
  expect(await screen.findByRole('heading', { level: 1, name: 'Cài đặt' })).toBeInTheDocument()
})

it('đường dẫn lạ → trang không tìm thấy có nút về Tổng quan', () => {
  renderAt('/khong-co')
  expect(screen.getByRole('heading', { name: 'Không tìm thấy trang' })).toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'Về Tổng quan' })).toHaveAttribute('href', '/')
})

it('nội dung chừa chỗ cho thanh điều hướng dưới và safe-area', () => {
  renderAt('/')
  expect(screen.getByRole('main').className).toMatch(/pb-\[calc\(.*env\(safe-area-inset-bottom\)\)\]/)
})

it('mỗi trang đặt tiêu đề tab dạng "<Trang> · Recallo"', () => {
  renderAt('/decks')
  expect(document.title).toBe('Bộ từ · Recallo')
})
