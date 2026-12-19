import type { ReactNode } from 'react'
import { Navigate, useLocation } from 'react-router'
import { useMe } from './use-me'

function PageSkeleton() {
  return (
    <div role="status" aria-label="Đang tải" className="min-h-dvh animate-pulse space-y-4 p-6">
      <div className="h-8 w-48 rounded-md bg-muted" />
      <div className="h-32 rounded-xl bg-muted" />
      <div className="h-32 rounded-xl bg-muted" />
    </div>
  )
}

export function RequireAuth({ children }: { children: ReactNode }) {
  const me = useMe()
  const { pathname, search } = useLocation()
  if (me.isPending) return <PageSkeleton />
  if (me.data == null) {
    return <Navigate to={'/login?next=' + encodeURIComponent(pathname + search)} replace />
  }
  return children
}
