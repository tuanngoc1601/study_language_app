/** Đầu ngày theo giờ địa phương, lùi lại `daysAgo` ngày. */
export function startOfDay(time: number, daysAgo = 0): number {
  const date = new Date(time)
  return new Date(date.getFullYear(), date.getMonth(), date.getDate() - daysAgo).getTime()
}

export function formatDay(time: number): string {
  return new Date(time).toLocaleDateString('vi-VN', {
    weekday: 'long',
    day: '2-digit',
    month: '2-digit',
    year: 'numeric',
  })
}

export function formatDateTime(time: number): string {
  return new Date(time).toLocaleString('vi-VN', { dateStyle: 'short', timeStyle: 'short' })
}
