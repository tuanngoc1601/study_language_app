import { DEFAULT_SETUP, loadSetup, saveSetup } from './setup'

beforeEach(() => localStorage.clear())

it('trả mặc định khi chưa lưu hoặc dữ liệu hỏng', () => {
  expect(loadSetup()).toEqual(DEFAULT_SETUP)
  localStorage.setItem('recallo.practice.setup', '{')
  expect(loadSetup()).toEqual(DEFAULT_SETUP)
  localStorage.setItem('recallo.practice.setup', JSON.stringify({ deckIds: 'x', scope: 'nope' }))
  expect(loadSetup()).toEqual(DEFAULT_SETUP)
})

it('lưu và đọc lại lựa chọn', () => {
  const setup = { deckIds: ['d1', 'd2'], scope: 'week' as const, direction: 'mix' as const, limit: null }
  saveSetup(setup)
  expect(loadSetup()).toEqual(setup)
})
