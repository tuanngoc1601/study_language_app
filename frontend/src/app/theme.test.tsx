import { readFileSync } from 'node:fs'
import { act, render } from '@testing-library/react'
import { ThemeProvider, useTheme, type Theme } from './theme'

type Listener = (event: { matches: boolean }) => void

function mockMatchMedia(dark: boolean) {
  const listeners = new Set<Listener>()
  const query = {
    matches: dark,
    addEventListener: (_: string, listener: Listener) => listeners.add(listener),
    removeEventListener: (_: string, listener: Listener) => listeners.delete(listener),
  }
  vi.stubGlobal('matchMedia', vi.fn(() => query))
  return {
    change(next: boolean) {
      query.matches = next
      act(() => listeners.forEach((listener) => listener({ matches: next })))
    },
  }
}

function renderWithTheme() {
  const api: { setTheme: (theme: Theme) => void } = { setTheme: () => {} }
  function Probe() {
    api.setTheme = useTheme().setTheme
    return null
  }
  render(
    <ThemeProvider>
      <Probe />
    </ThemeProvider>,
  )
  return api
}

const html = document.documentElement

afterEach(() => {
  vi.restoreAllMocks()
  vi.unstubAllGlobals()
  localStorage.clear()
  html.classList.remove('dark')
})

it('mặc định theo hệ thống: hệ thống tối → html có class dark', () => {
  mockMatchMedia(true)
  renderWithTheme()
  expect(html).toHaveClass('dark')
})

it('chọn sáng → bỏ class dark và lưu vào localStorage', () => {
  mockMatchMedia(true)
  const { setTheme } = renderWithTheme()
  act(() => setTheme('light'))
  expect(html).not.toHaveClass('dark')
  expect(localStorage.getItem('recallo-theme')).toBe('light')
})

it('đọc lựa chọn đã lưu khi khởi động', () => {
  localStorage.setItem('recallo-theme', 'dark')
  mockMatchMedia(false)
  renderWithTheme()
  expect(html).toHaveClass('dark')
})

it('localStorage ném lỗi → vẫn chạy, dùng theo hệ thống', () => {
  vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => {
    throw new Error('blocked')
  })
  vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
    throw new Error('blocked')
  })
  mockMatchMedia(true)
  const { setTheme } = renderWithTheme()
  expect(html).toHaveClass('dark')
  expect(() => act(() => setTheme('light'))).not.toThrow()
  expect(html).not.toHaveClass('dark')
})

it('hệ thống đổi sáng/tối khi đang ở chế độ system → cập nhật ngay', () => {
  const media = mockMatchMedia(false)
  renderWithTheme()
  expect(html).not.toHaveClass('dark')
  media.change(true)
  expect(html).toHaveClass('dark')
})

it('index.html có script đặt class dark trước khi render', () => {
  const page = readFileSync('index.html', 'utf8')
  const head = page.slice(page.indexOf('<head>'), page.indexOf('</head>'))
  expect(head).toMatch(/recallo-theme/)
  expect(head).toMatch(/classList/)
  expect(head).toMatch(/try\s*\{/)
})
