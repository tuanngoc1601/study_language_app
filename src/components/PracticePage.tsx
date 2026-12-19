import { useState } from 'react'
import { recordAccepted, recordFirstAnswer } from '../db'
import {
  acceptTyped,
  answerLang,
  buildQuestions,
  inScope,
  nextQuestion,
  shuffle,
  startSession,
  submitAnswer,
  toRecord,
  typedAsAnswer,
  type Question,
  type Scope,
  type Session,
} from '../lib/session'
import { DIRECTION_LABEL, type DirectionChoice, type Entry } from '../lib/types'
import { PracticeQuestion } from './PracticeQuestion'
import { PracticeResult } from './PracticeResult'
import { ChoiceGroup, EmptyState, Notice, SAVE_ERROR } from './ui'

const SCOPES: { value: Scope; label: string }[] = [
  { value: 'today', label: 'Thêm hôm nay' },
  { value: 'week', label: '7 ngày gần đây' },
  { value: 'all', label: 'Tất cả' },
  { value: 'hard', label: 'Hay sai' },
]

export function PracticePage({
  entries,
  active,
  onAdd,
}: {
  entries: Entry[]
  active: boolean
  onAdd: () => void
}) {
  const [direction, setDirection] = useState<DirectionChoice>('vi-en')
  const [scope, setScope] = useState<Scope>('all')
  const [limit, setLimit] = useState(10)
  const [session, setSession] = useState<Session | null>(null)
  const [finished, setFinished] = useState(false)
  const [saveFailed, setSaveFailed] = useState(false)

  function begin(questions: Question[], choice: DirectionChoice) {
    setSession(startSession(questions, choice, Date.now()))
    setFinished(false)
    setSaveFailed(false)
  }

  function save(work: Promise<void>) {
    work.catch((error) => {
      console.error(error)
      setSaveFailed(true)
    })
  }

  if (session && !finished) {
    const question = session.questions[session.queue[0]]

    const submit = (typed: string) => {
      const next = submitAnswer(session, typed)
      setSession(next)
      if (next.feedback?.isFirst)
        save(recordFirstAnswer(question.entry.id, next.feedback.grade, toRecord(next)))
    }
    const accept = () => {
      const next = acceptTyped(session)
      const { typed, grade, isFirst } = session.feedback!
      setSession(next)
      save(
        recordAccepted(
          question.entry.id,
          answerLang(question),
          typedAsAnswer(typed),
          isFirst ? { previous: grade, session: toRecord(next) } : null,
        ),
      )
    }
    const advance = () => {
      const next = nextQuestion(session)
      setSession(next)
      if (next.queue.length === 0) setFinished(true)
    }
    const stop = () => {
      if (session.first.some(Boolean)) setFinished(true)
      else setSession(null)
    }

    return (
      <>
        {saveFailed && <Notice kind="error">Kết quả vừa rồi chưa được lưu. {SAVE_ERROR}</Notice>}
        <PracticeQuestion
          session={session}
          active={active}
          onSubmit={submit}
          onAccept={accept}
          onNext={advance}
          onStop={stop}
        />
      </>
    )
  }

  if (session) {
    // Lấy lại mục mới nhất vì có thể đã được sửa, hoặc xóa, trong lúc luyện.
    const byId = new Map(entries.map((entry) => [entry.id, entry]))
    const wrong = session.questions.flatMap((question, index) => {
      const entry = byId.get(question.entry.id)
      return entry && session.first[index]?.grade === 'wrong' ? [{ ...question, entry }] : []
    })
    return (
      <>
        {saveFailed && <Notice kind="error">Kết quả vừa rồi chưa được lưu. {SAVE_ERROR}</Notice>}
        <PracticeResult
          session={session}
          wrongCount={wrong.length}
          onRetry={() => begin(shuffle(wrong), session.direction)}
          onNew={() => setSession(null)}
        />
      </>
    )
  }

  if (entries.length === 0) {
    return (
      <div className="space-y-6">
        <h1 className="text-2xl font-bold">Luyện tập</h1>
        <EmptyState title="Chưa có từ nào để luyện">
          <p>Thêm từ hoặc câu tiếng Anh kèm nghĩa, rồi quay lại đây để luyện.</p>
          <button type="button" className="btn-primary" onClick={onAdd}>
            Thêm từ đầu tiên
          </button>
        </EmptyState>
      </div>
    )
  }

  const pool = entries.filter((entry) => inScope(entry, scope, Date.now()))
  return (
    <form
      className="space-y-6"
      onSubmit={(event) => {
        event.preventDefault()
        begin(buildQuestions(pool, direction, limit), direction)
      }}
    >
      <h1 className="text-2xl font-bold">Luyện tập</h1>
      <ChoiceGroup
        legend="Chiều hỏi"
        options={(['vi-en', 'en-vi', 'mix'] as const).map((value) => ({
          value,
          label: DIRECTION_LABEL[value],
        }))}
        value={direction}
        onChange={setDirection}
      />
      <ChoiceGroup legend="Phạm vi" options={SCOPES} value={scope} onChange={setScope} />
      <ChoiceGroup
        legend="Số câu"
        options={[
          { value: 10, label: '10' },
          { value: 20, label: '20' },
          { value: Infinity, label: 'Tất cả' },
        ]}
        value={limit}
        onChange={setLimit}
      />
      {pool.length === 0 ? (
        <Notice kind="warning">Phạm vi này chưa có từ nào. Hãy chọn phạm vi khác hoặc thêm từ mới.</Notice>
      ) : (
        <button className="btn-primary w-full">Bắt đầu {Math.min(limit, pool.length)} câu</button>
      )}
    </form>
  )
}
