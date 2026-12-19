import { MoreHorizontal } from 'lucide-react'
import { useState } from 'react'
import { Link } from 'react-router'
import { PageHeader } from '@/app/layout/PageHeader'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Card } from '@/components/ui/card'
import { DropdownMenu, DropdownMenuContent, DropdownMenuItem, DropdownMenuTrigger } from '@/components/ui/dropdown-menu'
import { Skeleton } from '@/components/ui/skeleton'
import { useDecks, type Deck } from './api'
import { DeckFormDialog } from './DeckFormDialog'
import { DeleteDeckDialog } from './DeleteDeckDialog'
import { useReturnFocus } from './use-return-focus'

export function DecksPage() {
  const { data: decks, isPending, isError, refetch } = useDecks()
  const [formOpen, setFormOpen] = useState(false)
  const [editing, setEditing] = useState<Deck | undefined>()
  const [deleting, setDeleting] = useState<Deck | null>(null)
  const { remember, onCloseAutoFocus } = useReturnFocus()
  const menuTrigger = (deck: Deck) => document.querySelector<HTMLElement>(`[data-deck-menu="${deck.id}"]`)

  function openForm(deck?: Deck) {
    setEditing(deck)
    setFormOpen(true)
  }

  return (
    <>
      <PageHeader title="Bộ từ">
        <Button className="h-11" onClick={() => openForm()}>+ Bộ từ mới</Button>
      </PageHeader>

      {isPending ? (
        <div className="space-y-3" aria-busy="true" aria-label="Đang tải bộ từ">
          {[0, 1, 2].map((i) => (
            <Skeleton key={i} className="h-16 w-full" />
          ))}
        </div>
      ) : isError ? (
        <Alert variant="destructive">
          <AlertDescription className="flex flex-wrap items-center justify-between gap-2">
            Không tải được danh sách bộ từ.
            <Button variant="outline" className="h-11" onClick={() => void refetch()}>
              Thử lại
            </Button>
          </AlertDescription>
        </Alert>
      ) : decks.length === 0 ? (
        <div className="flex flex-col items-center gap-4 rounded-xl border border-dashed py-16 text-center">
          <p className="text-muted-foreground">Bạn chưa có bộ từ nào</p>
          <Button className="h-11" onClick={() => openForm()}>Tạo bộ từ đầu tiên</Button>
        </div>
      ) : (
        <ul className="space-y-3">
          {decks.map((deck) => (
            <li key={deck.id}>
              <Card className="flex-row items-center gap-3 px-4 py-3">
                <div className="min-w-0 flex-1">
                  <Link
                    to={`/decks/${deck.id}`}
                    className="block truncate font-medium hover:underline focus-visible:underline"
                  >
                    {deck.name}
                  </Link>
                  <p className="text-sm text-muted-foreground">{deck.entryCount} từ</p>
                </div>
                <Button variant="outline" className="h-11" asChild>
                  <Link to={`/practice?deck=${deck.id}`}>Luyện</Link>
                </Button>
                <DropdownMenu>
                  <DropdownMenuTrigger asChild>
                    <Button
                      variant="ghost"
                      size="icon"
                      className="size-11"
                      aria-label={`Tùy chọn bộ từ ${deck.name}`}
                      data-deck-menu={deck.id}
                    >
                      <MoreHorizontal aria-hidden="true" />
                    </Button>
                  </DropdownMenuTrigger>
                  <DropdownMenuContent align="end">
                    <DropdownMenuItem
                      className="min-h-11"
                      onClick={() => {
                        remember(menuTrigger(deck))
                        openForm(deck)
                      }}
                    >
                      Sửa
                    </DropdownMenuItem>
                    <DropdownMenuItem
                      className="min-h-11"
                      variant="destructive"
                      onClick={() => {
                        remember(menuTrigger(deck))
                        setDeleting(deck)
                      }}
                    >
                      Xóa
                    </DropdownMenuItem>
                  </DropdownMenuContent>
                </DropdownMenu>
              </Card>
            </li>
          ))}
        </ul>
      )}

      <DeckFormDialog open={formOpen} onOpenChange={setFormOpen} deck={editing} onCloseAutoFocus={onCloseAutoFocus} />
      <DeleteDeckDialog deck={deleting} onClose={() => setDeleting(null)} onCloseAutoFocus={onCloseAutoFocus} />
    </>
  )
}
