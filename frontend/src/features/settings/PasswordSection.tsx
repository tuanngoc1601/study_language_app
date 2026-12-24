import { zodResolver } from '@hookform/resolvers/zod'
import { useForm } from 'react-hook-form'
import { toast } from 'sonner'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { PasswordField } from '@/features/auth/fields'
import { ApiError } from '@/lib/api/errors'
import { useChangePassword } from './api'
import { passwordFormSchema, type PasswordFormValues } from './schemas'

const EMPTY: PasswordFormValues = { currentPassword: '', newPassword: '', confirmPassword: '' }

export function PasswordSection({ hasPassword }: { hasPassword: boolean }) {
  const change = useChangePassword()
  const form = useForm<PasswordFormValues>({
    resolver: zodResolver(passwordFormSchema(hasPassword)),
    defaultValues: EMPTY,
  })
  const { errors } = form.formState
  const title = hasPassword ? 'Đổi mật khẩu' : 'Đặt mật khẩu'

  function submit(values: PasswordFormValues) {
    const body = hasPassword
      ? { currentPassword: values.currentPassword, newPassword: values.newPassword }
      : { newPassword: values.newPassword }
    change.mutate(body, {
      onSuccess: () => {
        toast.success(hasPassword ? 'Đã đổi mật khẩu' : 'Đã đặt mật khẩu')
        form.reset(EMPTY)
      },
      onError: (error) => {
        if (!(error instanceof ApiError)) {
          toast.error(error.message)
          return
        }
        if (error.code === 'WRONG_PASSWORD') {
          form.setError('currentPassword', { message: error.message })
          return
        }
        for (const [field, message] of Object.entries(error.fieldErrors)) {
          if (field === 'currentPassword' || field === 'newPassword') form.setError(field, { message })
        }
      },
    })
  }

  const error = change.error instanceof ApiError ? change.error : null
  const showGeneral =
    error &&
    error.code !== 'WRONG_PASSWORD' &&
    !Object.keys(error.fieldErrors).some((f) => f === 'currentPassword' || f === 'newPassword')

  return (
    <section aria-labelledby="settings-password" className="space-y-4">
      <h2 id="settings-password" className="text-lg font-semibold">
        {title}
      </h2>
      {!hasPassword && (
        <p className="text-sm text-muted-foreground">
          Tài khoản của bạn đăng nhập bằng Google. Đặt mật khẩu để đăng nhập bằng email.
        </p>
      )}
      <form noValidate onSubmit={form.handleSubmit(submit)} className="space-y-4">
        {hasPassword && (
          <PasswordField
            label="Mật khẩu hiện tại"
            autoComplete="current-password"
            error={errors.currentPassword?.message}
            {...form.register('currentPassword')}
          />
        )}
        <PasswordField
          label="Mật khẩu mới"
          autoComplete="new-password"
          error={errors.newPassword?.message}
          {...form.register('newPassword')}
        />
        <PasswordField
          label="Nhập lại mật khẩu mới"
          autoComplete="new-password"
          error={errors.confirmPassword?.message}
          {...form.register('confirmPassword')}
        />
        {showGeneral && (
          <Alert variant="destructive" role="alert">
            <AlertDescription>{error.message}</AlertDescription>
          </Alert>
        )}
        <Button type="submit" className="h-11" disabled={change.isPending}>
          {change.isPending ? 'Đang lưu…' : title}
        </Button>
        <p className="text-sm text-muted-foreground">Các thiết bị khác sẽ bị đăng xuất.</p>
      </form>
    </section>
  )
}
