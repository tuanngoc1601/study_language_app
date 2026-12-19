import { useQueryClient } from '@tanstack/react-query'
import { MoreHorizontal, Search } from 'lucide-react'
import { useCallback, useEffect, useId, useRef, useState } from 'react'
import { Link, useNavigate, useParams, useSearchParams } from 'react-router'
import { toast } from 'sonner'
import { PageHeader } from '@/app/layout/PageHeader'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { DropdownMenu, DropdownMenuContent, DropdownMenuItem, DropdownMenuTrigger } from '@/components/ui/dropdown-menu'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select'
import { Skeleton } from '@/components/ui/skeleton'
import { ApiError } from '@/lib/api/errors'
import {
  ENTRIES_KEY,
  useDeck,
  useDeleteEntry,
  useEntries,
  useRestoreEntry,
  type Entry,
  type EntrySort,
} from './api'
import { DeckFormDialog } from './DeckFormDialog'
import { DeleteDeckDialog } from './DeleteDeckDialog'
import { EntryFormDialog } from './EntryFormDialog'
import { EntryList } from './EntryList'
import { useDebouncedValue } from './use-debounced-value'
import { entryMenuTrigger, useReturnFocus } from './use-return-focus'

const SEARCH_DEBOUNCE_MS = 300
const UNDO_MS = 5000
const DECK_GONE_MESSAGE = 'Bộ từ không còn tồn tại'
/** Cùng id → sonner chỉ hiện một thông báo dù nhiều nơi cùng phát hiện bộ đã mất. */
const DECK_GONE_TOAST = 'deck-gone'

const SORTS: { value: EntrySort; label: string }[] = [
  { value: 'newest', label: 'Mới nhất' },
  { value: 'oldest', label: 'Cũ nhất' },
  { value: 'az', label: 'A → Z' },
  { value: 'hardest', label: 'Hay sai' },
]
const isSort = (value: string | null): value is EntrySort => SORTS.some((s) => s.value === value)
const isNotFound = (error: unknown) => error instanceof ApiError && error.status === 404

export function DeckDetailPage() {
  const { deckId = '' } = useParams()
  const navigate = useNavigate()
  const client = useQueryClient()
  const [params, setParams] = useSearchParams()
  const q = params.get('q') ?? ''
  const sortParam = params.get('sort')
  const sort: EntrySort = isSort(sortParam) ? sortParam : 'newest'

  const deckQuery = useDeck(deckId)
  const entriesQuery = useEntries({ deckId, q, sort })
  const remove = useDeleteEntry()
  const restore = useRestoreEntry()

  const [entryFormOpen, setEntryFormOpen] = useState(false)
  const [editingEntry, setEditingEntry] = useState<Entry | undefined>()
  const [deckFormOpen, setDeckFormOpen] = useState(false)
  const [deletingDeck, setDeletingDeck] = useState(false)

  const headingRef = useRef<HTMLHeadingElement>(null)
  const addMenuRef = useRef<HTMLButtonElement>(null)
  const deckMenuRef = useRef<HTMLButtonElement>(null)
  const { remember, onCloseAutoFocus } = useReturnFocus(headingRef)

  // Bộ đã bị xóa (tab khác / bấm xóa hai lần / thêm hoặc hoàn tác bị 404): về danh sách, báo đúng một lần.
  const leaving = useRef(false)
  const leaveGoneDeck = useCallback(() => {
    if (leaving.current) return
    leaving.current = true
    toast.error(DECK_GONE_MESSAGE, { id: DECK_GONE_TOAST })
    navigate('/decks', { replace: true })
  }, [navigate])
  const gone = isNotFound(deckQuery.error) || isNotFound(entriesQuery.error)
  useEffect(() => {
    if (gone) leaveGoneDeck()
  }, [gone, leaveGoneDeck])

  const [search, setSearch] = useState(q)
  const debouncedSearch = useDebouncedValue(search.trim(), SEARCH_DEBOUNCE_MS)
  useEffect(() => {
    if (debouncedSearch === (params.get('q') ?? '')) return
    setParams(
      (prev) => {
        const next = new URLSearchParams(prev)
        if (debouncedSearch) next.set('q', debouncedSearch)
        else next.delete('q')
        return next
      },
      { replace: true },
    )
  }, [debouncedSearch, params, setParams])

  function changeSort(value: string) {
    setParams(
      (prev) => {
        const next = new URLSearchParams(prev)
        if (value === 'newest') next.delete('sort')
        else next.set('sort', value)
        return next
      },
      { replace: true },
    )
  }

  /** {@code opener}: nút cần nhận lại focus khi hộp thoại đóng. */
  function openEntryForm(entry: Entry | undefined, opener: HTMLElement | null) {
    remember(opener)
    setEditingEntry(entry)
    setEntryFormOpen(true)
  }

  async function deleteEntry(entry: Entry, list: Entry[]) {
    // Sau khi xóa: focus nút ⋯ của dòng kế tiếp (hết dòng thì dòng trước, không còn thì tiêu đề).
    const index = list.findIndex((e) => e.id === entry.id)
    const neighbour = list[index + 1] ?? list[index - 1]
    try {
      await remove.mutateAsync(entry.id)
      setTimeout(() => (entryMenuTrigger(neighbour?.id ?? '') ?? headingRef.current)?.focus())
    } catch (err) {
      // 404: từ đã bị xóa ở nơi khác → chỉ cần làm mới danh sách.
      if (isNotFound(err)) await client.invalidateQueries({ queryKey: ENTRIES_KEY })
      else toast.error(err instanceof ApiError ? err.message : 'Không xóa được từ')
      return
    }
    toast('Đã xóa từ', {
      duration: UNDO_MS,
      action: { label: 'Hoàn tác', onClick: () => void restoreEntry(entry) },
    })
  }

  async function restoreEntry(entry: Entry) {
    try {
      await restore.mutateAsync(entry)
      toast.success('Đã khôi phục từ')
    } catch (err) {
      if (err instanceof ApiError && err.status === 409) toast.error('Từ này đã được khôi phục')
      else if (isNotFound(err)) leaveGoneDeck()
      else toast.error(err instanceof ApiError ? err.message : 'Không khôi phục được từ')
    }
  }

  const deck = deckQuery.data
  if (!deck) {
    return (
      <>
        <PageHeader title="Bộ từ" />
        {deckQuery.isError && !gone ? (
          <RetryAlert message="Không tải được bộ từ." onRetry={() => void deckQuery.refetch()} />
        ) : (
          <div className="space-y-3" aria-busy="true" aria-label="Đang tải bộ từ">
            {[0, 1, 2].map((i) => (
              <Skeleton key={i} className="h-16 w-full" />
            ))}
          </div>
        )}
      </>
    )
  }

  const entries = entriesQuery.data?.pages.flatMap((page) => page.items) ?? []

  return (
    <>
      <PageHeader title={`${deck.name} · ${deck.entryCount} từ`} headingRef={headingRef}>
        <div className="flex flex-wrap items-center gap-2">
          <Button variant="outline" className="h-11" asChild>
            <Link to={`/practice?deck=${deck.id}`}>Luyện tập</Link>
          </Button>
          <DropdownMenu>
            <DropdownMenuTrigger asChild>
              <Button ref={addMenuRef} className="h-11">
                + Thêm từ
              </Button>
            </DropdownMenuTrigger>
            <DropdownMenuContent align="end">
              <DropdownMenuItem className="min-h-11" onClick={() => openEntryForm(undefined, addMenuRef.current)}>
                Thêm một từ
              </DropdownMenuItem>
              <DropdownMenuItem className="min-h-11" asChild>
                <Link to={`/decks/${deck.id}/import`}>Dán nhiều từ</Link>
              </DropdownMenuItem>
            </DropdownMenuContent>
          </DropdownMenu>
          <DropdownMenu>
            <DropdownMenuTrigger asChild>
              <Button ref={deckMenuRef} variant="ghost" size="icon" className="size-11" aria-label="Tùy chọn bộ từ">
                <MoreHorizontal aria-hidden="true" />
              </Button>
            </DropdownMenuTrigger>
            <DropdownMenuContent align="end">
              <DropdownMenuItem
                className="min-h-11"
                onClick={() => {
                  remember(deckMenuRef.current)
                  setDeckFormOpen(true)
                }}
              >
                Sửa
              </DropdownMenuItem>
              <DropdownMenuItem
                className="min-h-11"
                variant="destructive"
                onClick={() => {
                  remember(deckMenuRef.current)
                  setDeletingDeck(true)
                }}
              >
                Xóa
              </DropdownMenuItem>
            </DropdownMenuContent>
          </DropdownMenu>
        </div>
      </PageHeader>

      <Toolbar search={search} onSearch={setSearch} sort={sort} onSort={changeSort} />

      {entriesQuery.isPending ? (
        <div className="space-y-3" aria-busy="true" aria-label="Đang tải danh sách từ">
          {[0, 1, 2].map((i) => (
            <Skeleton key={i} className="h-14 w-full" />
          ))}
        </div>
      ) : entriesQuery.isError ? (
        gone ? null : (
          <RetryAlert message="Không tải được danh sách từ." onRetry={() => void entriesQuery.refetch()} />
        )
      ) : entries.length === 0 ? (
        q ? (
          <p className="py-12 text-center text-muted-foreground">Không có từ nào khớp “{q}”</p>
        ) : (
          <div className="flex flex-col items-center gap-4 rounded-xl border border-dashed py-16 text-center">
            <p className="text-muted-foreground">Bộ từ này chưa có từ nào</p>
            <Button className="h-11" onClick={(event) => openEntryForm(undefined, event.currentTarget)}>
              Thêm từ đầu tiên
            </Button>
          </div>
        )
      ) : (
        <EntryList
          entries={entries}
          hasMore={entriesQuery.hasNextPage}
          loadingMore={entriesQuery.isFetchingNextPage}
          onLoadMore={() => void entriesQuery.fetchNextPage()}
          onEdit={(entry) => openEntryForm(entry, entryMenuTrigger(entry.id))}
          onDelete={(entry) => void deleteEntry(entry, entries)}
        />
      )}

      <EntryFormDialog
        open={entryFormOpen}
        onOpenChange={setEntryFormOpen}
        deckId={deck.id}
        entry={editingEntry}
        onDeckGone={leaveGoneDeck}
        onCloseAutoFocus={onCloseAutoFocus}
      />
      <DeckFormDialog
        open={deckFormOpen}
        onOpenChange={setDeckFormOpen}
        deck={deck}
        onCloseAutoFocus={onCloseAutoFocus}
      />
      <DeleteDeckDialog
        deck={deletingDeck ? deck : null}
        onClose={() => setDeletingDeck(false)}
        onCloseAutoFocus={onCloseAutoFocus}
        onDeleted={() => {
          // Tự xóa: không báo "không còn tồn tại" khi truy vấn của bộ trả 404.
          leaving.current = true
          navigate('/decks', { replace: true })
        }}
      />
    </>
  )
}

interface ToolbarProps {
  search: string
  onSearch: (value: string) => void
  sort: EntrySort
  onSort: (value: string) => void
}

function Toolbar({ search, onSearch, sort, onSort }: ToolbarProps) {
  const searchId = useId()
  const sortId = useId()
  return (
    <div className="mb-4 flex flex-col gap-3 sm:flex-row sm:items-end">
      <div className="flex-1 space-y-1.5">
        <Label htmlFor={searchId}>Tìm kiếm</Label>
        <div className="relative">
          <Search
            className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-muted-foreground"
            aria-hidden="true"
          />
          <Input
            id={searchId}
            type="search"
            className="h-11 pl-9"
            placeholder="Tìm trong bộ từ…"
            autoComplete="off"
            value={search}
            onChange={(e) => onSearch(e.target.value)}
          />
        </div>
      </div>
      <div className="space-y-1.5 sm:w-44">
        <Label htmlFor={sortId}>Sắp xếp</Label>
        <Select value={sort} onValueChange={onSort}>
          <SelectTrigger id={sortId} className="min-h-11 w-full">
            <SelectValue />
          </SelectTrigger>
          <SelectContent>
            {SORTS.map((s) => (
              <SelectItem key={s.value} value={s.value} className="min-h-11">
                {s.label}
              </SelectItem>
            ))}
          </SelectContent>
        </Select>
      </div>
    </div>
  )
}

function RetryAlert({ message, onRetry }: { message: string; onRetry: () => void }) {
  return (
    <Alert variant="destructive">
      <AlertDescription className="flex flex-wrap items-center justify-between gap-2">
        {message}
        <Button variant="outline" className="h-11" onClick={onRetry}>
          Thử lại
        </Button>
      </AlertDescription>
    </Alert>
  )
}
