import { useCallback, useEffect, useState } from 'react'

/** Đếm ngược `seconds` giây sau khi gọi `start()`; `remaining` = 0 khi sẵn sàng. */
export function useCooldown(seconds: number): { remaining: number; start: () => void } {
  const [remaining, setRemaining] = useState(0)

  useEffect(() => {
    if (remaining <= 0) return
    const id = setTimeout(() => setRemaining((r) => r - 1), 1000)
    return () => clearTimeout(id)
  }, [remaining])

  const start = useCallback(() => setRemaining(seconds), [seconds])
  return { remaining, start }
}
