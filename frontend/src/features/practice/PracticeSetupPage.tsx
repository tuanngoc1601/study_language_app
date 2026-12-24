import { useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router'
import { PageHeader } from '@/app/layout/PageHeader'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Skeleton } from '@/components/ui/skeleton'
import { cn } from '@/lib/utils'
import { useDecks, type Deck } from '@/features/decks/api'
import { useCandidateCount, useCreateSession, type PracticeDirection, type PracticeLimit, type PracticeScope } from './api'
import { loadSetup, saveSetup, type PracticeSetup } from './setup'

const SCOPES: { value: PracticeScope; label: string }[] = [
  { value: 'all', label: 'Tất cả' },
  { value: 'today', label: 'Hôm nay' },
  { value: 'week', label: '7 ngày' },
  { value: 'hard', label: 'Hay sai' },
]
const DIRECTIONS: { value: PracticeDirection; label: string }[] = [
  { value: 'vi-en', label: 'Việt → Anh' },
  { value: 'en-vi', label: 'Anh → Việt' },
  { value: 'mix', label: 'Trộn' },
]
const LIMITS: { value: PracticeLimit; label: string }[] = [
  { value: 5, label: '5' },
  { value: 10, label: '10' },
  { value: 20, label: '20' },
  { value: null, label: 'Tất cả' },
]

const chipClass = cn(
  'flex min-h-11 cursor-pointer items-center rounded-lg border bg-background px-4 text-sm font-medium transition-colors',
  'hover:bg-muted peer-checked:border-primary peer-checked:bg-primary peer-checked:text-primary-foreground',
  'peer-focus-visible:ring-3 peer-focus-visible:ring-ring/50',
)

function initialSetup(decks: Deck[], deckParam: string | null): PracticeSetup {
  const saved = loadSetup()
  const ids = new Set(decks.map((d) => d.id))
  let deckIds: string[]
  if (deckParam && ids.has(deckParam)) deckIds = [deckParam]
  else deckIds = saved.deckIds.filter((id) => ids.has(id))
  if (deckIds.length === 0) deckIds = decks.map((d) => d.id)
  return { ...saved, deckIds }
}

function SetupForm({ decks }: { decks: Deck[] }) {
  const [params] = useSearchParams()
  const navigate = useNavigate()
  const [setup, setSetup] = useState(() => initialSetup(decks, params.get('deck')))
  const count = useCandidateCount({ deckIds: setup.deckIds, scope: setup.scope })
  const create = useCreateSession()

  const noDecks = setup.deckIds.length === 0
  const noMatch = !noDecks && count.data === 0
  const reason = noDecks ? 'Chọn ít nhất một bộ từ' : noMatch ? 'Không có từ phù hợp với lựa chọn này' : null
  const disabled = reason !== null || create.isPending

  function toggleDeck(id: string, checked: boolean) {
    setSetup((s) => ({ ...s, deckIds: checked ? [...s.deckIds, id] : s.deckIds.filter((d) => d !== id) }))
  }

  async function start() {
    saveSetup(setup)
    const state = await create.mutateAsync(setup)
    if (state.id) void navigate(`/practice/${state.id}`)
  }

  return (
    <form
      className="space-y-6"
      onSubmit={(e) => {
        e.preventDefault()
        if (!disabled) void start().catch(() => undefined)
      }}
    >
      <fieldset className="space-y-2">
        <legend className="mb-2 text-sm font-medium">Bộ từ</legend>
        <div className="flex flex-wrap gap-2">
          {decks.map((deck) => (
            <div key={deck.id}>
              <input
                id={`deck-${deck.id}`}
                type="checkbox"
                className="peer sr-only"
                checked={setup.deckIds.includes(deck.id)}
                onChange={(e) => toggleDeck(deck.id, e.target.checked)}
              />
              <label htmlFor={`deck-${deck.id}`} className={chipClass}>
                {deck.name} · {deck.entryCount} từ
              </label>
            </div>
          ))}
        </div>
      </fieldset>

      <RadioGroup
        legend="Phạm vi"
        name="scope"
        options={SCOPES}
        value={setup.scope}
        onChange={(scope) => setSetup((s) => ({ ...s, scope }))}
      />
      <RadioGroup
        legend="Chiều hỏi"
        name="direction"
        options={DIRECTIONS}
        value={setup.direction}
        onChange={(direction) => setSetup((s) => ({ ...s, direction }))}
      />
      <RadioGroup
        legend="Số câu"
        name="limit"
        options={LIMITS}
        value={setup.limit}
        onChange={(limit) => setSetup((s) => ({ ...s, limit }))}
      />

      <p aria-live="polite" className="min-h-5 text-sm text-muted-foreground">
        {!noDecks && count.data !== undefined ? `Có ${count.data} từ phù hợp` : null}
      </p>

      {create.isError && (
        <Alert variant="destructive">
          <AlertDescription>{create.error.message}</AlertDescription>
        </Alert>
      )}

      <div className="space-y-2">
        <Button
          type="submit"
          className="h-11 w-full"
          disabled={disabled}
          aria-describedby={reason ? 'start-reason' : undefined}
        >
          {create.isPending ? 'Đang tạo…' : 'Bắt đầu'}
        </Button>
        {reason && (
          <p id="start-reason" className="text-sm text-muted-foreground">
            {reason}
          </p>
        )}
      </div>
    </form>
  )
}

function RadioGroup<T extends string | number | null>({
  legend,
  name,
  options,
  value,
  onChange,
}: {
  legend: string
  name: string
  options: { value: T; label: string }[]
  value: T
  onChange: (value: T) => void
}) {
  return (
    <fieldset className="space-y-2">
      <legend className="mb-2 text-sm font-medium">{legend}</legend>
      <div className="flex flex-wrap gap-2">
        {options.map((o) => {
          const id = `${name}-${String(o.value)}`
          return (
            <div key={id}>
              <input
                id={id}
                type="radio"
                name={name}
                className="peer sr-only"
                checked={o.value === value}
                onChange={() => onChange(o.value)}
              />
              <label htmlFor={id} className={chipClass}>
                {o.label}
              </label>
            </div>
          )
        })}
      </div>
    </fieldset>
  )
}

export function PracticeSetupPage() {
  const { data: decks, isPending, isError, refetch } = useDecks()
  return (
    <>
      <PageHeader title="Luyện tập" />
      {isPending ? (
        <div className="space-y-3" aria-busy="true" aria-label="Đang tải bộ từ">
          {[0, 1, 2].map((i) => (
            <Skeleton key={i} className="h-11 w-full" />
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
          <p className="text-muted-foreground">Bạn chưa có bộ từ nào để luyện</p>
          <Button className="h-11" asChild>
            <Link to="/decks">Tạo bộ từ</Link>
          </Button>
        </div>
      ) : (
        <SetupForm decks={decks} />
      )}
    </>
  )
}
