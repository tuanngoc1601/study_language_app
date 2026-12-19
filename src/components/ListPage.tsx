import { useState } from 'react'
import { deleteEntry, updateEntry } from '../db'
import { formatDay, startOfDay } from '../lib/date'
import { searchEntries } from '../lib/entries'
import type { Entry } from '../lib/types'
import { Backup } from './Backup'
import { EntryForm } from './EntryForm'
import { ConfirmDialog, EmptyState, Notice, SAVE_ERROR } from './ui'

export function ListPage({
  entries,
  onAdd,
  onImported,
}: {
  entries: Entry[]
  onAdd: () => void
  onImported: () => void
}) {
  const [query, setQuery] = useState('')
  const [editingId, setEditingId] = useState<number | null>(null)
  const [deleting, setDeleting] = useState<Entry | null>(null)
  const [error, setError] = useState('')

  const found = searchEntries(entries, query).sort((a, b) => b.createdAt - a.createdAt || b.id - a.id)
  const groups = Map.groupBy(found, (entry) => startOfDay(entry.createdAt))

  async function confirmDelete(entry: Entry) {
    setDeleting(null)
    setError('')
    try {
      await deleteEntry(entry.id)
    } catch {
      setError(SAVE_ERROR)
    }
  }

  return (
    <div className="space-y-6">
      <h1 className="text-2xl font-bold">Danh sách</h1>
      {entries.length === 0 ? (
        <EmptyState title="Chưa có từ nào">
          <p>Thêm từ hoặc câu đầu tiên để bắt đầu học.</p>
          <button type="button" className="btn-primary" onClick={onAdd}>
            Thêm từ đầu tiên
          </button>
        </EmptyState>
      ) : (
        <input
          type="search"
          className="field"
          aria-label="Tìm kiếm"
          placeholder={`Tìm trong ${entries.length} mục`}
          value={query}
          onChange={(event) => setQuery(event.target.value)}
        />
      )}
      {error && <Notice kind="error">{error}</Notice>}
      {entries.length > 0 && found.length === 0 && (
        <p className="py-6 text-center text-stone-600">Không tìm thấy mục nào khớp.</p>
      )}
      {[...groups].map(([day, items]) => (
        <section key={day}>
          <h2 className="mb-2 font-semibold text-stone-600 first-letter:uppercase">{formatDay(day)}</h2>
          <ul className="divide-y divide-stone-200 rounded-lg border border-stone-200 bg-white">
            {items.map((entry) => (
              <li key={entry.id} className="p-4 wrap-anywhere">
                {editingId === entry.id ? (
                  <EntryForm
                    initial={entry}
                    others={entries.filter((other) => other.id !== entry.id)}
                    submitLabel="Lưu thay đổi"
                    onCancel={() => setEditingId(null)}
                    onSave={async (input) => {
                      await updateEntry(entry.id, input)
                      setEditingId(null)
                    }}
                  />
                ) : (
                  <>
                    <p className="text-lg font-semibold">{entry.en.join('; ')}</p>
                    <p>{entry.vi.join('; ')}</p>
                    {entry.note && <p className="mt-1 text-sm text-stone-600">{entry.note}</p>}
                    <div className="mt-1 flex flex-wrap items-center justify-between gap-x-2">
                      <p className="text-sm text-stone-600">
                        Đúng {entry.correct} · Sai {entry.wrong}
                      </p>
                      <div className="-mr-3 flex">
                        <button
                          type="button"
                          className="btn px-3 text-accent"
                          aria-label={`Sửa ${entry.en[0]}`}
                          onClick={() => setEditingId(entry.id)}
                        >
                          Sửa
                        </button>
                        <button
                          type="button"
                          className="btn px-3 text-red-700"
                          aria-label={`Xóa ${entry.en[0]}`}
                          onClick={() => setDeleting(entry)}
                        >
                          Xóa
                        </button>
                      </div>
                    </div>
                  </>
                )}
              </li>
            ))}
          </ul>
        </section>
      ))}
      <Backup onImported={onImported} />
      {deleting && (
        <ConfirmDialog
          title="Xóa mục này?"
          confirmLabel="Xóa"
          onCancel={() => setDeleting(null)}
          onConfirm={() => confirmDelete(deleting)}
        >
          "{deleting.en.join('; ')}" và số lần đúng/sai của mục này sẽ bị xóa, không khôi phục được.
        </ConfirmDialog>
      )}
    </div>
  )
}
