import { Check, Waves, X } from 'lucide-react'
import { Link, useNavigate, useParams } from 'react-router'
import { toast } from 'sonner'
import { PageHeader } from '@/app/layout/PageHeader'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Skeleton } from '@/components/ui/skeleton'
import { useDecks } from '@/features/decks/api'
import { browserTimeZone, useCreateSession, useSession } from '@/features/practice/api'
import { GradeBadge } from '@/features/practice/GradeBadge'
import { ApiError } from '@/lib/api/errors'
import { deckLabel, directionLabel, formatTime, fullDate } from './format'

const linkClass =
  'inline-flex h-11 items-center justify-center rounded-md border px-4 text-sm font-medium hover:bg-accent'

/** Chi tiết một phiên đã kết thúc: điểm, số câu theo lần đầu, từng câu và luyện lại câu sai. */
export function SessionDetailPage() {
  const { sessionId = '' } = useParams()
  const session = useSession(sessionId)
  const decks = useDecks()
  const create = useCreateSession()
  const navigate = useNavigate()
  const timeZone = browserTimeZone()

  function retry() {
    create.mutate(
      { sourceSessionId: sessionId },
      {
        onSuccess: (state) => void navigate(`/practice/${state.id}`),
        onError: (error) => toast.error(error.message),
      },
    )
  }

  const back = (
    <Link to="/history" className={linkClass}>
      Về lịch sử
    </Link>
  )

  if (session.isPending) {
    return (
      <>
        <PageHeader title="Chi tiết phiên" />
        <div className="space-y-3" aria-busy="true">
          <Skeleton className="h-8 w-40" />
          <Skeleton className="h-16 w-full" />
          <Skeleton className="h-16 w-full" />
        </div>
      </>
    )
  }
  if (session.isError) {
    const notFound = session.error instanceof ApiError && session.error.status === 404
    return (
      <>
        <PageHeader title="Chi tiết phiên" />
        <div className="space-y-4">
          {notFound ? (
            <p>Không tìm thấy phiên luyện tập</p>
          ) : (
            <Alert variant="destructive">
              <AlertDescription className="flex flex-wrap items-center justify-between gap-2">
                Không tải được phiên.
                <Button variant="outline" className="h-11" onClick={() => void session.refetch()}>
                  Thử lại
                </Button>
              </AlertDescription>
            </Alert>
          )}
          {back}
        </div>
      </>
    )
  }

  const data = session.data
  if (data.status !== 'finished') {
    return (
      <>
        <PageHeader title="Chi tiết phiên" />
        <div className="space-y-4">
          <p>Phiên này chưa kết thúc</p>
          <div className="flex flex-wrap gap-2">
            <Link to={`/practice/${sessionId}`} className={linkClass}>
              Tiếp tục luyện
            </Link>
            {back}
          </div>
        </div>
      </>
    )
  }

  const results = [...(data.results ?? [])].sort((a, b) => (a.position ?? 0) - (b.position ?? 0))
  const answered = results.filter((r) => r.firstGrade)
  const count = (grade: string) => answered.filter((r) => r.firstGrade === grade).length
  const hasReview = answered.some((r) => r.firstGrade === 'near' || r.firstGrade === 'wrong')
  const started = data.startedAt ?? ''
  const meta = [
    started && `${fullDate(new Date(started), timeZone)} · ${formatTime(started, timeZone)}`,
    directionLabel(data.direction),
    // Chỉ ghi tên bộ khi danh sách bộ đã tải xong: tránh ghi sai là "đã xóa".
    decks.isSuccess ? deckLabel(data, decks.data) : '',
  ].filter(Boolean)

  return (
    <>
      <PageHeader title="Chi tiết phiên">
        <Link to="/history" className={linkClass}>
          Lịch sử
        </Link>
      </PageHeader>
      <div className="space-y-6">
        <section className="space-y-2">
          <p className="text-muted-foreground">{meta.join(' · ')}</p>
          <p className="text-4xl font-bold tabular-nums">{data.score ?? 0} điểm</p>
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
        </section>
        <ul className="space-y-3">
          {results.map((r) => (
            <li key={r.questionId} className="space-y-1 rounded-lg border bg-card p-3 text-card-foreground">
              <p className="break-words">{`${(r.prompt ?? []).join('; ')} → ${(r.answers ?? []).join('; ')}`}</p>
              {r.firstGrade ? (
                <>
                  <GradeBadge grade={r.firstGrade} />
                  <p className="break-words text-sm text-muted-foreground">{`Bạn gõ: ${r.firstTyped ?? ''}`}</p>
                </>
              ) : (
                <p className="text-sm text-muted-foreground">Chưa trả lời</p>
              )}
            </li>
          ))}
        </ul>
        {hasReview && (
          <Button type="button" className="h-11" disabled={create.isPending} onClick={retry}>
            Luyện lại câu sai
          </Button>
        )}
      </div>
    </>
  )
}
