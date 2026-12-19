import { describe, expect, it } from 'vitest'
import { gradeAnswer, levenshtein, normalize, sessionScore } from './grading'

const en = (typed: string, ...answers: string[]) => gradeAnswer(typed, answers, 'en').grade
const vi = (typed: string, ...answers: string[]) => gradeAnswer(typed, answers, 'vi').grade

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
})

describe('đúng', () => {
  it('hoa/thường và dấu câu', () => {
    expect(en('HOW are you', 'How are you?')).toBe('correct')
    expect(vi('Bạn khỏe không', 'bạn khỏe không?')).toBe('correct')
  })
  it('tổ hợp Unicode khác nhau', () => {
    expect(vi('quả táo'.normalize('NFD'), 'quả táo')).toBe('correct')
  })
  it('khớp bất kỳ đáp án nào', () => {
    expect(en('large', 'big', 'large')).toBe('correct')
    expect(vi('lớn', 'to', 'lớn')).toBe('correct')
  })
  it('ưu tiên kết quả tốt nhất giữa các đáp án', () => {
    expect(en('color', 'colour', 'color')).toBe('correct')
    expect(vi('ma', 'má', 'ma')).toBe('correct')
  })
})

describe('viết tắt tiếng Anh', () => {
  it.each([
    ["I'm happy", 'I am happy'],
    ['I’m happy', 'I am happy'],
    ["don't", 'do not'],
    ["can't", 'cannot'],
    ["won't", 'will not'],
    ["they're", 'they are'],
    ["I've", 'I have'],
    ["we'll", 'we will'],
    ["let's go", 'let us go'],
    ["shouldn't've", 'should not have'],
    ["he's tall", 'he is tall'],
    ["he's gone", 'he has gone'],
    ["I'd go", 'I would go'],
    ["I'd gone", 'I had gone'],
  ])('%s = %s, cả hai chiều', (short, full) => {
    expect(en(short, full)).toBe('correct')
    expect(en(full, short)).toBe('correct')
    expect(en(short, short)).toBe('correct')
  })
  it('không coi sở hữu cách là viết tắt', () => {
    expect(en("my father's car", 'my father is car')).not.toBe('correct')
  })
})

describe('tiếng Việt thiếu dấu', () => {
  it('thiếu hoặc sai dấu là gần đúng', () => {
    expect(vi('qua tao', 'quả táo')).toBe('near')
    expect(vi('quá tảo', 'quả táo')).toBe('near')
  })
  it('xử lý đ/d', () => {
    expect(vi('di', 'đi')).toBe('near')
    expect(vi('Duong', 'đường')).toBe('near')
  })
  it('sai chữ cái là sai, dù chỉ một ký tự', () => {
    expect(vi('qua cao', 'quả táo')).toBe('wrong')
    expect(vi('xin chàoo', 'xin chào')).toBe('wrong')
  })
})

describe('lỗi chính tả tiếng Anh theo độ dài đáp án', () => {
  it('dưới 5 ký tự phải khớp hoàn toàn', () => {
    expect(en('boak', 'book')).toBe('wrong')
  })
  it('5 đến 10 ký tự cho phép 1 lỗi', () => {
    expect(en('aple', 'apple')).toBe('near')
    expect(en('aplle', 'apple')).toBe('near')
    expect(en('appel', 'apple')).toBe('wrong') // đổi chỗ = 2
    expect(en('strawbery', 'strawberry')).toBe('near') // 10 ký tự
    expect(en('strawbey', 'strawberry')).toBe('wrong')
  })
  it('trên 10 ký tự cho phép 2 lỗi', () => {
    expect(en('enviromnt', 'environment')).toBe('near') // 11 ký tự
    expect(en('enviromt', 'environment')).toBe('wrong')
  })
  it('không áp dụng quy tắc thiếu dấu tiếng Việt cho tiếng Anh', () => {
    expect(en('cafe', 'café')).toBe('wrong')
  })
})

it.each(['', '   ', '?!', ';'])('câu trống %j là sai', (typed) => {
  expect(en(typed, 'apple')).toBe('wrong')
  expect(vi(typed, 'táo')).toBe('wrong')
})

it('tính khoảng cách Levenshtein', () => {
  expect(levenshtein('kitten', 'sitting')).toBe(3)
  expect(levenshtein('', 'abc')).toBe(3)
})

describe('tô chỗ khác khi gần đúng', () => {
  it('tiếng Việt: chỉ tô ký tự sai dấu', () => {
    expect(gradeAnswer('qua táo', ['quả táo'], 'vi').diff).toEqual({
      typed: [
        { text: 'qu', changed: false },
        { text: 'a', changed: true },
        { text: ' táo', changed: false },
      ],
      answer: [
        { text: 'qu', changed: false },
        { text: 'ả', changed: true },
        { text: ' táo', changed: false },
      ],
    })
  })
  it('tiếng Anh: so với đáp án gần nhất', () => {
    const { diff } = gradeAnswer('bananna', ['orange', 'banana'], 'en')
    expect(diff!.answer.map((part) => part.text).join('')).toBe('banana')
    expect(diff!.typed.filter((part) => part.changed).map((part) => part.text)).toEqual(['n'])
  })
  it('không có khi đúng hoặc sai', () => {
    expect(gradeAnswer('apple', ['apple'], 'en').diff).toBeUndefined()
    expect(gradeAnswer('zzz', ['apple'], 'en').diff).toBeUndefined()
  })
})

describe('điểm phiên', () => {
  it('tính theo thang 100 và làm tròn', () => {
    expect(sessionScore(['correct', 'near', 'wrong'])).toBe(50)
    expect(sessionScore(['correct', 'correct', 'wrong'])).toBe(67)
    expect(sessionScore(['correct', 'wrong', 'wrong'])).toBe(33)
    expect(sessionScore(['correct'])).toBe(100)
  })
  it('phiên không có câu nào được 0 điểm', () => {
    expect(sessionScore([])).toBe(0)
  })
})
