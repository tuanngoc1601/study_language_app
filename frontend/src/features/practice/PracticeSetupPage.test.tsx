import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { Providers } from '@/app/providers'
import { server } from '@/test/server'
import { PracticeSetupPage } from './PracticeSetupPage'
import { loadSetup, saveSetup } from './setup'

const base = { description: '', createdAt: '', updatedAt: '' }
let decks: { id: string; name: string; entryCount: number; description: string; createdAt: string; updatedAt: string }[]
let count: number
let candidateUrls: URL[]
let created: unknown

function renderPage(url = '/practice') {
  const router = createMemoryRouter(
    [
      { path: '/practice', element: <PracticeSetupPage /> },
      { path: '/practice/:sessionId', element: <p>Trang phiên</p> },
    ],
    { initialEntries: [url] },
  )
  render(
    <Providers>
      <RouterProvider router={router} />
    </Providers>,
  )
}

beforeEach(() => {
  localStorage.clear()
  count = 64
  candidateUrls = []
  created = undefined
  decks = [
    { ...base, id: 'd1', name: 'Động vật', entryCount: 12 },
    { ...base, id: 'd2', name: 'Đồ ăn', entryCount: 3 },
  ]
  server.use(
    http.get('*/api/v1/auth/csrf', () => HttpResponse.json({ token: 't' })),
    http.get('*/api/v1/decks', () => HttpResponse.json(decks)),
    http.get('*/api/v1/practice-sessions/candidates', ({ request }) => {
      candidateUrls.push(new URL(request.url))
      return HttpResponse.json({ count })
    }),
    http.post('*/api/v1/practice-sessions', async ({ request }) => {
      created = await request.json()
      return HttpResponse.json({ id: 's1', status: 'active' }, { status: 201 })
    }),
  )
})

it('chọn sẵn bộ từ theo ?deck và hiện số từ phù hợp', async () => {
  renderPage('/practice?deck=d2')
  expect(await screen.findByRole('checkbox', { name: 'Đồ ăn · 3 từ' })).toBeChecked()
  expect(screen.getByRole('checkbox', { name: 'Động vật · 12 từ' })).not.toBeChecked()
  expect(await screen.findByText('Có 64 từ phù hợp')).toBeInTheDocument()
  const url = candidateUrls.at(-1)!
  expect(url.searchParams.getAll('deckIds')).toEqual(['d2'])
  expect(url.searchParams.get('scope')).toBe('all')
  expect(url.searchParams.get('timeZone')).toBeTruthy()
})

it('khóa nút khi không chọn bộ nào', async () => {
  const user = userEvent.setup()
  renderPage('/practice?deck=d2')
  await user.click(await screen.findByRole('checkbox', { name: 'Đồ ăn · 3 từ' }))
  const start = screen.getByRole('button', { name: 'Bắt đầu' })
  expect(start).toBeDisabled()
  expect(start).toHaveAccessibleDescription('Chọn ít nhất một bộ từ')
})

it('khóa nút khi không có từ phù hợp', async () => {
  count = 0
  renderPage('/practice?deck=d2')
  expect(await screen.findByText('Có 0 từ phù hợp')).toBeInTheDocument()
  const start = screen.getByRole('button', { name: 'Bắt đầu' })
  expect(start).toBeDisabled()
  expect(start).toHaveAccessibleDescription('Không có từ phù hợp với lựa chọn này')
})

it('tạo phiên, nhớ lựa chọn và chuyển trang', async () => {
  const user = userEvent.setup()
  renderPage('/practice?deck=d2')
  await screen.findByRole('checkbox', { name: 'Đồ ăn · 3 từ' })
  await user.click(screen.getByRole('radio', { name: 'Hay sai' }))
  await user.click(screen.getByRole('radio', { name: 'Trộn' }))
  await user.click(screen.getByRole('radio', { name: '20' }))
  const start = screen.getByRole('button', { name: 'Bắt đầu' })
  await screen.findByText('Có 64 từ phù hợp')
  await user.click(start)
  expect(await screen.findByText('Trang phiên')).toBeInTheDocument()
  expect(created).toEqual({ deckIds: ['d2'], scope: 'hard', direction: 'mix', limit: 20, timeZone: expect.any(String) })
  expect(loadSetup()).toEqual({ deckIds: ['d2'], scope: 'hard', direction: 'mix', limit: 20 })
})

it('dùng lựa chọn đã nhớ khi không có ?deck', async () => {
  saveSetup({ deckIds: ['d1', 'gone'], scope: 'week', direction: 'en-vi', limit: 5 })
  renderPage()
  expect(await screen.findByRole('checkbox', { name: 'Động vật · 12 từ' })).toBeChecked()
  expect(screen.getByRole('checkbox', { name: 'Đồ ăn · 3 từ' })).not.toBeChecked()
  expect(screen.getByRole('radio', { name: '7 ngày' })).toBeChecked()
  expect(screen.getByRole('radio', { name: 'Anh → Việt' })).toBeChecked()
  expect(screen.getByRole('radio', { name: '5' })).toBeChecked()
})

it('chọn mọi bộ khi chưa nhớ gì', async () => {
  renderPage()
  expect(await screen.findByRole('checkbox', { name: 'Động vật · 12 từ' })).toBeChecked()
  expect(screen.getByRole('checkbox', { name: 'Đồ ăn · 3 từ' })).toBeChecked()
})

it('trạng thái trống khi chưa có bộ từ', async () => {
  decks = []
  renderPage()
  expect(await screen.findByRole('link', { name: 'Tạo bộ từ' })).toHaveAttribute('href', '/decks')
})
