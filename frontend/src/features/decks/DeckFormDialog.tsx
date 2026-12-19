import { zodResolver } from '@hookform/resolvers/zod'
import { useId } from 'react'
import { useForm } from 'react-hook-form'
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
import { Textarea } from '@/components/ui/textarea'
import { TextField } from '@/features/auth/fields'
import { ApiError } from '@/lib/api/errors'
import { useCreateDeck, useUpdateDeck, type Deck } from './api'

const deckSchema = z.object({
  name: z.string().trim().min(1, 'Tên bộ từ cần 1–60 ký tự').max(60, 'Tên bộ từ cần 1–60 ký tự'),
  description: z.string().trim().max(300, 'Mô tả tối đa 300 ký tự'),
})
type DeckValues = z.infer<typeof deckSchema>

interface Props {
  open: boolean
  onOpenChange: (open: boolean) => void
  /** Có giá trị: sửa bộ từ này; không: tạo mới. */
  deck?: Deck
  /** Khi đóng: tự đặt focus (vd. về nút ⋯ đã mở menu). */
  onCloseAutoFocus?: (event: Event) => void
}

export function DeckFormDialog({ open, onOpenChange, deck, onCloseAutoFocus }: Props) {
  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent onCloseAutoFocus={onCloseAutoFocus}>
        {/* Mount lại form mỗi lần mở để giá trị và lỗi luôn mới. */}
        {open && <DeckForm deck={deck} onDone={() => onOpenChange(false)} />}
      </DialogContent>
    </Dialog>
  )
}

function DeckForm({ deck, onDone }: { deck?: Deck; onDone: () => void }) {
  const descId = useId()
  const create = useCreateDeck()
  const update = useUpdateDeck()
  const form = useForm<DeckValues>({
    resolver: zodResolver(deckSchema),
    defaultValues: { name: deck?.name ?? '', description: deck?.description ?? '' },
  })
  const { errors, isSubmitting } = form.formState

  async function onSubmit(values: DeckValues) {
    try {
      if (deck) await update.mutateAsync({ id: deck.id, ...values })
      else await create.mutateAsync(values)
      toast.success(deck ? 'Đã lưu thay đổi' : 'Đã tạo bộ từ')
      onDone()
    } catch (err) {
      if (!(err instanceof ApiError)) {
        toast.error('Không lưu được. Vui lòng thử lại.')
        return
      }
      if (err.code === 'DECK_NAME_TAKEN') {
        form.setError('name', { message: err.message })
        return
      }
      const fields = Object.entries(err.fieldErrors).filter(([f]) => f === 'name' || f === 'description')
      if (fields.length === 0) toast.error(err.message)
      for (const [field, message] of fields) form.setError(field as keyof DeckValues, { message })
    }
  }

  return (
    <form onSubmit={form.handleSubmit(onSubmit)} noValidate className="space-y-4">
      <DialogHeader>
        <DialogTitle>{deck ? 'Sửa bộ từ' : 'Bộ từ mới'}</DialogTitle>
        <DialogDescription>
          {deck ? 'Đổi tên hoặc mô tả của bộ từ.' : 'Đặt tên cho bộ từ để gom các từ cùng chủ đề.'}
        </DialogDescription>
      </DialogHeader>
      <TextField label="Tên bộ từ" autoFocus autoComplete="off" error={errors.name?.message} {...form.register('name')} />
      <div className="space-y-1.5">
        <Label htmlFor={descId}>Mô tả (không bắt buộc)</Label>
        <Textarea
          id={descId}
          rows={3}
          aria-invalid={errors.description ? true : undefined}
          aria-describedby={errors.description ? `${descId}-error` : undefined}
          {...form.register('description')}
        />
        {errors.description && (
          <p id={`${descId}-error`} role="alert" className="text-sm text-destructive">
            {errors.description.message}
          </p>
        )}
      </div>
      <DialogFooter>
        <Button type="button" variant="outline" className="h-11" onClick={onDone}>
          Hủy
        </Button>
        <Button type="submit" className="h-11" disabled={isSubmitting}>
          {deck ? 'Lưu thay đổi' : 'Tạo bộ từ'}
        </Button>
      </DialogFooter>
    </form>
  )
}
