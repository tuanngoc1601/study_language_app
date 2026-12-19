import type { RouteObject } from 'react-router'
import { AuthLayout } from './AuthLayout'
import { ForgotPasswordPage } from './ForgotPasswordPage'
import { LoginPage } from './LoginPage'
import { RedirectIfAuthed } from './RedirectIfAuthed'
import { RegisterPage } from './RegisterPage'
import { ResetPasswordPage } from './ResetPasswordPage'
import { VerifyEmailPage } from './VerifyEmailPage'
import { VerifyEmailSentPage } from './VerifyEmailSentPage'

/** Các trang công khai (ngoài RequireAuth), bọc trong thẻ giữa trang. */
export const authRoutes: RouteObject[] = [
  {
    element: <AuthLayout />,
    children: [
      {
        element: <RedirectIfAuthed />,
        children: [
          { path: '/login', element: <LoginPage /> },
          { path: '/register', element: <RegisterPage /> },
          { path: '/forgot-password', element: <ForgotPasswordPage /> },
        ],
      },
      { path: '/verify-email/sent', element: <VerifyEmailSentPage /> },
      // Không bọc RedirectIfAuthed: người đã đăng nhập vẫn có thể mở liên kết đặt lại từ email.
      { path: '/reset-password', element: <ResetPasswordPage /> },
      { path: '/verify-email', element: <VerifyEmailPage /> },
    ],
  },
]
