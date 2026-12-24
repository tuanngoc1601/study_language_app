import { z } from 'zod'
import { passwordSchema } from '@/features/auth/schemas'

export const profileSchema = z.object({
  displayName: z.string().trim().min(1, 'Tên hiển thị cần 1–60 ký tự').max(60, 'Tên hiển thị cần 1–60 ký tự'),
})

export function passwordFormSchema(hasPassword: boolean) {
  return z
    .object({
      currentPassword: hasPassword ? z.string().min(1, 'Vui lòng nhập mật khẩu hiện tại') : z.string(),
      newPassword: passwordSchema,
      confirmPassword: z.string(),
    })
    .refine((v) => v.confirmPassword === v.newPassword, {
      path: ['confirmPassword'],
      message: 'Mật khẩu nhập lại không khớp',
    })
}

export type ProfileValues = z.infer<typeof profileSchema>
export type PasswordFormValues = z.infer<ReturnType<typeof passwordFormSchema>>
