import { Link } from 'react-router'
import { PageHeader } from '@/app/layout/PageHeader'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Card, CardContent } from '@/components/ui/card'
import { Skeleton } from '@/components/ui/skeleton'
import { useMe } from '@/features/auth/use-me'
import { useDecks } from '@/features/decks/api'
import { useOverview } from './api'
import { QuickStartCard } from './QuickStartCard'
import { ScoreChart } from './ScoreChart'

const MAX_DECKS = 5

export function OverviewPage() {
  const me = useMe()
  const overview = useOverview()
  const decksQuery = useDecks()
  const decks = decksQuery.data ?? []
  const stats = overview.data

  return (
    <>
      <PageHeader title="Tổng quan" />
      {overview.isError ? (
        <Alert variant="destructive">
          <AlertDescription className="flex flex-wrap items-center justify-between gap-2">
            Không tải được tổng quan.
            <Button variant="outline" className="h-11" onClick={() => void overview.refetch()}>
              Thử lại
            </Button>
          </AlertDescription>
        </Alert>
      ) : !stats ? (
        <div className="space-y-4" aria-busy="true" aria-label="Đang tải tổng quan">
          <Skeleton className="h-7 w-48" />
          <Skeleton className="h-20 w-full" />
          <Skeleton className="h-24 w-full" />
          <Skeleton className="h-40 w-full" />
        </div>
      ) : (
        <div className="space-y-6">
          <p className="text-xl font-medium">Chào {me.data?.displayName}</p>
          {(stats.entryCount ?? 0) === 0 ? (
            <div className="flex flex-col items-center gap-4 rounded-xl border border-dashed py-16 text-center">
              <p className="text-muted-foreground">Bạn chưa có từ nào</p>
              <Button className="h-11" asChild>
                <Link to={decks[0] ? `/decks/${decks[0].id}` : '/decks'}>Thêm từ đầu tiên</Link>
              </Button>
            </div>
          ) : (
            <>
              {decksQuery.isError ? null : decksQuery.isPending ? (
                <Skeleton className="h-20 w-full" />
              ) : (
                <QuickStartCard decks={decks} />
              )}
              <div className="grid grid-cols-3 gap-3">
                <Stat value={stats.entryCount} label="từ đã lưu" />
                <Stat value={stats.hardCount} label="từ hay sai" />
                <Stat value={stats.streakDays} label="ngày liên tiếp" />
              </div>
              <section className="space-y-3">
                <h2 className="text-lg font-semibold">Điểm 7 phiên gần nhất</h2>
                <ScoreChart scores={stats.recentScores ?? []} />
              </section>
              <section className="space-y-3">
                <h2 className="text-lg font-semibold">Bộ từ của bạn</h2>
                {decksQuery.isError ? (
                  <Alert variant="destructive">
                    <AlertDescription className="flex flex-wrap items-center justify-between gap-2">
                      Không tải được bộ từ.
                      <Button variant="outline" className="h-11" onClick={() => void decksQuery.refetch()}>
                        Thử lại
                      </Button>
                    </AlertDescription>
                  </Alert>
                ) : decksQuery.isPending ? (
                  <Skeleton className="h-11 w-full" />
                ) : (
                  <ul className="divide-y rounded-xl border">
                    {decks.slice(0, MAX_DECKS).map((deck) => (
                      <li key={deck.id} className="flex min-h-11 items-center justify-between gap-3 px-4 py-2">
                        <span className="min-w-0 truncate">
                          {deck.name} · {deck.entryCount} từ
                        </span>
                        <Button variant="outline" className="h-11" asChild>
                          <Link to={`/practice?deck=${deck.id}`} aria-label={`Luyện bộ ${deck.name}`}>
                            Luyện
                          </Link>
                        </Button>
                      </li>
                    ))}
                  </ul>
                )}
                {decks.length > MAX_DECKS && (
                  <Link to="/decks" className="inline-flex min-h-11 items-center text-sm font-medium underline">
                    Xem tất cả bộ từ
                  </Link>
                )}
              </section>
            </>
          )}
        </div>
      )}
    </>
  )
}

function Stat({ value, label }: { value: number | undefined; label: string }) {
  return (
    <Card size="sm">
      <CardContent className="text-center">
        <span className="sr-only">{`${value ?? 0} ${label}`}</span>
        <p aria-hidden className="text-2xl font-semibold tabular-nums">
          {value ?? 0}
        </p>
        <p aria-hidden className="text-xs text-muted-foreground">
          {label}
        </p>
      </CardContent>
    </Card>
  )
}
