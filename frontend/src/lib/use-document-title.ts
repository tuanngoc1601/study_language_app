import { useEffect } from 'react'

/** Đặt tiêu đề tab dạng "<Trang> · Recallo". */
export function useDocumentTitle(page: string) {
  useEffect(() => {
    document.title = `${page} · Recallo`
  }, [page])
}
