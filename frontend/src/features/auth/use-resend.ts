import { useMutation } from '@tanstack/react-query'
import { toast } from 'sonner'
import { api } from '@/lib/api/client'
import { unwrap } from '@/lib/api/errors'
import { useCooldown } from './use-cooldown'

export const RESEND_COOLDOWN_SECONDS = 60

/** Gửi lại email xác minh, khóa nút 60 giây sau mỗi lần gửi thành công. */
export function useResendVerification() {
  const cooldown = useCooldown(RESEND_COOLDOWN_SECONDS)
  const mutation = useMutation({
    mutationFn: async (email: string) => {
      await unwrap(await api.POST('/api/v1/auth/verify-email/resend', { body: { email } }))
    },
    onSuccess: () => {
      cooldown.start()
      toast.success('Đã gửi email. Kiểm tra hộp thư của bạn.')
    },
  })
  return {
    send: (email: string) => mutation.mutate(email),
    sending: mutation.isPending,
    error: mutation.error?.message ?? null,
    remaining: cooldown.remaining,
  }
}
