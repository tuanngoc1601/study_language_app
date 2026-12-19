import { describe, expect, it } from 'vitest'
import { MAX_BULK_ROWS, parseBulk } from './bulk'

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
  it('quá 20 đáp án hoặc đáp án quá 200 ký tự là dòng lỗi (đếm sau khi bỏ trùng)', () => {
    const many = (n: number) => Array.from({ length: n }, (_, i) => `w${i}`).join('; ')
    const rows = parseBulk(
      [
        `${many(21)} = nghĩa`,
        `a = ${many(21)}`,
        // 21 đáp án nhưng "W0." trùng "w0" sau chuẩn hóa → còn 20, hợp lệ.
        `${many(20)}; W0. = nghĩa`,
        `${'x'.repeat(201)} = nghĩa`,
        `a = ${'ệ'.repeat(200)}`,
        `a = ${'y'.repeat(201)}`,
      ].join('\n'),
    )
    expect(rows.map(({ line, error }) => [line, error])).toEqual([
      [1, 'Tối đa 20 đáp án mỗi bên'],
      [2, 'Tối đa 20 đáp án mỗi bên'],
      [3, undefined],
      [4, 'Mỗi đáp án tối đa 200 ký tự'],
      [5, undefined],
      [6, 'Mỗi đáp án tối đa 200 ký tự'],
    ])
  })
  it('văn bản trống cho danh sách rỗng', () => {
    expect(parseBulk(' \n ')).toEqual([])
  })
  it('CRLF, khoảng trắng thừa và NFD từ Word', () => {
    expect(parseBulk('  apple =  quả táo  \r\n'.normalize('NFD') + 'cat=mèo\r\n')).toEqual([
      { line: 1, raw: 'apple =  quả táo', en: ['apple'], vi: ['quả táo'], error: undefined },
      { line: 2, raw: 'cat=mèo', en: ['cat'], vi: ['mèo'], error: undefined },
    ])
  })
  it('giới hạn 500 dòng', () => {
    expect(MAX_BULK_ROWS).toBe(500)
  })
})
