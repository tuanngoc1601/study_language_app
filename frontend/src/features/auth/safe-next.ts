/** Chỉ chấp nhận đường dẫn nội bộ ("/x"), không nhận "//host" hay URL ngoài. */
export function safeNext(next: string | null): string {
  if (next && next.startsWith('/') && !next.startsWith('//') && !next.includes('\\')) return next
  return '/'
}
