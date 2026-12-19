import { useQuery } from '@tanstack/react-query'
import { TriangleAlert } from 'lucide-react'
import { hasAnswer, splitAnswers } from '@/lib/text'
import { checkDuplicates, ENTRIES_KEY } from './api'
import { useDebouncedValue } from './use-debounced-value'

const DUPLICATE_DEBOUNCE_MS = 400

interface Props {
  /** Nội dung ô "Tiếng Anh" đang gõ. */
  en: string
  /** Khi sửa: bỏ qua chính từ đang sửa. */
  excludeEntryId?: string
}

/** Báo từ tiếng Anh đã có ở bộ nào — chỉ cảnh báo, không chặn lưu. */
export function DuplicateWarning({ en, excludeEntryId }: Props) {
  const debounced = useDebouncedValue(en, DUPLICATE_DEBOUNCE_MS)
  const answers = splitAnswers(debounced)
  const enabled = hasAnswer(answers)
  const { data } = useQuery({
    // Nằm dưới ENTRIES_KEY để tự làm mới sau mỗi lần thêm / sửa / xóa từ.
    queryKey: [...ENTRIES_KEY, 'duplicates', answers, excludeEntryId],
    queryFn: () => checkDuplicates(answers, excludeEntryId),
    enabled,
  })

  // Ô đã xóa (vừa thêm xong) → ẩn ngay, không đợi debounce.
  if (!enabled || !hasAnswer(splitAnswers(en)) || !data?.length) return null
  return (
    <div role="status" className="space-y-1 rounded-lg border border-warning/40 bg-warning/10 px-3 py-2 text-sm">
      {data.slice(0, 3).map((dup) => (
        <p key={dup.id} className="flex items-start gap-2">
          <TriangleAlert className="mt-0.5 size-4 shrink-0 text-warning" aria-hidden="true" />
          <span>{`Đã có trong bộ “${dup.deckName}”: ${dup.en.join('; ')} = ${dup.vi.join('; ')}`}</span>
        </p>
      ))}
    </div>
  )
}
