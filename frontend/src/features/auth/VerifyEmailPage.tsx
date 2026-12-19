import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useEffect, useRef, useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router'
import { toast } from 'sonner'
import { Button } from '@/components/ui/button'
import { api } from '@/lib/api/client'
import { ApiError, unwrap } from '@/lib/api/errors'
import { TextField } from './fields'
import { emailSchema } from './schemas'
import { ME_KEY, useMe, type Me } from './use-me'
import { useResendVerification } from './use-resend'

export function VerifyEmailPage() {
  const [params] = useSearchParams()
  const token = params.get('token') ?? ''
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const me = useMe()
  const started = useRef(false)

  const verify = useMutation({
    mutationFn: async () =>
      (await unwrap(await api.POST('/api/v1/auth/verify-email', { body: { token } }))) as Me,
    onSuccess: (user) => {
      queryClient.setQueryData(ME_KEY, user)
      toast.success('Email đã được xác minh')
      void navigate('/', { replace: true })
    },
  })

  // useRef chặn gọi đôi do StrictMode; token chỉ dùng được một lần.
  useEffect(() => {
    if (started.current || !token) return
    started.current = true
    verify.mutate()
  }, [token, verify])

  if (token && !verify.isError) {
    return (
      <p role="status" className="text-center text-sm text-muted-foreground">
        Đang xác minh email…
      </p>
    )
  }

  const message =
    verify.error instanceof ApiError ? verify.error.message : 'Liên kết không hợp lệ hoặc đã hết hạn'
  return (
    <div className="space-y-4">
      <h1 className="text-xl font-semibold">{message}</h1>
      <ResendForm />
      {me.data && (
        <Button variant="outline" className="h-11 w-full" onClick={() => void navigate('/')}>
          Vào ứng dụng
        </Button>
      )}
      <p className="text-center text-sm text-muted-foreground">
        <Link to="/login" className="text-primary underline-offset-4 hover:underline">
          Về trang đăng nhập
        </Link>
      </p>
    </div>
  )
}

function ResendForm() {
  const resend = useResendVerification()
  const [email, setEmail] = useState('')
  const [invalid, setInvalid] = useState<string | undefined>()

  function submit(e: React.FormEvent) {
    e.preventDefault()
    const parsed = emailSchema.safeParse(email)
    if (!parsed.success) {
      setInvalid(parsed.error.issues[0]?.message)
      return
    }
    setInvalid(undefined)
    resend.send(parsed.data)
  }

  return (
    <form noValidate onSubmit={submit} className="space-y-3">
      <TextField
        label="Email"
        type="email"
        autoComplete="email"
        inputMode="email"
        value={email}
        onChange={(e) => setEmail(e.target.value)}
        error={invalid ?? resend.error ?? undefined}
      />
      <Button type="submit" className="h-11 w-full" disabled={resend.sending || resend.remaining > 0}>
        {resend.remaining > 0 ? `Gửi liên kết mới (${resend.remaining}s)` : 'Gửi liên kết mới'}
      </Button>
    </form>
  )
}
