import { useCallback, useRef, type RefObject } from 'react'

export function useDialogFocus(fallback: RefObject<HTMLElement | null>) {
  const opener = useRef<HTMLElement | null>(null)
  const remember = useCallback((element: HTMLElement | null) => { opener.current = element }, [])
  const restore = useCallback((event: Event) => {
    event.preventDefault()
    const target = opener.current?.isConnected ? opener.current : fallback.current
    target?.focus()
  }, [fallback])
  return { remember, restore }
}

