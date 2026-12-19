import { Check, MoreHorizontal, X } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { DropdownMenu, DropdownMenuContent, DropdownMenuItem, DropdownMenuTrigger } from '@/components/ui/dropdown-menu'
import type { Entry } from './api'

interface Props {
  entries: Entry[]
  hasMore: boolean
  loadingMore: boolean
  onLoadMore: () => void
  onEdit: (entry: Entry) => void
  onDelete: (entry: Entry) => void
}

/** Cột trên máy tính: Tiếng Anh, Tiếng Việt, đúng / sai, menu. Điện thoại: mỗi từ là một thẻ. */
const COLUMNS = 'md:grid md:grid-cols-[minmax(0,1fr)_minmax(0,1fr)_7rem_2.75rem] md:items-center md:gap-4'

export function EntryList({ entries, hasMore, loadingMore, onLoadMore, onEdit, onDelete }: Props) {
  return (
    <div className="space-y-4">
      <div className="md:rounded-xl md:border">
        <div
          aria-hidden="true"
          className={`hidden border-b px-4 py-2 text-sm font-medium text-muted-foreground ${COLUMNS}`}
        >
          <span>Tiếng Anh</span>
          <span>Tiếng Việt</span>
          <span>Đúng / sai</span>
          <span />
        </div>
        <ul className="space-y-3 md:space-y-0 md:divide-y">
          {entries.map((entry) => (
            <EntryRow key={entry.id} entry={entry} onEdit={onEdit} onDelete={onDelete} />
          ))}
        </ul>
      </div>
      {hasMore && (
        <div className="flex justify-center">
          <Button variant="outline" className="h-11" disabled={loadingMore} onClick={onLoadMore}>
            Xem thêm
          </Button>
        </div>
      )}
    </div>
  )
}

function EntryRow({ entry, onEdit, onDelete }: { entry: Entry } & Pick<Props, 'onEdit' | 'onDelete'>) {
  return (
    <li
      className={`flex items-start gap-3 rounded-xl border bg-card px-4 py-3 md:rounded-none md:border-0 md:bg-transparent ${COLUMNS}`}
    >
      <div className="min-w-0 flex-1 space-y-1 md:contents">
        <p className="font-medium break-words">{entry.en.join('; ')}</p>
        <div className="min-w-0">
          <p className="break-words">{entry.vi.join('; ')}</p>
          {entry.note && <p className="text-sm break-words text-muted-foreground">{entry.note}</p>}
        </div>
        <span
          role="img"
          aria-label={`Đúng ${entry.correctCount} lần, sai ${entry.wrongCount} lần`}
          className="flex gap-3 text-sm tabular-nums"
        >
          <span className="inline-flex items-center gap-1 text-success">
            <Check className="size-4" aria-hidden="true" />
            {entry.correctCount}
          </span>
          <span className="inline-flex items-center gap-1 text-destructive">
            <X className="size-4" aria-hidden="true" />
            {entry.wrongCount}
          </span>
        </span>
      </div>
      <DropdownMenu>
        <DropdownMenuTrigger asChild>
          <Button
            variant="ghost"
            size="icon"
            className="size-11 shrink-0"
            aria-label={`Tùy chọn từ ${entry.en[0]}`}
            data-entry-menu={entry.id}
          >
            <MoreHorizontal aria-hidden="true" />
          </Button>
        </DropdownMenuTrigger>
        <DropdownMenuContent align="end">
          <DropdownMenuItem className="min-h-11" onClick={() => onEdit(entry)}>
            Sửa
          </DropdownMenuItem>
          <DropdownMenuItem className="min-h-11" variant="destructive" onClick={() => onDelete(entry)}>
            Xóa
          </DropdownMenuItem>
        </DropdownMenuContent>
      </DropdownMenu>
    </li>
  )
}
