import { Navigate, Outlet, useSearchParams } from 'react-router'
import { safeNext } from './safe-next'
import { useMe } from './use-me'

/** Đã đăng nhập mà mở /login hoặc /register → chuyển đi (mặc định về /). */
export function RedirectIfAuthed() {
  const me = useMe()
  const [params] = useSearchParams()
  if (me.data) return <Navigate to={safeNext(params.get('next'))} replace />
  return <Outlet />
}
