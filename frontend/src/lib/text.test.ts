import { describe, expect, it } from 'vitest'
import { hasAnswer, normalize, splitAnswers, stripDiacritics } from './text'

describe('chuẩn hóa', () => {
  it('bỏ hoa/thường, dấu câu và khoảng trắng thừa', () => {
    expect(normalize('  Hello,   World!? ')).toBe('hello world')
    expect(normalize('well-known')).toBe('well known')
    expect(normalize('9 a.m.')).toBe('9 am')
  })
  it('giữ nháy trong từ, bỏ nháy bao ngoài, đổi nháy cong', () => {
    expect(normalize('‘It’s’ o’clock')).toBe("it's o'clock")
    expect(normalize('“dogs’”')).toBe('dogs')
  })
  it('đưa Unicode về NFC', () => {
    expect(normalize('quả táo'.normalize('NFD'))).toBe('quả táo'.normalize('NFC'))
  })
  it('xử lý NBSP, BOM và CRLF như khoảng trắng', () => {
    expect(normalize('a b')).toBe('a b')
    expect(normalize('﻿hello﻿')).toBe('hello')
    expect(normalize('a\r\nb')).toBe('a b')
  })
})

describe('bảng case chung với backend (TextTest)', () => {
  it('stripDiacritics', () => {
    expect(stripDiacritics('Đường đi khó')).toBe('Duong di kho')
  })
  it('splitAnswers', () => {
    expect(splitAnswers(' big;  large ;; ')).toEqual(['big', 'large'])
    expect(splitAnswers('a  b ; c')).toEqual(['a b', 'c'])
  })
  it('hasAnswer', () => {
    expect(hasAnswer(['?!', ' '])).toBe(false)
    expect(hasAnswer(['?!', 'ok'])).toBe(true)
  })
})
