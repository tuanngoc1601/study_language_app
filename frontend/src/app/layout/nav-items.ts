import { History, LayoutDashboard, Library, PenLine, type LucideIcon } from 'lucide-react'

export interface NavItem {
  to: string
  label: string
  icon: LucideIcon
}

export const navItems: NavItem[] = [
  { to: '/', label: 'Tổng quan', icon: LayoutDashboard },
  { to: '/practice', label: 'Luyện tập', icon: PenLine },
  { to: '/decks', label: 'Bộ từ', icon: Library },
  { to: '/history', label: 'Lịch sử', icon: History },
]
