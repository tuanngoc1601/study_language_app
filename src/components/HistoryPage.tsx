import { formatDateTime } from '../lib/date'
import { DIRECTION_LABEL, type SessionRecord } from '../lib/types'
import { EmptyState } from './ui'

export function HistoryPage({ sessions, onPractice }: { sessions: SessionRecord[]; onPractice: () => void }) {
  return (
    <div className="space-y-6">
      <h1 className="text-2xl font-bold">Lịch sử</h1>
      {sessions.length === 0 ? (
        <EmptyState title="Chưa có phiên nào">
          <p>Điểm của mỗi phiên luyện tập sẽ được lưu ở đây.</p>
          <button type="button" className="btn-primary" onClick={onPractice}>
            Đi tới Luyện tập
          </button>
        </EmptyState>
      ) : (
        <ul className="divide-y divide-stone-200 rounded-lg border border-stone-200 bg-white">
          {sessions
            .toSorted((a, b) => b.at - a.at)
            .map((session) => (
              <li key={session.at} className="flex items-center justify-between gap-4 p-4">
                <div>
                  <p className="font-semibold">{formatDateTime(session.at)}</p>
                  <p className="text-sm text-stone-600">
                    {DIRECTION_LABEL[session.direction]} · {session.total} câu
                  </p>
                </div>
                <p className="whitespace-nowrap">
                  <span className="text-2xl font-bold tabular-nums">{session.score}</span>
                  <span className="text-stone-600">/100</span>
                </p>
              </li>
            ))}
        </ul>
      )}
    </div>
  )
}
