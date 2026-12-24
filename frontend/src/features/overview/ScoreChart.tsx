import { formatShortDate } from '@/features/history/format'
import { browserTimeZone } from '@/features/practice/api'
import type { RecentScore } from './api'

/** Điểm các phiên gần nhất: mỗi phiên một cột cao `score%` (div + token màu, không thư viện). */
export function ScoreChart({ scores }: { scores: RecentScore[] }) {
  if (scores.length === 0) {
    return <p className="text-sm text-muted-foreground">Chưa có phiên nào. Luyện tập để xem điểm ở đây.</p>
  }
  const timeZone = browserTimeZone()
  return (
    <ol aria-label="Điểm 7 phiên gần nhất" className="flex h-40 items-end gap-2">
      {scores.map((s, i) => {
        const score = s.score ?? 0
        const date = formatShortDate(s.startedAt ?? '', timeZone)
        return (
          <li key={s.sessionId ?? i} className="flex h-full min-w-0 flex-1 flex-col items-center justify-end gap-1">
            <span className="sr-only">{`${date}: ${score} điểm`}</span>
            <div className="flex w-full max-w-10 flex-1 flex-col items-center justify-end">
              <span aria-hidden className="mb-1 text-xs font-medium tabular-nums">
                {score}
              </span>
              <div
                aria-hidden
                data-testid="score-bar"
                className="w-full rounded-t-[4px] bg-primary"
                style={{ height: `${Math.min(100, Math.max(2, score))}%` }}
              />
            </div>
            <span aria-hidden className="text-xs text-muted-foreground">
              {date}
            </span>
          </li>
        )
      })}
    </ol>
  )
}
