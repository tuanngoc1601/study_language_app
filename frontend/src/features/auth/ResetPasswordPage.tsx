import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useForm } from 'react-hook-form'
import { Link, useNavigate, useSearchParams } from 'react-router'
import { toast } from 'sonner'
import { z } from 'zod'
import { Button } from '@/components/ui/button'
import { api } from '@/lib/api/client'
import { ApiError, unwrap } from '@/lib/api/errors'
import { PasswordField } from './fields'
import { passwordSchema } from './schemas'
import { ME_KEY, type Me } from './use-me'

const schema = z
  .object({ password: passwordSchema, confirm: z.string() })
  .refine((v) => v.password === v.confirm, { path: ['confirm'], message: 'Mật khẩu nhập lại không khớp' })
type Values = z.infer<typeof schema>

const INVALID_LINK = 'Liên kết không hợp lệ hoặc đã hết hạn'

export function ResetPasswordPage() {
  const [params] = useSearchParams()
  const token = params.get('token') ?? ''
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const form = useForm<Values>({
    resolver: zodResolver(schema),
    defaultValues: { password: '', confirm: '' },
  })
  const { errors } = form.formState

  const reset = useMutation({
    mutationFn: async (values: Values) =>
      (await unwrap(
        await api.POST('/api/v1/auth/password/reset', { body: { token, password: values.password } }),
      )) as Me,
    onSuccess: (me) => {
      queryClient.setQueryData(ME_KEY, me)
      toast.success('Đã đặt lại mật khẩu')
      void navigate('/', { replace: true })
    },
  })

  const error = reset.error instanceof ApiError ? reset.error : null
  if (!token || error?.code === 'TOKEN_INVALID') {
    return (
      <div className="space-y-4">
        <h1 className="text-xl font-semibold">{error?.message ?? INVALID_LINK}</h1>
        <Button asChild className="h-11 w-full">
          <Link to="/forgot-password">Gửi liên kết mới</Link>
        </Button>
        <p className="text-center text-sm">
          <Link to="/login" className="text-primary underline-offset-4 hover:underline">
            Quay lại đăng nhập
          </Link>
        </p>
      </div>
    )
  }

  return (
    <>
      <h1 className="text-xl font-semibold">Đặt lại mật khẩu</h1>
      <form noValidate onSubmit={form.handleSubmit((v) => reset.mutate(v))} className="space-y-4">
        <PasswordField
          label="Mật khẩu mới"
          autoComplete="new-password"
          hint="8–128 ký tự"
          error={errors.password?.message ?? error?.fieldErrors.password}
          {...form.register('password')}
        />
        <PasswordField
          label="Nhập lại mật khẩu"
          autoComplete="new-password"
          error={errors.confirm?.message}
          {...form.register('confirm')}
        />
        {error && !error.fieldErrors.password && (
          <p role="alert" className="text-sm text-destructive">
            {error.message}
          </p>
        )}
        <Button type="submit" className="h-11 w-full" disabled={reset.isPending}>
          Đặt lại mật khẩu
        </Button>
      </form>
    </>
  )
}
