import { Link, useNavigate } from 'react-router'
import { toast } from 'sonner'
import { Button } from '@/components/ui/button'
import { Card, CardContent } from '@/components/ui/card'
import { Skeleton } from '@/components/ui/skeleton'
import type { Deck } from '@/features/decks/api'
import { useCandidateCount, useCreateSession } from '@/features/practice/api'
import { loadSetup, resolveSetup } from '@/features/practice/setup'

/** "Sẵn sàng ôn N từ?" theo thiết lập lần trước. */
export function QuickStartCard({ decks }: { decks: Deck[] }) {
  const navigate = useNavigate()
  const setup = resolveSetup(
    loadSetup(),
    decks.map((d) => d.id),
  )
  const count = useCandidateCount({ deckIds: setup.deckIds, scope: setup.scope })
  const create = useCreateSession()

  const noDecks = setup.deckIds.length === 0
  const available = noDecks ? 0 : count.data
  const n = available === undefined ? 0 : Math.min(setup.limit ?? available, available)

  function start() {
    create.mutate(setup, {
      onSuccess: (state) => {
        if (state.id) void navigate(`/practice/${state.id}`)
      },
      onError: (error) => toast.error(error.message),
    })
  }

  return (
    <Card>
      <CardContent className="flex flex-wrap items-center justify-between gap-4">
        {count.isError && !noDecks ? (
          <>
            <p className="text-muted-foreground">Không đếm được số từ phù hợp</p>
            <Button variant="outline" className="h-11" onClick={() => void count.refetch()}>
              Thử lại
            </Button>
          </>
        ) : available === undefined ? (
          <Skeleton className="h-11 w-full" aria-label="Đang đếm từ" />
        ) : available > 0 ? (
          <>
            <p className="text-lg font-medium">Sẵn sàng ôn {n} từ?</p>
            <Button className="h-11" disabled={create.isPending} onClick={start}>
              Bắt đầu luyện
            </Button>
          </>
        ) : (
          <>
            <p className="text-muted-foreground">Chưa có từ phù hợp với lựa chọn lần trước</p>
            <Button variant="outline" className="h-11" asChild>
              <Link to="/practice">Chọn lại</Link>
            </Button>
          </>
        )}
      </CardContent>
    </Card>
  )
}
