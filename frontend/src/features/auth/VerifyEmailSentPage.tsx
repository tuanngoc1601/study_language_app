import { Mail } from 'lucide-react'
import { Link, useSearchParams } from 'react-router'
import { Button } from '@/components/ui/button'
import { useResendVerification } from './use-resend'

export function VerifyEmailSentPage() {
  const [params] = useSearchParams()
  const email = params.get('email') ?? ''
  const resend = useResendVerification()

  return (
    <div className="space-y-4 text-center">
      <Mail className="mx-auto size-10 text-primary" aria-hidden="true" />
      <h1 className="text-xl font-semibold">Kiểm tra hộp thư của bạn</h1>
      <p className="text-sm text-muted-foreground">
        Chúng tôi đã gửi liên kết xác minh tới <strong className="text-foreground">{email}</strong>
      </p>
      <Button
        type="button"
        variant="outline"
        className="h-11 w-full"
        disabled={!email || resend.sending || resend.remaining > 0}
        onClick={() => resend.send(email)}
      >
        {resend.remaining > 0 ? `Gửi lại email (${resend.remaining}s)` : 'Gửi lại email'}
      </Button>
      {resend.error && (
        <p role="alert" className="text-sm text-destructive">
          {resend.error}
        </p>
      )}
      <p className="text-sm text-muted-foreground">
        Sai email?{' '}
        <Link to="/register" className="text-primary underline-offset-4 hover:underline">
          Đăng ký lại
        </Link>
      </p>
    </div>
  )
}
