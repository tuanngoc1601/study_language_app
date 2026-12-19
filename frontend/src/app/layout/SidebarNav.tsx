import { NavLink } from 'react-router'
import { cn } from '@/lib/utils'
import { AccountMenu } from './AccountMenu'
import { Logo } from './Logo'
import { navItems } from './nav-items'

export function SidebarNav() {
  return (
    <aside className="fixed inset-y-0 left-0 hidden w-60 flex-col border-r bg-sidebar px-4 py-6 lg:flex">
      <div className="px-3">
        <Logo />
      </div>
      <nav aria-label="Điều hướng chính" className="mt-8 flex flex-1 flex-col gap-1">
        {navItems.map(({ to, label, icon: Icon }) => (
          <NavLink
            key={to}
            to={to}
            end={to === '/'}
            className={({ isActive }) =>
              cn(
                'flex min-h-11 items-center gap-3 rounded-lg px-3 font-medium text-muted-foreground transition-colors hover:bg-sidebar-accent hover:text-sidebar-accent-foreground',
                isActive && 'bg-sidebar-accent text-sidebar-accent-foreground',
              )
            }
          >
            <Icon className="size-5" aria-hidden="true" />
            {label}
          </NavLink>
        ))}
      </nav>
      <AccountMenu align="start" />
    </aside>
  )
}
