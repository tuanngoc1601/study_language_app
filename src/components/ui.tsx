import { useEffect, useRef, type ReactNode } from 'react'
import type { Grade } from '../lib/types'

export const SAVE_ERROR = 'Không lưu được vào bộ nhớ của trình duyệt. Hãy thử lại.'

export const GRADES: Record<Grade, { label: string; icon: string; text: string; box: string }> = {
  correct: {
    label: 'Đúng',
    icon: 'M5 13l4 4L19 7',
    text: 'text-emerald-800',
    box: 'border-emerald-300 bg-emerald-50',
  },
  near: {
    label: 'Gần đúng',
    icon: 'M4 10c3-4 5-4 8-1s5 3 8-1M4 17c3-4 5-4 8-1s5 3 8-1',
    text: 'text-amber-800',
    box: 'border-amber-300 bg-amber-50',
  },
  wrong: {
    label: 'Sai',
    icon: 'M6 6l12 12M18 6L6 18',
    text: 'text-red-800',
    box: 'border-red-300 bg-red-50',
  },
}

export function Icon({ path, className = 'size-5' }: { path: string; className?: string }) {
  return (
    <svg
      viewBox="0 0 24 24"
      className={`shrink-0 ${className}`}
      fill="none"
      stroke="currentColor"
      strokeWidth={2}
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
    >
      <path d={path} />
    </svg>
  )
}

export function GradeBadge({ grade, children }: { grade: Grade; children?: ReactNode }) {
  const { label, icon, text } = GRADES[grade]
  return (
    <span className={`inline-flex items-center gap-1 font-semibold ${text}`}>
      <Icon path={icon} />
      {label}
      {children}
    </span>
  )
}

export function Notice({ kind, children }: { kind: 'success' | 'warning' | 'error'; children: ReactNode }) {
  const { box, text } = GRADES[{ success: 'correct', warning: 'near', error: 'wrong' }[kind] as Grade]
  return (
    <div role={kind === 'error' ? 'alert' : 'status'} className={`rounded-lg border p-3 ${box} ${text}`}>
      {children}
    </div>
  )
}

export function EmptyState({ title, children }: { title: string; children: ReactNode }) {
  return (
    <div className="py-12 text-center">
      <h2 className="text-xl font-semibold">{title}</h2>
      <div className="mx-auto mt-2 max-w-sm space-y-4 text-stone-600">{children}</div>
    </div>
  )
}

export function ChoiceGroup<T extends string | number>({
  legend,
  options,
  value,
  onChange,
}: {
  legend: string
  options: { value: T; label: string }[]
  value: T
  onChange: (value: T) => void
}) {
  return (
    <fieldset>
      <legend className="mb-2 font-semibold">{legend}</legend>
      <div className="flex flex-wrap gap-2">
        {options.map((option) => (
          <label
            key={option.value}
            className="flex min-h-11 cursor-pointer items-center rounded-lg border border-stone-300 bg-white px-4 has-checked:border-accent has-checked:bg-accent-soft has-checked:font-semibold has-checked:text-accent has-focus-visible:outline-2 has-focus-visible:outline-offset-2 has-focus-visible:outline-accent"
          >
            <input
              type="radio"
              className="sr-only"
              name={legend}
              checked={option.value === value}
              onChange={() => onChange(option.value)}
            />
            {option.label}
          </label>
        ))}
      </div>
    </fieldset>
  )
}

export function ConfirmDialog({
  title,
  confirmLabel,
  onConfirm,
  onCancel,
  children,
}: {
  title: string
  confirmLabel: string
  onConfirm: () => void
  onCancel: () => void
  children: ReactNode
}) {
  const ref = useRef<HTMLDialogElement>(null)
  useEffect(() => {
    const dialog = ref.current!
    dialog.showModal()
    return () => dialog.close()
  }, [])
  return (
    <dialog
      ref={ref}
      aria-label={title}
      onCancel={(event) => {
        event.preventDefault()
        onCancel()
      }}
      className="m-auto w-[min(24rem,calc(100vw-2rem))] rounded-lg p-5 backdrop:bg-black/40"
    >
      <h2 className="text-lg font-semibold">{title}</h2>
      <div className="mt-2 wrap-anywhere text-stone-700">{children}</div>
      <div className="mt-5 flex justify-end gap-2">
        <button type="button" className="btn-secondary" onClick={onCancel}>
          Hủy
        </button>
        <button type="button" className="btn-danger" onClick={onConfirm}>
          {confirmLabel}
        </button>
      </div>
    </dialog>
  )
}
