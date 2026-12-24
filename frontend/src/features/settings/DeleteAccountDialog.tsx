import { useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { useNavigate } from 'react-router'
import { toast } from 'sonner'
import { Alert, AlertDescription } from '@/components/ui/alert'
import {
  AlertDialog,
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
  AlertDialogTrigger,
} from '@/components/ui/alert-dialog'
import { Button } from '@/components/ui/button'
import { PasswordField, TextField } from '@/features/auth/fields'
import { ME_KEY, type Me } from '@/features/auth/use-me'
import { ApiError } from '@/lib/api/errors'
import { useDeleteAccount } from './api'

/** Vùng nguy hiểm: xóa tài khoản, phải gõ lại email (và mật khẩu nếu có). */
export function DeleteAccountDialog({ me }: { me: Me }) {
  const [open, setOpen] = useState(false)
  const [confirmEmail, setConfirmEmail] = useState('')
  const [password, setPassword] = useState('')
  const remove = useDeleteAccount()
  const queryClient = useQueryClient()
  const navigate = useNavigate()

  const emailMatches = confirmEmail.trim().toLowerCase() === me.email.toLowerCase()
  const ready = emailMatches && (!me.hasPassword || password.length > 0)
  const error = remove.error instanceof ApiError ? remove.error : null
  const showGeneral =
    error &&
    error.code !== 'WRONG_PASSWORD' &&
    !error.fieldErrors.confirmEmail &&
    !(me.hasPassword && error.fieldErrors.password)

  function onOpenChange(next: boolean) {
    // Đang gửi thì không đóng: đóng sẽ ngắt theo dõi và bỏ lỡ bước đăng xuất khi máy chủ đã xóa xong.
    if (!next && remove.isPending) return
    setOpen(next)
    if (!next) {
      setConfirmEmail('')
      setPassword('')
      remove.reset()
    }
  }

  function clearError() {
    if (remove.isError) remove.reset()
  }

  function submit() {
    remove.mutate(me.hasPassword ? { confirmEmail, password } : { confirmEmail }, {
      onSuccess: async () => {
        // Cùng thứ tự với đăng xuất: đánh dấu chưa đăng nhập, chuyển trang, rồi mới xóa cache.
        queryClient.setQueryData(ME_KEY, null)
        await navigate('/login', { replace: true })
        queryClient.clear()
        toast.success('Đã xóa tài khoản')
      },
      onError: (e) => {
        if (!(e instanceof ApiError)) toast.error(e.message)
      },
    })
  }

  return (
    <section aria-labelledby="settings-danger" className="space-y-4 rounded-lg border border-destructive p-4">
      <h2 id="settings-danger" className="text-lg font-semibold text-destructive">
        Xóa tài khoản
      </h2>
      <p className="text-sm text-muted-foreground">
        Xóa vĩnh viễn tài khoản cùng toàn bộ bộ từ, từ và lịch sử luyện tập.
      </p>
      <AlertDialog open={open} onOpenChange={onOpenChange}>
        <AlertDialogTrigger asChild>
          <Button variant="destructive" className="h-11">
            Xóa tài khoản
          </Button>
        </AlertDialogTrigger>
        <AlertDialogContent>
          <AlertDialogHeader>
            <AlertDialogTitle>Xóa tài khoản?</AlertDialogTitle>
            <AlertDialogDescription>
              Toàn bộ bộ từ, từ và lịch sử luyện tập sẽ bị xóa vĩnh viễn. Không thể hoàn tác.
            </AlertDialogDescription>
          </AlertDialogHeader>
          <div className="space-y-4">
            <TextField
              label={`Gõ ${me.email} để xác nhận`}
              autoComplete="off"
              value={confirmEmail}
              error={error?.fieldErrors.confirmEmail}
              onChange={(e) => {
                clearError()
                setConfirmEmail(e.target.value)
              }}
            />
            {me.hasPassword && (
              <PasswordField
                label="Mật khẩu"
                autoComplete="current-password"
                value={password}
                error={error?.code === 'WRONG_PASSWORD' ? error.message : error?.fieldErrors.password}
                onChange={(e) => {
                  clearError()
                  setPassword(e.target.value)
                }}
              />
            )}
            {showGeneral && (
              <Alert variant="destructive" role="alert">
                <AlertDescription>{error.message}</AlertDescription>
              </Alert>
            )}
          </div>
          <AlertDialogFooter>
            <AlertDialogCancel className="h-11" disabled={remove.isPending}>Hủy</AlertDialogCancel>
            <AlertDialogAction
              variant="destructive"
              className="h-11"
              disabled={!ready || remove.isPending}
              onClick={(e) => {
                e.preventDefault()
                submit()
              }}
            >
              {remove.isPending ? 'Đang xóa…' : 'Xóa vĩnh viễn'}
            </AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>
    </section>
  )
}
