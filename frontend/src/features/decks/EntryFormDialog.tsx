import { zodResolver } from '@hookform/resolvers/zod'
import { useId } from 'react'
import { Controller, useForm, useWatch, type Control } from 'react-hook-form'
import { toast } from 'sonner'
import { z } from 'zod'
import { Button } from '@/components/ui/button'
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from '@/components/ui/dialog'
import { Label } from '@/components/ui/label'
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select'
import { Textarea } from '@/components/ui/textarea'
import { TextField } from '@/features/auth/fields'
import { ApiError } from '@/lib/api/errors'
import { hasAnswer, splitAnswers } from '@/lib/text'
import { answerLimitError } from './answers'
import { useCreateEntry, useDecks, useUpdateEntry, type Entry } from './api'
import { DuplicateWarning } from './DuplicateWarning'

const ANSWERS_HINT = 'Nhiều đáp án ngăn bằng dấu ;'

/** Cùng luật với backend: có đáp án chấm được, ≤ 20 đáp án (sau khi bỏ trùng), mỗi đáp án ≤ 200 ký tự. */
const answersField = (emptyMessage: string) =>
  z.string().superRefine((value, ctx) => {
    const answers = splitAnswers(value)
    const message = hasAnswer(answers) ? answerLimitError(answers) : emptyMessage
    if (message) ctx.addIssue({ code: 'custom', message })
  })

const entrySchema = z.object({
  en: answersField('Cần ít nhất một đáp án tiếng Anh'),
  vi: answersField('Cần ít nhất một nghĩa tiếng Việt'),
  note: z.string().trim().max(1000, 'Ghi chú tối đa 1000 ký tự'),
  deckId: z.string(),
})
type EntryValues = z.infer<typeof entrySchema>
const FIELDS: (keyof EntryValues)[] = ['en', 'vi', 'note', 'deckId']

interface Props {
  open: boolean
  onOpenChange: (open: boolean) => void
  /** Bộ đang mở: từ mới được thêm vào đây. */
  deckId: string
  /** Có giá trị: sửa từ này (kể cả chuyển bộ); không: thêm liên tục. */
  entry?: Entry
  /** Thêm từ bị 404: bộ đã bị xóa ở nơi khác. */
  onDeckGone?: () => void
  /** Khi đóng: tự đặt focus (vd. về nút ⋯ đã mở menu). */
  onCloseAutoFocus?: (event: Event) => void
}

export function EntryFormDialog({ open, onOpenChange, deckId, entry, onDeckGone, onCloseAutoFocus }: Props) {
  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent onCloseAutoFocus={onCloseAutoFocus}>
        {/* Mount lại form mỗi lần mở để giá trị và lỗi luôn mới. */}
        {open && (
          <EntryForm deckId={deckId} entry={entry} onDone={() => onOpenChange(false)} onDeckGone={onDeckGone} />
        )}
      </DialogContent>
    </Dialog>
  )
}

interface EntryFormProps {
  deckId: string
  entry?: Entry
  onDone: () => void
  onDeckGone?: () => void
}

function EntryForm({ deckId, entry, onDone, onDeckGone }: EntryFormProps) {
  const noteId = useId()
  const create = useCreateEntry()
  const update = useUpdateEntry()
  const empty: EntryValues = { en: '', vi: '', note: '', deckId }
  const form = useForm<EntryValues>({
    resolver: zodResolver(entrySchema),
    defaultValues: entry
      ? { en: entry.en.join('; '), vi: entry.vi.join('; '), note: entry.note ?? '', deckId: entry.deckId }
      : empty,
  })
  const { errors, isSubmitting } = form.formState
  const en = useWatch({ control: form.control, name: 'en' })

  async function onSubmit(values: EntryValues) {
    const answers = { en: splitAnswers(values.en), vi: splitAnswers(values.vi) }
    try {
      if (entry) {
        // Gửi note '' để xóa ghi chú cũ.
        await update.mutateAsync({ id: entry.id, deckId: values.deckId, ...answers, note: values.note })
        toast.success('Đã lưu thay đổi')
        onDone()
      } else {
        await create.mutateAsync({ deckId, ...answers, ...(values.note ? { note: values.note } : {}) })
        toast.success('Đã thêm từ')
        form.reset(empty)
        // Đợi form render xong (nút gửi hết bị khóa) rồi mới đưa con trỏ về ô đầu.
        setTimeout(() => form.setFocus('en'))
      }
    } catch (err) {
      if (!(err instanceof ApiError)) {
        toast.error('Không lưu được. Vui lòng thử lại.')
        return
      }
      // Thêm mới chỉ 404 khi bộ đang mở đã bị xóa: để trang đưa người dùng về danh sách.
      if (!entry && err.status === 404 && onDeckGone) {
        onDeckGone()
        return
      }
      // "en[3]" → "en": lỗi từng đáp án hiện dưới ô của bên đó.
      const fields = Object.entries(err.fieldErrors)
        .map(([field, message]) => [field.split(/[[.]/)[0], message] as const)
        .filter((pair): pair is readonly [keyof EntryValues, string] => FIELDS.includes(pair[0] as keyof EntryValues))
      if (fields.length === 0) toast.error(err.message)
      for (const [field, message] of fields) form.setError(field, { message })
    }
  }

  return (
    <form onSubmit={form.handleSubmit(onSubmit)} noValidate className="space-y-4">
      <DialogHeader>
        <DialogTitle>{entry ? 'Sửa từ' : 'Thêm từ'}</DialogTitle>
        <DialogDescription>
          {entry ? 'Sửa đáp án, ghi chú hoặc chuyển từ sang bộ khác.' : 'Thêm xong, hộp thoại vẫn mở để bạn thêm tiếp.'}
        </DialogDescription>
      </DialogHeader>
      <TextField
        label="Tiếng Anh"
        autoFocus
        autoComplete="off"
        autoCapitalize="none"
        spellCheck={false}
        hint={ANSWERS_HINT}
        error={errors.en?.message}
        {...form.register('en')}
      />
      <DuplicateWarning en={en} excludeEntryId={entry?.id} />
      <TextField
        label="Tiếng Việt"
        autoComplete="off"
        hint={ANSWERS_HINT}
        error={errors.vi?.message}
        {...form.register('vi')}
      />
      <div className="space-y-1.5">
        <Label htmlFor={noteId}>Ghi chú</Label>
        <Textarea
          id={noteId}
          rows={2}
          aria-invalid={errors.note ? true : undefined}
          aria-describedby={errors.note ? `${noteId}-error` : undefined}
          {...form.register('note')}
        />
        {errors.note && (
          <p id={`${noteId}-error`} role="alert" className="text-sm text-destructive">
            {errors.note.message}
          </p>
        )}
      </div>
      {entry && <DeckSelect control={form.control} error={errors.deckId?.message} />}
      <DialogFooter>
        <Button type="button" variant="outline" className="h-11" onClick={onDone}>
          {entry ? 'Hủy' : 'Đóng'}
        </Button>
        <Button type="submit" className="h-11" disabled={isSubmitting}>
          {entry ? 'Lưu thay đổi' : 'Thêm từ'}
        </Button>
      </DialogFooter>
    </form>
  )
}

/** Chọn bộ từ để chuyển từ sang bộ khác (chỉ khi sửa). */
function DeckSelect({ control, error }: { control: Control<EntryValues>; error?: string }) {
  const id = useId()
  const { data: decks = [] } = useDecks()
  return (
    <div className="space-y-1.5">
      <Label htmlFor={id}>Bộ từ</Label>
      <Controller
        control={control}
        name="deckId"
        render={({ field }) => (
          <Select value={field.value} onValueChange={field.onChange}>
            <SelectTrigger
              id={id}
              ref={field.ref}
              onBlur={field.onBlur}
              className="min-h-11 w-full"
              aria-invalid={error ? true : undefined}
              aria-describedby={error ? `${id}-error` : undefined}
            >
              <SelectValue />
            </SelectTrigger>
            <SelectContent>
              {decks.map((deck) => (
                <SelectItem key={deck.id} value={deck.id} className="min-h-11">
                  {deck.name}
                </SelectItem>
              ))}
            </SelectContent>
          </Select>
        )}
      />
      {error && (
        <p id={`${id}-error`} role="alert" className="text-sm text-destructive">
          {error}
        </p>
      )}
    </div>
  )
}
