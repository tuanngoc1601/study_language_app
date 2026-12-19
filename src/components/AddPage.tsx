import { useState } from 'react'
import { addEntries } from '../db'
import { findDuplicates, parseBulk, type BulkRow } from '../lib/entries'
import type { Entry } from '../lib/types'
import { EntryForm } from './EntryForm'
import { ChoiceGroup, GRADES, Icon, Notice, SAVE_ERROR } from './ui'

export function AddPage({ entries }: { entries: Entry[] }) {
  const [mode, setMode] = useState<'one' | 'many'>('one')
  const [saved, setSaved] = useState('')

  return (
    <div className="space-y-6">
      <h1 className="text-2xl font-bold">Thêm từ/câu</h1>
      <ChoiceGroup
        legend="Cách thêm"
        options={[
          { value: 'one', label: 'Từng mục' },
          { value: 'many', label: 'Nhiều mục' },
        ]}
        value={mode}
        onChange={(value) => {
          setMode(value)
          setSaved('')
        }}
      />
      {mode === 'one' ? (
        <EntryForm
          others={entries}
          submitLabel="Lưu"
          onSave={async (input) => {
            await addEntries([input])
            setSaved(`Đã lưu "${input.en.join('; ')}".`)
          }}
        />
      ) : (
        <BulkAdd entries={entries} onSaved={setSaved} />
      )}
      {saved && <Notice kind="success">{saved}</Notice>}
    </div>
  )
}

function BulkAdd({ entries, onSaved }: { entries: Entry[]; onSaved: (message: string) => void }) {
  const [text, setText] = useState('')
  const [rows, setRows] = useState<BulkRow[] | null>(null)
  const [error, setError] = useState('')
  const [saving, setSaving] = useState(false)

  const valid = rows?.filter((row) => !row.error) ?? []
  const invalid = rows?.filter((row) => row.error) ?? []

  async function save() {
    setSaving(true)
    setError('')
    try {
      await addEntries(valid.map(({ en, vi }) => ({ en, vi, note: '' })))
      // Giữ lại dòng lỗi để người dùng sửa tiếp.
      setText(invalid.map((row) => row.raw).join('\n'))
      setRows(null)
      onSaved(
        `Đã lưu ${valid.length} mục.` +
          (invalid.length > 0 ? ` Còn ${invalid.length} dòng lỗi chưa lưu, được giữ lại ở ô trên.` : ''),
      )
    } catch {
      setError(SAVE_ERROR)
    } finally {
      setSaving(false)
    }
  }

  return (
    <div className="space-y-4">
      <label className="block">
        <span className="mb-1 block font-semibold">Mỗi dòng: tiếng Anh = tiếng Việt</span>
        <textarea
          className="field min-h-40"
          rows={7}
          autoCapitalize="none"
          value={text}
          onChange={(event) => {
            setText(event.target.value)
            setRows(null)
            onSaved('')
          }}
          placeholder={'big; large = to; lớn\nHow are you? = Bạn khỏe không?'}
        />
      </label>
      {!rows && (
        <button
          type="button"
          className="btn-primary w-full"
          disabled={!text.trim()}
          onClick={() => setRows(parseBulk(text))}
        >
          Xem trước
        </button>
      )}
      {rows && (
        <section className="space-y-3">
          <h2 className="text-lg font-semibold">
            Xem trước: {valid.length} mục hợp lệ, {invalid.length} dòng lỗi
          </h2>
          <ul className="divide-y divide-stone-200 rounded-lg border border-stone-200 bg-white">
            {rows.map((row) => {
              const earlier = valid.filter((other) => other.line < row.line)
              const isDuplicate = !row.error && findDuplicates(row.en, [...entries, ...earlier]).length > 0
              return (
                <li key={row.line} className={`p-3 wrap-anywhere ${row.error ? GRADES.wrong.box : ''}`}>
                  {row.error ? (
                    <>
                      <p className={`flex gap-1 font-semibold ${GRADES.wrong.text}`}>
                        <Icon path={GRADES.wrong.icon} />
                        Dòng {row.line}: {row.error}
                      </p>
                      <p>{row.raw}</p>
                    </>
                  ) : (
                    <>
                      <p className="font-semibold">{row.en.join('; ')}</p>
                      <p>{row.vi.join('; ')}</p>
                      {isDuplicate && (
                        <p className={`text-sm font-semibold ${GRADES.near.text}`}>
                          Phần tiếng Anh đã tồn tại, vẫn sẽ được lưu.
                        </p>
                      )}
                    </>
                  )}
                </li>
              )
            })}
          </ul>
          {error && <Notice kind="error">{error}</Notice>}
          <button
            type="button"
            className="btn-primary w-full"
            disabled={saving || valid.length === 0}
            onClick={save}
          >
            Lưu {valid.length} mục hợp lệ
          </button>
        </section>
      )}
    </div>
  )
}
