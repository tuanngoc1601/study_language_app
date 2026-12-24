import { useState } from 'react'
import { Link, useParams } from 'react-router'
import { X } from 'lucide-react'
import { toast } from 'sonner'
import {
  AlertDialog,
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
} from '@/components/ui/alert-dialog'
import { Button } from '@/components/ui/button'
import { ApiError } from '@/lib/api/errors'
import { useAccept, useAnswer, useFinish, useNext, useSession } from './api'
import { QuestionView } from './QuestionView'
import { ResultView } from './ResultView'

export function PracticeSessionPage() {
  const { sessionId = '' } = useParams()
  const session = useSession(sessionId)
  const answer = useAnswer(sessionId)
  const accept = useAccept(sessionId)
  const next = useNext(sessionId)
  const finish = useFinish(sessionId)
  const [confirmStop, setConfirmStop] = useState(false)
  const hasFeedback = !!session.data?.feedback
  // Tăng khi phản hồi biến mất (sang câu tiếp) để ô nhập được dựng lại kể cả khi hỏi lại đúng câu cũ.
  const [round, setRound] = useState(0)
  const [hadFeedback, setHadFeedback] = useState(false)
  if (hadFeedback !== hasFeedback) {
    setHadFeedback(hasFeedback)
    if (hadFeedback) setRound((value) => value + 1)
  }
  const busy = answer.isPending || accept.isPending || next.isPending || finish.isPending

  function onError(error: Error) {
    toast.error(error.message)
    if (error instanceof ApiError && error.code === 'SESSION_FINISHED') void session.refetch()
  }

  if (session.isPending) return <main className="p-4">Đang tải…</main>
  if (session.isError || !session.data) {
    const notFound = session.error instanceof ApiError && session.error.status === 404
    return (
      <main className="mx-auto max-w-xl space-y-3 p-4">
        <h1 className="text-lg font-semibold">
          {notFound ? 'Không tìm thấy phiên luyện tập' : 'Không tải được phiên luyện tập'}
        </h1>
        <Link to="/practice" className="inline-flex min-h-11 items-center text-primary underline">
          Về trang luyện tập
        </Link>
      </main>
    )
  }

  const state = session.data
  if (state.status === 'finished' || !state.current) return <ResultView session={state} />

  const done = state.doneCount ?? 0
  const total = state.questionCount ?? 0

  return (
    <main className="mx-auto max-w-xl space-y-4 p-4">
      <header className="flex items-center gap-3">
        <Button type="button" variant="outline" className="h-11" disabled={busy} onClick={() => setConfirmStop(true)}>
          <X aria-hidden="true" />
          Dừng
        </Button>
        <progress aria-label="Tiến độ luyện tập" value={done} max={total} className="h-2 flex-1 accent-primary" />
        <span className="text-sm tabular-nums text-muted-foreground">
          {done} / {total}
        </span>
      </header>
      <QuestionView
        key={`${state.current.id}:${round}`}
        session={state}
        busy={busy}
        onAnswer={(typed) => answer.mutate({ questionId: state.current!.id!, typed }, { onError })}
        onAccept={() => accept.mutate(state.current!.id!, { onError })}
        onNext={() => next.mutate(undefined, { onError })}
      />
      <AlertDialog open={confirmStop} onOpenChange={setConfirmStop}>
        <AlertDialogContent>
          <AlertDialogHeader>
            <AlertDialogTitle>Dừng phiên luyện tập?</AlertDialogTitle>
            <AlertDialogDescription>Điểm được tính trên các câu bạn đã trả lời.</AlertDialogDescription>
          </AlertDialogHeader>
          <AlertDialogFooter>
            <AlertDialogCancel>Tiếp tục luyện</AlertDialogCancel>
            <AlertDialogAction onClick={() => finish.mutate(undefined, { onError })}>Dừng</AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>
    </main>
  )
}
