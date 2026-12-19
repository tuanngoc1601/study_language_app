import type { ReactNode, Ref } from 'react'
import { useDocumentTitle } from '@/lib/use-document-title'

interface Props {
  title: string
  children?: ReactNode
  /** Có giá trị: tiêu đề nhận được focus bằng code (vd. sau khi xóa phần tử cuối danh sách). */
  headingRef?: Ref<HTMLHeadingElement>
}

/** Tiêu đề trang (h1) và tiêu đề tab trình duyệt. */
export function PageHeader({ title, children, headingRef }: Props) {
  useDocumentTitle(title)
  return (
    <header className="mb-6 flex flex-wrap items-center justify-between gap-3">
      <h1
        ref={headingRef}
        tabIndex={headingRef ? -1 : undefined}
        className="text-2xl font-semibold tracking-tight outline-none lg:text-3xl"
      >
        {title}
      </h1>
      {children}
    </header>
  )
}
