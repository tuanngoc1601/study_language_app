import { useEffect, useRef, useState } from 'react'
import type { DiffPart } from '../lib/grading'
import { answerLang, answersOf, promptOf, typedAsAnswer, type Session } from '../lib/session'
import { GRADES, GradeBadge } from './ui'

export function PracticeQuestion({
  session,
  active,
  onSubmit,
  onAccept,
  onNext,
  onStop,
}: {
  session: Session
  active: boolean
  onSubmit: (typed: string) => void
  onAccept: () => void
  onNext: () => void
  onStop: () => void
}) {
  const [typed, setTyped] = useState('')
  const input = useRef<HTMLInputElement>(null)
  const nextButton = useRef<HTMLButtonElement>(null)

  const index = session.queue[0]
  const question = session.questions[index]
  const { feedback } = session
  const lang = answerLang(question)
  const answered = session.first.filter(Boolean).length
  const isRetry = feedback ? !feedback.isFirst : session.first[index] !== undefined

  useEffect(() => {
    if (!active) return
    if (feedback) nextButton.current?.focus()
    else input.current?.focus()
  }, [active, feedback, session.queue])

  // Enter vẫn sang câu sau kể cả khi người dùng đã bấm ra ngoài nút.
  useEffect(() => {
    if (!active || !feedback) return
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key !== 'Enter') return
      if (event.repeat) event.preventDefault() // giữ phím Enter không được bỏ qua kết quả
      else if (!(event.target instanceof HTMLButtonElement)) {
        event.preventDefault()
        next()
      }
    }
    window.addEventListener('keydown', onKeyDown)
    return () => window.removeEventListener('keydown', onKeyDown)
  })

  function next() {
    setTyped('')
    onNext()
  }

  return (
    <div className="space-y-5">
      <div className="flex items-center justify-between gap-2">
        <p className="text-stone-600">
          {isRetry
            ? `Hỏi lại câu sai · còn ${session.queue.length}`
            : `Câu ${feedback ? answered : answered + 1}/${session.questions.length}`}
        </p>
        <button type="button" className="btn -mr-3 px-3 text-accent" onClick={onStop}>
          Kết thúc
        </button>
      </div>

      <div>
        <p className="text-stone-600">Dịch sang {lang === 'en' ? 'tiếng Anh' : 'tiếng Việt'}</p>
        <h1 className="mt-1 text-[1.75rem] leading-snug font-bold wrap-anywhere">
          {promptOf(question).join('; ')}
        </h1>
      </div>

      {!feedback ? (
        <form
          className="space-y-3"
          onSubmit={(event) => {
            event.preventDefault()
            onSubmit(typed)
          }}
        >
          <input
            ref={input}
            className="field min-h-12 text-lg"
            aria-label="Câu trả lời"
            placeholder="Gõ câu trả lời"
            lang={lang}
            autoCapitalize="none"
            autoComplete="off"
            autoCorrect="off"
            spellCheck={false}
            enterKeyHint="done"
            value={typed}
            onChange={(event) => setTyped(event.target.value)}
            onKeyDown={(event) => {
              // Enter lúc bộ gõ tiếng Việt đang ghép chữ, hoặc đang bị giữ, không phải là nộp.
              if (event.key === 'Enter' && (event.nativeEvent.isComposing || event.repeat))
                event.preventDefault()
            }}
          />
          <button className="btn-primary w-full">Nộp</button>
        </form>
      ) : (
        <div className="space-y-4">
          <div
            role="status"
            className={`space-y-3 rounded-lg border p-4 wrap-anywhere ${GRADES[feedback.grade].box}`}
          >
            <p className="text-xl">
              <GradeBadge grade={feedback.grade} />
            </p>
            <Line label="Bạn gõ">{feedback.typed.trim() || <em>(để trống)</em>}</Line>
            {feedback.diff && (
              <Line label="Chỗ khác">
                <DiffText parts={feedback.diff.typed} />
                <span className="sr-only"> so với </span>
                <br />
                <DiffText parts={feedback.diff.answer} />
              </Line>
            )}
            <Line label="Đáp án được chấp nhận">{answersOf(question).join('; ')}</Line>
            {question.entry.note && <Line label="Ghi chú">{question.entry.note}</Line>}
          </div>
          <button ref={nextButton} type="button" className="btn-primary w-full" onClick={next}>
            {session.queue.length === 1 && (feedback.grade === 'correct' || (feedback.isFirst && feedback.grade === 'near'))
              ? 'Xem kết quả'
              : 'Câu tiếp theo'}
          </button>
          {feedback.grade !== 'correct' && typedAsAnswer(feedback.typed) && (
            <button type="button" className="btn-secondary w-full" onClick={onAccept}>
              Tính là đúng
            </button>
          )}
        </div>
      )}
    </div>
  )
}

function Line({ label, children }: { label: string; children: React.ReactNode }) {
  return (
    <div>
      <p className="text-sm text-stone-600">{label}</p>
      <div className="text-lg">{children}</div>
    </div>
  )
}

function DiffText({ parts }: { parts: DiffPart[] }) {
  return parts.map((part, index) =>
    part.changed ? (
      <mark
        key={index}
        className="rounded-sm bg-amber-300 font-bold whitespace-pre-wrap text-stone-900 underline decoration-2"
      >
        {part.text}
      </mark>
    ) : (
      <span key={index}>{part.text}</span>
    ),
  )
}
