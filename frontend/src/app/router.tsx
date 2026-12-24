import { createBrowserRouter, type RouteObject } from 'react-router'
import { authRoutes } from '@/features/auth/auth-routes'
import { RequireAuth } from '@/features/auth/RequireAuth'
import { DeckDetailPage } from '@/features/decks/DeckDetailPage'
import { DecksPage } from '@/features/decks/DecksPage'
import { BulkImportPage } from '@/features/decks/BulkImportPage'
import { HistoryPage } from '@/features/history/HistoryPage'
import { SessionDetailPage } from '@/features/history/SessionDetailPage'
import { OverviewPage } from '@/features/overview/OverviewPage'
import { PracticeSessionPage } from '@/features/practice/PracticeSessionPage'
import { PracticeSetupPage } from '@/features/practice/PracticeSetupPage'
import { SettingsPage } from '@/features/settings/SettingsPage'
import { AppShell } from './layout/AppShell'
import { NotFoundPage } from './NotFoundPage'

/** Các trang bên trong khung ứng dụng. Kế hoạch sau thêm route vào đây. */
export const appRoutes: RouteObject[] = [
  { index: true, element: <OverviewPage /> },
  { path: 'practice', element: <PracticeSetupPage /> },
  { path: 'decks', element: <DecksPage /> },
  { path: 'decks/:deckId', element: <DeckDetailPage /> },
  { path: 'decks/:deckId/import', element: <BulkImportPage /> },
  { path: 'history', element: <HistoryPage /> },
  { path: 'history/:sessionId', element: <SessionDetailPage /> },
  { path: 'settings', element: <SettingsPage /> },
  { path: '*', element: <NotFoundPage /> },
]

export const routes: RouteObject[] = [
  ...authRoutes,
  {
    path: '/',
    element: (
      <RequireAuth>
        <AppShell />
      </RequireAuth>
    ),
    children: appRoutes,
  },
  // Chế độ tập trung: ngoài AppShell (không thanh điều hướng).
  {
    path: '/practice/:sessionId',
    element: (
      <RequireAuth>
        <PracticeSessionPage />
      </RequireAuth>
    ),
  },
]

export function createAppRouter() {
  return createBrowserRouter(routes)
}
