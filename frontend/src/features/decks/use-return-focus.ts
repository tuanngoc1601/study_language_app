import { useCallback, useRef, type RefObject } from 'react'

/**
 * Hộp thoại mở từ mục menu: khi đóng, trả focus về nút đã mở menu (mục menu đã biến mất nên Radix không tự làm được).
 * Nút đó cũng mất (vd. dòng vừa bị xóa) thì về {@code fallback} nếu có.
 */
export function useReturnFocus(fallback?: RefObject<HTMLElement | null>) {
  const opener = useRef<HTMLElement | null>(null)
  const remember = useCallback((element: HTMLElement | null) => {
    opener.current = element
  }, [])
  const onCloseAutoFocus = useCallback(
    (event: Event) => {
      const element = opener.current
      opener.current = null
      if (!element) return
      const target = element.isConnected ? element : fallback?.current
      if (!target) return
      event.preventDefault()
      target.focus()
    },
    [fallback],
  )
  return { remember, onCloseAutoFocus }
}

/** Nút ⋯ của một dòng trong EntryList (để trả / chuyển focus). */
export function entryMenuTrigger(id: string): HTMLElement | null {
  return document.querySelector<HTMLElement>(`[data-entry-menu="${id}"]`)
}
