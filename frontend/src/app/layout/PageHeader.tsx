import type { ReactNode } from 'react'
import { useDocumentTitle } from '@/lib/use-document-title'

/** Tiêu đề trang (h1) và tiêu đề tab trình duyệt. */
export function PageHeader({ title, children }: { title: string; children?: ReactNode }) {
  useDocumentTitle(title)
  return (
    <header className="mb-6 flex flex-wrap items-center justify-between gap-3">
      <h1 className="text-2xl font-semibold tracking-tight lg:text-3xl">{title}</h1>
      {children}
    </header>
  )
}
