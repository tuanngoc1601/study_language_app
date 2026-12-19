import { createBrowserRouter, type RouteObject } from 'react-router'
import { authRoutes } from '@/features/auth/auth-routes'
import { RequireAuth } from '@/features/auth/RequireAuth'
import { DeckDetailPage } from '@/features/decks/DeckDetailPage'
import { DecksPage } from '@/features/decks/DecksPage'
import { ImportPage } from '@/features/decks/ImportPage'
import { HistoryPage } from '@/features/history/HistoryPage'
import { OverviewPage } from '@/features/overview/OverviewPage'
import { PracticePage } from '@/features/practice/PracticePage'
import { SettingsPage } from '@/features/settings/SettingsPage'
import { AppShell } from './layout/AppShell'
import { NotFoundPage } from './NotFoundPage'

/** Các trang bên trong khung ứng dụng. Kế hoạch sau thêm route vào đây. */
export const appRoutes: RouteObject[] = [
  { index: true, element: <OverviewPage /> },
  { path: 'practice', element: <PracticePage /> },
  { path: 'decks', element: <DecksPage /> },
  { path: 'decks/:deckId', element: <DeckDetailPage /> },
  { path: 'decks/:deckId/import', element: <ImportPage /> },
  { path: 'history', element: <HistoryPage /> },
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
]

export function createAppRouter() {
  return createBrowserRouter(routes)
}
