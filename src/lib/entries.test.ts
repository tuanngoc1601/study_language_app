import { describe, expect, it } from 'vitest'
import { findDuplicates, parseBulk } from './entries'

describe('tách dòng nhập hàng loạt', () => {
  it('đọc dòng hợp lệ, nhiều đáp án, bỏ dòng trống', () => {
    expect(parseBulk('big; large = to; lớn\r\n\n  apple=quả táo ;')).toEqual([
      { line: 1, raw: 'big; large = to; lớn', en: ['big', 'large'], vi: ['to', 'lớn'], error: undefined },
      { line: 3, raw: 'apple=quả táo ;', en: ['apple'], vi: ['quả táo'], error: undefined },
    ])
  })
  it('báo lỗi từng dòng sai kèm số dòng', () => {
    const rows = parseBulk('apple\n= táo\napple =\na = b = c\n; = ;\ncat = mèo')
    expect(rows.map(({ line, error }) => [line, error])).toEqual([
      [1, 'Thiếu dấu "="'],
      [2, 'Thiếu phần tiếng Anh'],
      [3, 'Thiếu phần tiếng Việt'],
      [4, 'Có nhiều hơn một dấu "="'],
      [5, 'Thiếu phần tiếng Anh'],
      [6, undefined],
    ])
  })
  it('văn bản trống cho danh sách rỗng', () => {
    expect(parseBulk(' \n ')).toEqual([])
  })
})

it('phát hiện trùng khi chung một đáp án tiếng Anh', () => {
  const existing = [{ en: ['big', 'large'] }, { en: ['small'] }]
  expect(findDuplicates(['Large!'], existing)).toEqual([existing[0]])
  expect(findDuplicates(['huge'], existing)).toEqual([])
})
