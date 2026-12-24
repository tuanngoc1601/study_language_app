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
  // Focus "Câu tiếp" khi hiện phản hồi và mỗi khi request xong (nút vừa được bật lại).
  useEffect(() => {
    if (!busy) nextRef.current?.focus()
  }, [busy])

  const answers = feedback.answers ?? []
  const diffAnswer = feedback.grade === 'near' ? feedback.diff?.answer : undefined
  // Diff dựng theo đáp án gần nhất (chữ đã chuẩn hóa); chỉ số cho biết đó là đáp án gốc nào.
  const shownIndex = diffAnswer ? (feedback.diff?.answerIndex ?? 0) : 0
  const shown = diffAnswer ? diffAnswer.map((part) => part.text ?? '').join('') : (answers[0] ?? '')
  const others = answers.filter((_, index) => index !== shownIndex)

  return (
    <section className="space-y-3 rounded-lg border border-border bg-card p-4">
      <GradeBadge grade={feedback.grade} />
      <p>Bạn gõ: {feedback.typed}</p>
      <p>
        Đáp án: {diffAnswer ? <DiffText parts={diffAnswer} /> : shown}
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
