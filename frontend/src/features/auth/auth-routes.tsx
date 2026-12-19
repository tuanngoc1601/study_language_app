import type { RouteObject } from 'react-router'
import { AuthLayout } from './AuthLayout'
import { LoginPage } from './LoginPage'
import { RedirectIfAuthed } from './RedirectIfAuthed'
import { RegisterPage } from './RegisterPage'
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
        ],
      },
      { path: '/verify-email/sent', element: <VerifyEmailSentPage /> },
      { path: '/verify-email', element: <VerifyEmailPage /> },
    ],
  },
]
