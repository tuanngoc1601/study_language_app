import { useQueryClient } from '@tanstack/react-query'
import { toast } from 'sonner'
import {
  AlertDialog,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
} from '@/components/ui/alert-dialog'
import { Button } from '@/components/ui/button'
import { ApiError } from '@/lib/api/errors'
import { DECKS_KEY, useDeleteDeck, type Deck } from './api'

interface Props {
  deck: Deck | null
  onClose: () => void
  /** Gọi sau khi xóa xong (kể cả khi bộ đã bị xóa ở nơi khác). */
  onDeleted?: () => void
  /** Khi đóng: tự đặt focus (vd. về nút ⋯ đã mở menu). */
  onCloseAutoFocus?: (event: Event) => void
}

export function DeleteDeckDialog({ deck, onClose, onDeleted, onCloseAutoFocus }: Props) {
  const remove = useDeleteDeck()
  const client = useQueryClient()

  async function confirm() {
    if (!deck) return
    try {
      await remove.mutateAsync(deck.id)
    } catch (err) {
      // 404: bộ đã bị xóa ở nơi khác → mục tiêu đã đạt.
      if (!(err instanceof ApiError && err.status === 404)) {
        toast.error(err instanceof ApiError ? err.message : 'Không xóa được bộ từ')
        return
      }
      await client.invalidateQueries({ queryKey: DECKS_KEY, exact: true })
    }
    toast.success('Đã xóa bộ từ')
    onClose()
    onDeleted?.()
  }

  return (
    <AlertDialog open={deck !== null} onOpenChange={(open) => !open && onClose()}>
      <AlertDialogContent onCloseAutoFocus={onCloseAutoFocus}>
        <AlertDialogHeader>
          <AlertDialogTitle>Xóa bộ từ “{deck?.name}”?</AlertDialogTitle>
          <AlertDialogDescription>
            {deck?.entryCount} từ trong bộ cũng sẽ bị xóa. Không thể hoàn tác.
          </AlertDialogDescription>
        </AlertDialogHeader>
        <AlertDialogFooter>
          <Button variant="outline" className="h-11" onClick={onClose}>
            Hủy
          </Button>
          <Button variant="destructive" className="h-11" disabled={remove.isPending} onClick={() => void confirm()}>
            Xóa bộ từ
          </Button>
        </AlertDialogFooter>
      </AlertDialogContent>
    </AlertDialog>
  )
}
