import { useQueryClient } from '@tanstack/react-query'
import { LogOut, Settings } from 'lucide-react'
import { Link, useNavigate } from 'react-router'
import { toast } from 'sonner'
import { Avatar, AvatarFallback } from '@/components/ui/avatar'
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from '@/components/ui/dropdown-menu'
import { ME_KEY, useMe } from '@/features/auth/use-me'
import { api } from '@/lib/api/client'
import { unwrap } from '@/lib/api/errors'

export function AccountMenu({ align = 'end' }: { align?: 'start' | 'end' }) {
  const me = useMe()
  const queryClient = useQueryClient()
  const navigate = useNavigate()
  const initial = me.data?.displayName.trim().charAt(0).toLocaleUpperCase('vi') || 'R'

  async function logout() {
    try {
      await unwrap(await api.POST('/api/v1/auth/logout'))
    } catch (error) {
      toast.error(error instanceof Error ? error.message : 'Không đăng xuất được')
      return
    }
    // Đánh dấu đã đăng xuất trước để trang /login không đẩy ngược về trang cũ, rồi mới chuyển trang và xóa cache
    // (xóa trước khi chuyển thì RequireAuth tải lại /me của trang cũ).
    queryClient.setQueryData(ME_KEY, null)
    await navigate('/login', { replace: true })
    queryClient.clear()
  }

  return (
    <DropdownMenu>
      <DropdownMenuTrigger
        aria-label="Tài khoản"
        className="flex size-11 items-center justify-center rounded-full"
      >
        <Avatar>
          <AvatarFallback>{initial}</AvatarFallback>
        </Avatar>
      </DropdownMenuTrigger>
      <DropdownMenuContent align={align} className="w-48">
        <DropdownMenuItem asChild>
          <Link to="/settings">
            <Settings aria-hidden="true" />
            Cài đặt
          </Link>
        </DropdownMenuItem>
        <DropdownMenuSeparator />
        <DropdownMenuItem onSelect={() => void logout()}>
          <LogOut aria-hidden="true" />
          Đăng xuất
        </DropdownMenuItem>
      </DropdownMenuContent>
    </DropdownMenu>
  )
}
