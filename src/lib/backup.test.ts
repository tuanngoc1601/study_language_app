import { expect, it } from 'vitest'
import { parseBackup, serializeBackup } from './backup'

const data = {
  entries: [{ id: 1, en: ['apple'], vi: ['quả táo'], note: '', createdAt: 5, correct: 1, wrong: 0 }],
  sessions: [{ at: 9, direction: 'mix' as const, total: 1, score: 100 }],
}
const change = (patch: object) => JSON.stringify({ ...JSON.parse(serializeBackup(data, 0)), ...patch })

it('xuất rồi nhập lại cho dữ liệu y hệt', () => {
  expect(parseBackup(serializeBackup(data, 0))).toEqual(data)
})

it.each([
  ['không phải JSON', '{'],
  ['sai app', change({ app: 'khac' })],
  ['sai phiên bản', change({ version: 2 })],
  ['thiếu danh sách', change({ entries: undefined })],
  ['mục thiếu trường', change({ entries: [{ id: 1, en: ['a'] }] })],
  ['đáp án rỗng', change({ entries: [{ ...data.entries[0], en: [] }] })],
  ['thời gian sai', change({ entries: [{ ...data.entries[0], createdAt: 1e300 }] })],
  ['chiều sai', change({ sessions: [{ ...data.sessions[0], direction: 'toString' }] })],
  ['trùng mã', change({ entries: [data.entries[0], data.entries[0]] })],
])('từ chối file %s', (_, text) => {
  expect(() => parseBackup(text)).toThrow()
})
