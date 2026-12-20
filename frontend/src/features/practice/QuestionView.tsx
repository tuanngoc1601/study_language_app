import { useEffect, useRef, useState, type FormEvent } from 'react'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import type { SessionState } from './api'
import { FeedbackCard } from './FeedbackCard'

const GRADE_LABELS: Record<string, string> = { correct: 'Đúng', near: 'Gần đúng', wrong: 'Sai' }

const DIRECTION_LABELS: Record<string, string> = { 'vi-en': 'Việt → Anh', 'en-vi': 'Anh → Việt' }

interface Props {
  session: SessionState
  busy: boolean
  onAnswer: (typed: string) => void
  onAccept: () => void
  onNext: () => void
}

export function QuestionView({ session, busy, onAnswer, onAccept, onNext }: Props) {
  const question = session.current!
  const feedback = session.feedback
  const [typed, setTyped] = useState('')
  const guard = useRef(false)

  function submit(event: FormEvent) {
    event.preventDefault()
    if (busy || guard.current || feedback) return
    guard.current = true
    onAnswer(typed)
  }
  // Mở khóa khi request kết thúc (busy quay lại false).
  useEffect(() => {
    if (!busy) guard.current = false
  }, [busy])

  // Vùng thông báo luôn có mặt từ đầu để trình đọc màn hình đọc nội dung mới khi phản hồi xuất hiện.
  const announcement = feedback
    ? `${GRADE_LABELS[feedback.grade ?? ''] ?? ''}. Đáp án: ${(feedback.answers ?? []).join(', ')}`
    : ''

  return (
    <div className="space-y-4">
      <div role="status" aria-live="polite" className="sr-only">
        {announcement}
      </div>
      <p className="text-sm text-muted-foreground">
        {DIRECTION_LABELS[question.direction ?? ''] ?? question.direction}
      </p>
      <p className="text-2xl font-semibold">{(question.prompt ?? []).join('; ')}</p>
      <form onSubmit={submit} className="space-y-3">
        <Label htmlFor="practice-answer" className="sr-only">
          Câu trả lời
        </Label>
        <Input
          id="practice-answer"
          value={typed}
          onChange={(event) => setTyped(event.target.value)}
          disabled={busy || !!feedback}
          autoFocus
          autoCapitalize="off"
          autoCorrect="off"
          spellCheck={false}
          autoComplete="off"
          maxLength={200}
          className="h-11 text-base md:text-base"
        />
        {!feedback && (
          <Button type="submit" className="h-11" disabled={busy}>
            Kiểm tra
          </Button>
        )}
      </form>
      {feedback && <FeedbackCard feedback={feedback} busy={busy} onAccept={onAccept} onNext={onNext} />}
    </div>
  )
}
