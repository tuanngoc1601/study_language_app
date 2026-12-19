import { Outlet } from 'react-router'
import { AccountMenu } from './AccountMenu'
import { BottomNav } from './BottomNav'
import { Logo } from './Logo'
import { SidebarNav } from './SidebarNav'

export function AppShell() {
  return (
    <div className="min-h-dvh">
      <SidebarNav />
      <header className="sticky top-0 z-30 flex items-center justify-between border-b bg-background/90 px-4 pt-[env(safe-area-inset-top)] backdrop-blur lg:hidden">
        <Logo />
        <AccountMenu />
      </header>
      <main className="mx-auto max-w-[1100px] px-4 pt-6 pb-[calc(5rem+env(safe-area-inset-bottom))] lg:ml-60 lg:px-8 lg:pt-10 lg:pb-10">
        <Outlet />
      </main>
      <BottomNav />
    </div>
  )
}
