import { DEFAULT_SETUP, loadSetup, resolveSetup, saveSetup } from './setup'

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

describe('resolveSetup', () => {
  const saved = { deckIds: ['a'], scope: 'hard' as const, direction: 'mix' as const, limit: 20 as const }

  it('ưu tiên bộ được chỉ định', () => {
    expect(resolveSetup(saved, ['a', 'b'], 'b').deckIds).toEqual(['b'])
  })

  it('bỏ bộ đã xóa khỏi thiết lập lần trước', () => {
    expect(resolveSetup({ ...saved, deckIds: ['a', 'x'] }, ['a', 'b']).deckIds).toEqual(['a'])
  })

  it('dùng tất cả bộ khi không còn bộ nào', () => {
    for (const deckIds of [['x'], []]) {
      expect(resolveSetup({ ...saved, deckIds }, ['a', 'b'])).toEqual({ ...saved, deckIds: ['a', 'b'] })
    }
  })
})
