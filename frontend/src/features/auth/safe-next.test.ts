import { safeNext } from './safe-next'

it.each(['/', '/decks', '/decks/1?tab=words#top'])('giữ đường dẫn nội bộ %s', (next) => {
  expect(safeNext(next)).toBe(next)
})

it.each([
  null,
  '',
  'https://evil.com',
  '//evil.com',
  '/\\evil.com',
  '/\t/evil.com',
  '/\n/evil.com',
  '/\r/evil.com',
  '/\x00/evil.com',
  '/\x1f/evil.com',
  '/\x7f/evil.com',
])('từ chối %j', (next) => {
  expect(safeNext(next)).toBe('/')
})
