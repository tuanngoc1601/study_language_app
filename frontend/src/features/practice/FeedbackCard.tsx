import { useEffect, useRef } from 'react'
import { Button } from '@/components/ui/button'
import type { FeedbackView } from './api'
import { DiffText } from './DiffText'
import { GradeBadge } from './GradeBadge'

interface Props {
  feedback: FeedbackView
  busy: boolean
  onAccept: () => void
  onNext: () => void
}

export function FeedbackCard({ feedback, busy, onAccept, onNext }: Props) {
  const nextRef = useRef<HTMLButtonElement>(null)
  useEffect(() => {
    nextRef.current?.focus()
  }, [])

  const answers = feedback.answers ?? []
  const near = feedback.grade === 'near' && feedback.diff?.answer
  const others = near ? answers.filter((_, index) => index > 0) : answers.slice(1)

  return (
    <section aria-live="polite" className="space-y-3 rounded-lg border border-border bg-card p-4">
      <GradeBadge grade={feedback.grade} />
      <p>Bạn gõ: {feedback.typed}</p>
      <p>
        Đáp án: {near ? <DiffText parts={feedback.diff!.answer!} /> : (answers[0] ?? '')}
      </p>
      {others.length > 0 && <p className="text-muted-foreground">Đáp án khác: {others.join(', ')}</p>}
      <div className="flex flex-wrap gap-2 pt-1">
        {feedback.grade !== 'correct' && (
          <Button type="button" variant="outline" className="h-11" disabled={busy} onClick={onAccept}>
            Tính là đúng
          </Button>
        )}
        <Button ref={nextRef} type="button" className="h-11" disabled={busy} onClick={onNext}>
          Câu tiếp
        </Button>
      </div>
    </section>
  )
}
