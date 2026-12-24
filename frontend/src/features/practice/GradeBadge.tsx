import { Check, Waves, X } from 'lucide-react'

const GRADES = {
  correct: { Icon: Check, label: 'Đúng', className: 'text-success' },
  near: { Icon: Waves, label: 'Gần đúng', className: 'text-warning' },
  wrong: { Icon: X, label: 'Sai', className: 'text-destructive' },
} as const

/** Kết quả chấm: icon + chữ, không chỉ dựa vào màu. */
export function GradeBadge({ grade }: { grade: string | undefined }) {
  const info = GRADES[grade as keyof typeof GRADES]
  if (!info) return null
  const { Icon, label, className } = info
  return (
    <span className={`inline-flex items-center gap-1.5 font-semibold ${className}`}>
      <Icon className="size-5" aria-hidden="true" />
      {label}
    </span>
  )
}
