import { z } from 'zod'

// Phản chiếu luật backend: 8–128 ký tự và không quá 72 byte UTF-8.
const MAX_PASSWORD_BYTES = 72

export const emailSchema = z.string().trim().email('Email không hợp lệ')

export const passwordSchema = z
  .string()
  .min(8, 'Mật khẩu cần 8–128 ký tự')
  .max(128, 'Mật khẩu cần 8–128 ký tự')
  .refine((v) => new TextEncoder().encode(v).length <= MAX_PASSWORD_BYTES, 'Mật khẩu quá dài')

export const loginSchema = z.object({
  email: emailSchema,
  password: z.string().min(1, 'Vui lòng nhập mật khẩu'),
})

export const registerSchema = z.object({
  displayName: z.string().trim().min(1, 'Tên hiển thị cần 1–60 ký tự').max(60, 'Tên hiển thị cần 1–60 ký tự'),
  email: emailSchema,
  password: passwordSchema,
})

export type LoginValues = z.infer<typeof loginSchema>
export type RegisterValues = z.infer<typeof registerSchema>
