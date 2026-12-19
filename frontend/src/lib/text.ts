/** NFC, chữ thường, nháy thẳng, bỏ dấu câu (giữ nháy trong từ), gộp khoảng trắng. */
export function normalize(text: string): string {
  return text
    .normalize('NFC')
    .toLowerCase()
    .replace(/[‘’‛ʼ′`´]/g, "'")
    .replace(/\.{2,}/g, ' ')
    .replace(/\./g, '') // a.m. = am
    .replace(/(?<![\p{L}\p{N}])'|'(?![\p{L}\p{N}])/gu, ' ')
    .replace(/(?!')\p{P}/gu, ' ')
    .replace(/\s+/g, ' ')
    .trim()
}

/** Bỏ dấu tiếng Việt, gồm cả đ → d. */
export function stripDiacritics(text: string): string {
  return text
    .normalize('NFD')
    .replace(/\p{M}/gu, '')
    .replace(/đ/g, 'd')
    .replace(/Đ/g, 'D')
}

/** Tách "big; large" thành danh sách đáp án. */
export function splitAnswers(text: string): string[] {
  return text
    .normalize('NFC')
    .split(';')
    .map((part) => part.replace(/\s+/g, ' ').trim())
    .filter(Boolean)
}

/** Phải có ít nhất một đáp án chấm được (không chỉ toàn dấu câu). */
export function hasAnswer(answers: string[]): boolean {
  return answers.some((answer) => normalize(answer) !== '')
}

/** Bỏ đáp án trùng sau chuẩn hóa, giữ cái đầu tiên (như Text.cleanAnswers ở backend). */
export function uniqueAnswers(answers: string[]): string[] {
  const seen = new Set<string>()
  return answers.filter((answer) => {
    const key = normalize(answer)
    if (seen.has(key)) return false
    seen.add(key)
    return true
  })
}
