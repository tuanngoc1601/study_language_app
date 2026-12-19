import { sessionScore } from '../lib/grading'
import { answersOf, firstGrades, promptOf, type Session } from '../lib/session'
import { GradeBadge } from './ui'

export function PracticeResult({
  session,
  wrongCount,
  onRetry,
  onNew,
}: {
  session: Session
  wrongCount: number
  onRetry: () => void
  onNew: () => void
}) {
  const grades = firstGrades(session)
  const missed = session.questions.flatMap((question, index) => {
    const attempt = session.first[index]
    return attempt && attempt.grade !== 'correct' ? [{ question, attempt }] : []
  })

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold">Kết quả</h1>
        <p className="mt-3">
          <span className="text-6xl font-bold tabular-nums">{sessionScore(grades)}</span>
          <span className="text-xl text-stone-600">/100</span>
        </p>
        <p className="mt-3 flex flex-wrap gap-x-5 gap-y-1">
          {(['correct', 'near', 'wrong'] as const).map((grade) => (
            <GradeBadge key={grade} grade={grade}>
              : {grades.filter((item) => item === grade).length}
            </GradeBadge>
          ))}
        </p>
      </div>

      <div className="space-y-2">
        {wrongCount > 0 && (
          <button type="button" className="btn-primary w-full" onClick={onRetry}>
            Luyện lại câu sai ({wrongCount})
          </button>
        )}
        <button
          type="button"
          className={`${wrongCount > 0 ? 'btn-secondary' : 'btn-primary'} w-full`}
          onClick={onNew}
        >
          Phiên mới
        </button>
      </div>

      {missed.length > 0 && (
        <section>
          <h2 className="mb-2 text-lg font-semibold">Câu chưa đúng</h2>
          <ul className="divide-y divide-stone-200 rounded-lg border border-stone-200 bg-white">
            {missed.map(({ question, attempt }) => (
              <li key={question.entry.id} className="p-4 wrap-anywhere">
                <p className="text-lg font-semibold">{promptOf(question).join('; ')}</p>
                <p>Đáp án: {answersOf(question).join('; ')}</p>
                <p className="text-stone-600">Bạn gõ: {attempt.typed.trim() || '(để trống)'}</p>
                <GradeBadge grade={attempt.grade} />
              </li>
            ))}
          </ul>
        </section>
      )}
    </div>
  )
}
