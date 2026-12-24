import { useMutation, useQueryClient } from '@tanstack/react-query'
import { ME_KEY, type Me } from '@/features/auth/use-me'
import { api } from '@/lib/api/client'
import { unwrap } from '@/lib/api/errors'

export function useUpdateProfile() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: async (body: { displayName: string }) =>
      (await unwrap(await api.PATCH('/api/v1/me', { body }))) as Me,
    onSuccess: (me) => queryClient.setQueryData(ME_KEY, me),
  })
}

export function useChangePassword() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: async (body: { currentPassword?: string; newPassword: string }) => {
      await unwrap(await api.PUT('/api/v1/me/password', { body }))
    },
    // hasPassword có thể vừa đổi (tài khoản Google đặt mật khẩu lần đầu).
    // Không await: làm mới /me đổi hasPassword và dựng lại form, không được chặn toast ở nơi gọi.
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ME_KEY })
    },
  })
}

export function useDeleteAccount() {
  return useMutation({
    mutationFn: async (body: { confirmEmail: string; password?: string }) => {
      await unwrap(await api.DELETE('/api/v1/me', { body }))
    },
  })
}
