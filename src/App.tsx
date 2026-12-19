import { useState } from 'react'
import { AddPage } from './components/AddPage'
import { HistoryPage } from './components/HistoryPage'
import { ListPage } from './components/ListPage'
import { PracticePage } from './components/PracticePage'
import { Icon, Notice } from './components/ui'
import { useData } from './db'

const TABS = [
  { id: 'practice', label: 'Luyện tập', icon: 'M4 20l1-4L16 5l3 3L8 19l-4 1zM13 8l3 3' },
  { id: 'add', label: 'Thêm', icon: 'M12 5v14M5 12h14' },
  { id: 'list', label: 'Danh sách', icon: 'M9 6h11M9 12h11M9 18h11M4 6h.01M4 12h.01M4 18h.01' },
  { id: 'history', label: 'Lịch sử', icon: 'M12 7v5l3 2M21 12a9 9 0 11-18 0 9 9 0 0118 0z' },
] as const
type Tab = (typeof TABS)[number]['id']

export default function App() {
  const { data, failed } = useData()
  const [tab, setTab] = useState<Tab>('practice')
  // Đổi khóa để bỏ phiên đang luyện khi dữ liệu bị ghi đè.
  const [importCount, setImportCount] = useState(0)

  function open(next: Tab) {
    setTab(next)
    window.scrollTo(0, 0)
  }

  return (
    <>
      <main className="mx-auto max-w-xl px-4 pt-[calc(1.5rem+env(safe-area-inset-top))] pb-[calc(6rem+env(safe-area-inset-bottom))]">
        {failed && (
          <Notice kind="error">
            Không mở được bộ nhớ của trình duyệt. Hãy tắt chế độ ẩn danh hoặc thử trình duyệt khác.
          </Notice>
        )}
        {data && (
          <>
            {/* Hai mục này chỉ bị ẩn để phiên đang luyện và chữ đang gõ không mất khi đổi mục. */}
            <div hidden={tab !== 'practice'}>
              <PracticePage
                key={importCount}
                entries={data.entries}
                active={tab === 'practice'}
                onAdd={() => open('add')}
              />
            </div>
            <div hidden={tab !== 'add'}>
              <AddPage entries={data.entries} />
            </div>
            {tab === 'list' && (
              <ListPage
                entries={data.entries}
                onAdd={() => open('add')}
                onImported={() => setImportCount((count) => count + 1)}
              />
            )}
            {tab === 'history' && (
              <HistoryPage sessions={data.sessions} onPractice={() => open('practice')} />
            )}
          </>
        )}
      </main>
      <nav
        aria-label="Điều hướng chính"
        className="fixed inset-x-0 bottom-0 border-t border-stone-200 bg-white pb-[env(safe-area-inset-bottom)]"
      >
        <div className="mx-auto grid max-w-xl grid-cols-4">
          {TABS.map(({ id, label, icon }) => (
            <button
              key={id}
              type="button"
              aria-current={tab === id ? 'page' : undefined}
              onClick={() => open(id)}
              className="flex min-h-14 flex-col items-center justify-center gap-0.5 text-sm text-stone-600 -outline-offset-2 aria-[current]:font-semibold aria-[current]:text-accent"
            >
              <Icon path={icon} />
              {label}
            </button>
          ))}
        </div>
      </nav>
    </>
  )
}
