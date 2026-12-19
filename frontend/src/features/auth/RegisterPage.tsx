import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation } from '@tanstack/react-query'
import { useForm } from 'react-hook-form'
import { Link, useNavigate } from 'react-router'
import { Button } from '@/components/ui/button'
import { api } from '@/lib/api/client'
import { ApiError, unwrap } from '@/lib/api/errors'
import { PasswordField, TextField } from './fields'
import { GoogleButton } from './GoogleButton'
import { registerSchema, type RegisterValues } from './schemas'

export function RegisterPage() {
  const navigate = useNavigate()
  const form = useForm<RegisterValues>({
    resolver: zodResolver(registerSchema),
    defaultValues: { displayName: '', email: '', password: '' },
  })
  const { errors } = form.formState

  const register = useMutation({
    mutationFn: async (values: RegisterValues) =>
      unwrap(await api.POST('/api/v1/auth/register', { body: values })),
    onSuccess: (_data, values) => {
      void navigate('/verify-email/sent?email=' + encodeURIComponent(values.email.trim()))
    },
    onError: (err) => {
      if (!(err instanceof ApiError)) return
      if (err.code === 'EMAIL_TAKEN') {
        form.setError('email', { message: err.message })
        return
      }
      for (const [field, message] of Object.entries(err.fieldErrors)) {
        if (field === 'displayName' || field === 'email' || field === 'password') {
          form.setError(field, { message })
        }
      }
    },
  })

  const error = register.error instanceof ApiError ? register.error : null
  const showGeneral = error && error.code !== 'EMAIL_TAKEN' && Object.keys(error.fieldErrors).length === 0

  return (
    <>
      <h1 className="text-xl font-semibold">Tạo tài khoản</h1>
      <GoogleButton />
      <form noValidate onSubmit={form.handleSubmit((v) => register.mutate(v))} className="space-y-4">
        <TextField
          label="Tên hiển thị"
          autoComplete="name"
          error={errors.displayName?.message}
          {...form.register('displayName')}
        />
        <TextField
          label="Email"
          type="email"
          autoComplete="email"
          inputMode="email"
          error={errors.email?.message}
          {...form.register('email')}
        />
        <PasswordField
          label="Mật khẩu"
          autoComplete="new-password"
          hint="Ít nhất 8 ký tự"
          error={errors.password?.message}
          {...form.register('password')}
        />
        {showGeneral && (
          <p role="alert" className="text-sm text-destructive">
            {error.message}
          </p>
        )}
        <Button type="submit" className="h-11 w-full text-base" disabled={register.isPending}>
          {register.isPending ? 'Đang đăng ký…' : 'Đăng ký'}
        </Button>
      </form>
      <p className="text-center text-sm text-muted-foreground">
        Đã có tài khoản?{' '}
        <Link to="/login" className="text-primary underline-offset-4 hover:underline">
          Đăng nhập
        </Link>
      </p>
    </>
  )
}
