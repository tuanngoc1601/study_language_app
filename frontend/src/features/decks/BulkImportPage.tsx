import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { useCallback, useEffect, useId, useMemo, useRef, useState } from 'react'
import { useBlocker, useNavigate, useParams } from 'react-router'
import { toast } from 'sonner'
import { PageHeader } from '@/app/layout/PageHeader'
import {
  AlertDialog,
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
} from '@/components/ui/alert-dialog'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Label } from '@/components/ui/label'
import { Skeleton } from '@/components/ui/skeleton'
import { Textarea } from '@/components/ui/textarea'
import { ApiError } from '@/lib/api/errors'
import { normalize } from '@/lib/text'
import { checkDuplicates, ENTRIES_KEY, useBulkCreate, useDeck } from './api'
import { MAX_BULK_ROWS, parseBulk, type BulkRow } from './bulk'
import { useDebouncedValue } from './use-debounced-value'

const PREVIEW_DEBOUNCE_MS = 300
/** Số đáp án tiếng Anh tối đa gửi đi kiểm tra trùng mỗi lần. */
const MAX_DUPLICATE_CHECK = 200
const DECK_GONE_MESSAGE = 'Bộ từ không còn tồn tại'
const DECK_GONE_TOAST = 'deck-gone'
const LIMIT_MESSAGE = `Mỗi lần thêm tối đa ${MAX_BULK_ROWS} từ`

const isNotFound = (error: unknown) => error instanceof ApiError && error.status === 404

/** "items[3].vi" → số dòng của phần tử thứ 3 đã gửi; mỗi dòng giữ lỗi đầu tiên. */
function itemErrorsByLine(error: ApiError, sent: BulkRow[]): Map<number, string> {
  const byLine = new Map<number, string>()
  for (const [field, message] of Object.entries(error.fieldErrors)) {
    const match = /^items\[(\d+)\]/.exec(field)
    const row = match ? sent[Number(match[1])] : undefined
    if (row && !byLine.has(row.line)) byLine.set(row.line, message)
  }
  return new Map([...byLine].sort(([a], [b]) => a - b))
}

export function BulkImportPage() {
  const { deckId = '' } = useParams()
  const navigate = useNavigate()
  const inputId = useId()
  const hintId = useId()
  const deckQuery = useDeck(deckId)
  const bulkCreate = useBulkCreate()

  const [text, setText] = useState('')
  const debounced = useDebouncedValue(text, PREVIEW_DEBOUNCE_MS)
  const settled = debounced === text
  // Lỗi máy chủ trả theo items[i] cho lần lưu trước, đã quy về số dòng; sửa văn bản là bỏ.
  const [serverErrors, setServerErrors] = useState<ReadonlyMap<number, string>>(new Map())
  const rows = useMemo(
    () => parseBulk(debounced).map((row) => (row.error ? row : { ...row, error: serverErrors.get(row.line) })),
    [debounced, serverErrors],
  )
  const validRows = rows.filter((row) => !row.error)
  const errorCount = rows.length - validRows.length

  // Đã lưu xong / bộ đã mất thì không chặn việc rời trang nữa.
  const saved = useRef(false)
  const blocker = useBlocker(() => !saved.current && text.trim() !== '')

  // Bộ đã bị xóa (tab khác): về danh sách, báo đúng một lần, không hỏi giữ văn bản (không còn chỗ để lưu).
  const leaving = useRef(false)
  const leaveGoneDeck = useCallback(() => {
    if (leaving.current) return
    leaving.current = true
    saved.current = true
    toast.error(DECK_GONE_MESSAGE, { id: DECK_GONE_TOAST })
    navigate('/decks', { replace: true })
  }, [navigate])
  const gone = isNotFound(deckQuery.error)
  useEffect(() => {
    if (gone) leaveGoneDeck()
  }, [gone, leaveGoneDeck])

  // Kiểm tra trùng một lần cho cả văn bản (tối đa MAX_DUPLICATE_CHECK đáp án đầu tiên).
  const answers = useMemo(() => {
    const unique = new Map<string, string>()
    for (const row of validRows) {
      for (const answer of row.en) {
        const key = normalize(answer)
        if (key && !unique.has(key)) unique.set(key, answer)
      }
    }
    return [...unique.values()].slice(0, MAX_DUPLICATE_CHECK)
  }, [validRows])
  const duplicatesQuery = useQuery({
    queryKey: [...ENTRIES_KEY, 'duplicates', 'bulk', answers],
    queryFn: () => checkDuplicates(answers),
    enabled: answers.length > 0,
    placeholderData: keepPreviousData,
  })
  const duplicateDeckByKey = useMemo(() => {
    const map = new Map<string, string>()
    for (const dup of duplicatesQuery.data ?? []) {
      for (const en of dup.en) if (!map.has(normalize(en))) map.set(normalize(en), dup.deckName)
    }
    return map
  }, [duplicatesQuery.data])

  const tooMany = validRows.length > MAX_BULK_ROWS
  const disabled = !settled || validRows.length === 0 || tooMany || bulkCreate.isPending
  const label =
    errorCount > 0
      ? `Lưu ${validRows.length} từ (bỏ ${errorCount} dòng lỗi)`
      : `Lưu ${validRows.length} từ`

  function save() {
    const sent = validRows
    bulkCreate.mutate(
      { deckId, items: sent.map((row) => ({ en: row.en, vi: row.vi })) },
      {
        onSuccess: ({ created }) => {
          saved.current = true
          toast.success(`Đã thêm ${created} từ`)
          navigate(`/decks/${deckId}`)
        },
        onError: (error) => {
          const lineErrors = error instanceof ApiError ? itemErrorsByLine(error, sent) : new Map<number, string>()
          if (isNotFound(error)) {
            leaveGoneDeck()
          } else if (lineErrors.size > 0) {
            setServerErrors(lineErrors)
            toast.error(`Dòng ${[...lineErrors.keys()].join(', ')} không hợp lệ`)
          } else {
            toast.error(error instanceof ApiError ? error.message : 'Không lưu được, thử lại sau')
          }
        },
      },
    )
  }

  if (deckQuery.isPending || gone) {
    return (
      <>
        <PageHeader title="Dán nhiều từ" />
        <Skeleton className="h-40 w-full" />
      </>
    )
  }
  if (deckQuery.isError) {
    return (
      <>
        <PageHeader title="Dán nhiều từ" />
        <p role="alert" className="text-sm text-destructive">
          Không tải được bộ từ
        </p>
      </>
    )
  }

  return (
    <>
      <PageHeader title={`Dán nhiều từ vào “${deckQuery.data.name}”`} />
      <div className="space-y-2">
        <Label htmlFor={inputId}>Mỗi dòng một từ: tiếng Anh = tiếng Việt</Label>
        <Textarea
          id={inputId}
          aria-describedby={hintId}
          value={text}
          onChange={(event) => {
            setText(event.target.value)
            if (serverErrors.size > 0) setServerErrors(new Map())
          }}
          className="min-h-48 font-mono"
          spellCheck={false}
        />
        <p id={hintId} className="text-sm text-muted-foreground">
          Ví dụ: <code>big; large = to; lớn</code>. Nhiều đáp án cách nhau bằng dấu chấm phẩy.
        </p>
      </div>

      {rows.length > 0 && (
        <div className="mt-6 overflow-x-auto rounded-lg border">
          <table className="w-full text-left text-sm">
            <thead className="bg-muted text-muted-foreground">
              <tr>
                <th scope="col" className="px-3 py-2 font-medium">Dòng</th>
                <th scope="col" className="px-3 py-2 font-medium">Tiếng Anh</th>
                <th scope="col" className="px-3 py-2 font-medium">Tiếng Việt</th>
                <th scope="col" className="px-3 py-2 font-medium">Trạng thái</th>
              </tr>
            </thead>
            <tbody>
              {rows.map((row) => {
                const dupDeck = row.error
                  ? undefined
                  : row.en.map((a) => duplicateDeckByKey.get(normalize(a))).find(Boolean)
                return (
                  <tr key={row.line} className={row.error ? 'bg-destructive/10 text-destructive' : 'border-t'}>
                    <td className="px-3 py-2 tabular-nums">{row.line}</td>
                    <td className="px-3 py-2">{row.error ? row.raw : row.en.join('; ')}</td>
                    <td className="px-3 py-2">{row.error ? '' : row.vi.join('; ')}</td>
                    <td className="px-3 py-2">
                      {row.error ? (
                        <span>{row.error}</span>
                      ) : dupDeck ? (
                        <Badge variant="outline" className="border-warning/40 bg-warning/10 text-warning">
                          {`Đã có trong “${dupDeck}”`}
                        </Badge>
                      ) : (
                        <span className="text-muted-foreground">Hợp lệ</span>
                      )}
                    </td>
                  </tr>
                )
              })}
            </tbody>
          </table>
        </div>
      )}

      {tooMany && (
        <p role="alert" className="mt-3 text-sm text-destructive">
          {LIMIT_MESSAGE}
        </p>
      )}
      <div className="mt-6">
        <Button className="h-11 px-5" disabled={disabled} onClick={save}>
          {label}
        </Button>
      </div>

      <AlertDialog open={blocker.state === 'blocked'}>
        <AlertDialogContent>
          <AlertDialogHeader>
            <AlertDialogTitle>Bỏ văn bản đang dán?</AlertDialogTitle>
            <AlertDialogDescription>Văn bản bạn đã dán chưa được lưu và sẽ mất nếu rời trang.</AlertDialogDescription>
          </AlertDialogHeader>
          <AlertDialogFooter>
            <AlertDialogCancel className="h-11" onClick={() => blocker.state === 'blocked' && blocker.reset()}>
              Ở lại
            </AlertDialogCancel>
            <AlertDialogAction className="h-11" onClick={() => blocker.state === 'blocked' && blocker.proceed()}>
              Bỏ đi
            </AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>
    </>
  )
}
