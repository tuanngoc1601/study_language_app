import { useRef, useState, type FormEvent } from 'react'
import type { EntryInput } from '../db'
import { findDuplicates, hasAnswer, splitAnswers } from '../lib/entries'
import type { Entry } from '../lib/types'
import { Notice, SAVE_ERROR } from './ui'

/** Form dùng chung cho thêm mới và sửa. `others` là các mục để kiểm tra trùng. */
export function EntryForm({
  initial,
  others,
  submitLabel,
  onSave,
  onCancel,
}: {
  initial?: Entry
  others: Entry[]
  submitLabel: string
  onSave: (input: EntryInput) => Promise<void>
  onCancel?: () => void
}) {
  const [en, setEn] = useState(initial?.en.join('; ') ?? '')
  const [vi, setVi] = useState(initial?.vi.join('; ') ?? '')
  const [note, setNote] = useState(initial?.note ?? '')
  const [error, setError] = useState('')
  const [saving, setSaving] = useState(false)
  const firstField = useRef<HTMLInputElement>(null)

  const duplicates = findDuplicates(splitAnswers(en), others)

  async function submit(event: FormEvent) {
    event.preventDefault()
    const input = { en: splitAnswers(en), vi: splitAnswers(vi), note: note.trim() }
    if (!hasAnswer(input.en)) return setError('Hãy nhập phần tiếng Anh.')
    if (!hasAnswer(input.vi)) return setError('Hãy nhập phần tiếng Việt.')
    setError('')
    setSaving(true)
    try {
      await onSave(input)
      if (!initial) {
        setEn('')
        setVi('')
        setNote('')
        firstField.current?.focus()
      }
    } catch {
      setError(SAVE_ERROR)
    } finally {
      setSaving(false)
    }
  }

  return (
    <form onSubmit={submit} className="space-y-4">
      <label className="block">
        <span className="mb-1 block font-semibold">Tiếng Anh</span>
        <input
          ref={firstField}
          className="field"
          lang="en"
          autoCapitalize="none"
          autoComplete="off"
          value={en}
          onChange={(event) => setEn(event.target.value)}
          placeholder="big; large"
        />
      </label>
      {duplicates.length > 0 && (
        <Notice kind="warning">
          Phần tiếng Anh này đã có:{' '}
          {duplicates.map((entry) => `${entry.en.join('; ')} = ${entry.vi.join('; ')}`).join(' | ')}. Bạn
          vẫn có thể lưu.
        </Notice>
      )}
      <label className="block">
        <span className="mb-1 block font-semibold">Tiếng Việt</span>
        <input
          className="field"
          autoCapitalize="none"
          autoComplete="off"
          value={vi}
          onChange={(event) => setVi(event.target.value)}
          placeholder="to; lớn"
        />
      </label>
      <label className="block">
        <span className="mb-1 block font-semibold">
          Ghi chú <span className="font-normal text-stone-600">(tùy chọn)</span>
        </span>
        <input
          className="field"
          autoComplete="off"
          value={note}
          onChange={(event) => setNote(event.target.value)}
        />
      </label>
      <p className="text-sm text-stone-600">Nhiều đáp án thì ngăn cách bằng dấu chấm phẩy (;).</p>
      {error && <Notice kind="error">{error}</Notice>}
      <div className="flex gap-2">
        <button className="btn-primary flex-1" disabled={saving}>
          {submitLabel}
        </button>
        {onCancel && (
          <button type="button" className="btn-secondary" onClick={onCancel}>
            Hủy
          </button>
        )}
      </div>
    </form>
  )
}
