import { Check, Waves, X } from 'lucide-react'
import { Link, useNavigate } from 'react-router'
import { toast } from 'sonner'
import { Button } from '@/components/ui/button'
import { useCreateSession, type SessionState } from './api'
import { GradeBadge } from './GradeBadge'

const linkClass =
  'inline-flex h-11 items-center justify-center rounded-md border px-4 text-sm font-medium hover:bg-accent'

/** Màn kết quả của phiên đã kết thúc: điểm, số câu theo lần đầu, câu cần xem lại, luyện lại câu sai. */
export function ResultView({ session }: { session: SessionState }) {
  const navigate = useNavigate()
  const create = useCreateSession()
  const results = session.results ?? []
  const answered = results.filter((r) => r.firstGrade)
  const count = (grade: string) => answered.filter((r) => r.firstGrade === grade).length
  const review = answered.filter((r) => r.firstGrade === 'near' || r.firstGrade === 'wrong')

  function retry() {
    create.mutate(
      { sourceSessionId: session.id ?? '' },
      {
        onSuccess: (state) => void navigate(`/practice/${state.id}`),
        onError: (error) => toast.error(error.message),
      },
    )
  }

  return (
    <main className="mx-auto max-w-xl space-y-6 p-4">
      <h1 className="text-lg font-semibold">Kết quả</h1>
      <p className="text-5xl font-bold tabular-nums">{session.score ?? 0} điểm</p>
      {answered.length > 0 && (
        <p className="flex flex-wrap items-center gap-x-4 gap-y-1">
          <span className="inline-flex items-center gap-1.5 text-success">
            <Check className="size-5" aria-hidden="true" />
            {count('correct')} đúng
          </span>
          <span className="inline-flex items-center gap-1.5 text-warning">
            <Waves className="size-5" aria-hidden="true" />
            {count('near')} gần đúng
          </span>
          <span className="inline-flex items-center gap-1.5 text-destructive">
            <X className="size-5" aria-hidden="true" />
            {count('wrong')} sai
          </span>
        </p>
      )}
      {answered.length === 0 ? (
        <p>Bạn chưa trả lời câu nào</p>
      ) : review.length === 0 ? (
        <p>Bạn không sai câu nào</p>
      ) : (
        <section aria-labelledby="review-heading" className="space-y-3">
          <h2 id="review-heading" className="font-semibold">
            Câu cần xem lại
          </h2>
          <ul className="space-y-3">
            {review.map((r) => (
              <li key={r.questionId} className="space-y-1 rounded-lg border p-3">
                <GradeBadge grade={r.firstGrade} />
                <p>{`${(r.prompt ?? []).join('; ')} → ${r.answers?.[0] ?? ''}`}</p>
                <p className="text-sm text-muted-foreground">{`(bạn gõ: ${r.firstTyped ?? ''})`}</p>
              </li>
            ))}
          </ul>
        </section>
      )}
      <div className="flex flex-col gap-2 sm:flex-row">
        {review.length > 0 && (
          <Button type="button" className="h-11" disabled={create.isPending} onClick={retry}>
            Luyện lại câu sai
          </Button>
        )}
        <Link to="/practice" className={linkClass}>
          Phiên mới
        </Link>
        <Link to="/" className={linkClass}>
          Về tổng quan
        </Link>
      </div>
    </main>
  )
}
