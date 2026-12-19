import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { AlertTriangle } from 'lucide-react'
import { useForm } from 'react-hook-form'
import { Link, useNavigate, useSearchParams } from 'react-router'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { api } from '@/lib/api/client'
import { ApiError, unwrap } from '@/lib/api/errors'
import { PasswordField, TextField } from './fields'
import { GoogleButton } from './GoogleButton'
import { safeNext } from './safe-next'
import { loginSchema, type LoginValues } from './schemas'
import { ME_KEY, type Me } from './use-me'
import { useResendVerification } from './use-resend'

export function LoginPage() {
  const [params] = useSearchParams()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const resend = useResendVerification()
  const form = useForm<LoginValues>({
    resolver: zodResolver(loginSchema),
    defaultValues: { email: '', password: '' },
  })
  const { errors } = form.formState

  const login = useMutation({
    mutationFn: async (values: LoginValues) =>
      (await unwrap(await api.POST('/api/v1/auth/login', { body: values }))) as Me,
    onSuccess: (me) => {
      queryClient.setQueryData(ME_KEY, me)
      void navigate(safeNext(params.get('next')), { replace: true })
    },
  })

  const error = login.error instanceof ApiError ? login.error : null
  const notVerified = error?.code === 'EMAIL_NOT_VERIFIED'
  const googleFailed = params.get('error') === 'google'

  return (
    <>
      <h1 className="text-xl font-semibold">Đăng nhập</h1>

      {googleFailed && (
        <Alert variant="destructive" role="alert">
          <AlertDescription>Đăng nhập Google không thành công. Vui lòng thử lại.</AlertDescription>
        </Alert>
      )}

      <GoogleButton />

      <form noValidate onSubmit={form.handleSubmit((v) => login.mutate(v))} className="space-y-4">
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
          autoComplete="current-password"
          error={errors.password?.message}
          action={
            <Link to="/forgot-password" className="text-sm text-primary underline-offset-4 hover:underline">
              Quên mật khẩu?
            </Link>
          }
          {...form.register('password')}
        />

        {notVerified ? (
          <Alert>
            <AlertTriangle aria-hidden="true" />
            <AlertTitle>Email chưa được xác minh</AlertTitle>
            <AlertDescription className="space-y-2">
              <p>Kiểm tra hộp thư của bạn để xác minh, hoặc gửi lại email.</p>
              <Button
                type="button"
                variant="outline"
                className="h-11"
                disabled={resend.sending || resend.remaining > 0}
                onClick={() => resend.send(form.getValues('email').trim())}
              >
                {resend.remaining > 0 ? `Gửi lại email (${resend.remaining}s)` : 'Gửi lại email'}
              </Button>
              {resend.error && <p className="text-destructive">{resend.error}</p>}
            </AlertDescription>
          </Alert>
        ) : (
          error && (
            <p role="alert" className="text-sm text-destructive">
              {error.message}
            </p>
          )
        )}

        <Button type="submit" className="h-11 w-full text-base" disabled={login.isPending}>
          {login.isPending ? 'Đang đăng nhập…' : 'Đăng nhập'}
        </Button>
      </form>

      <p className="text-center text-sm text-muted-foreground">
        Chưa có tài khoản?{' '}
        <Link to="/register" className="text-primary underline-offset-4 hover:underline">
          Đăng ký
        </Link>
      </p>
    </>
  )
}
