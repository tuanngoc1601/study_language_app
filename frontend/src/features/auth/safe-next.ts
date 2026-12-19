// Ký tự điều khiển ASCII: trình duyệt bỏ qua chúng khi phân tích URL, nên "/\t/evil.com" thành "//evil.com".
// eslint-disable-next-line no-control-regex
const CONTROL_CHARS = /[\x00-\x1f\x7f]/

/** Chỉ chấp nhận đường dẫn nội bộ ("/x"), không nhận "//host", URL ngoài hay ký tự điều khiển. */
export function safeNext(next: string | null): string {
  if (
    next &&
    next.startsWith('/') &&
    !next.startsWith('//') &&
    !next.includes('\\') &&
    !CONTROL_CHARS.test(next)
  )
    return next
  return '/'
}
