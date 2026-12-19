import { uniqueAnswers } from '@/lib/text'

export const MAX_ANSWERS = 20
export const MAX_ANSWER_LENGTH = 200

/** Giới hạn mỗi bên như backend: đếm sau khi bỏ trùng; độ dài theo String.length. */
export function answerLimitError(answers: string[]): string | undefined {
  const unique = uniqueAnswers(answers)
  if (unique.length > MAX_ANSWERS) return 'Tối đa 20 đáp án mỗi bên'
  if (unique.some((answer) => answer.length > MAX_ANSWER_LENGTH)) return 'Mỗi đáp án tối đa 200 ký tự'
  return undefined
}
