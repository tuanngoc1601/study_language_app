import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation } from '@tanstack/react-query'
import { useForm } from 'react-hook-form'
import { Link } from 'react-router'
import { z } from 'zod'
import { Button } from '@/components/ui/button'
import { api } from '@/lib/api/client'
import { unwrap } from '@/lib/api/errors'
import { TextField } from './fields'
import { emailSchema } from './schemas'
import { useCooldown } from './use-cooldown'

const COOLDOWN_SECONDS = 60
const schema = z.object({ email: emailSchema })
type Values = z.infer<typeof schema>

export function ForgotPasswordPage() {
  const cooldown = useCooldown(COOLDOWN_SECONDS)
  const form = useForm<Values>({ resolver: zodResolver(schema), defaultValues: { email: '' } })
  const { errors } = form.formState

  const forgot = useMutation({
    mutationFn: async (values: Values) => {
      await unwrap(await api.POST('/api/v1/auth/password/forgot', { body: values }))
    },
    onSuccess: () => cooldown.start(),
  })

  const sent = forgot.isSuccess
  const label = sent
    ? cooldown.remaining > 0
      ? `Gửi lại (${cooldown.remaining}s)`
      : 'Gửi lại'
    : 'Gửi liên kết đặt lại'

  return (
    <>
      <h1 className="text-xl font-semibold">Quên mật khẩu</h1>
      <p className="text-sm text-muted-foreground">Nhập email của bạn, chúng tôi sẽ gửi liên kết để đặt lại mật khẩu.</p>

      {sent && (
        <p role="status" className="rounded-lg bg-muted p-3 text-sm">
          Nếu email tồn tại, chúng tôi đã gửi liên kết đặt lại mật khẩu.
        </p>
      )}

      <form noValidate onSubmit={form.handleSubmit((v) => forgot.mutate(v))} className="space-y-4">
        <TextField
          label="Email"
          type="email"
          autoComplete="email"
          inputMode="email"
          error={errors.email?.message ?? forgot.error?.message}
          {...form.register('email')}
        />
        <Button type="submit" className="h-11 w-full" disabled={forgot.isPending || cooldown.remaining > 0}>
          {label}
        </Button>
      </form>

      <p className="text-center text-sm">
        <Link to="/login" className="text-primary underline-offset-4 hover:underline">
          Quay lại đăng nhập
        </Link>
      </p>
    </>
  )
}
